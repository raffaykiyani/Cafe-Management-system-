from __future__ import annotations

import json
import logging
from dataclasses import dataclass, field
from pathlib import Path
from typing import Any, Dict, List, Optional, Sequence, Tuple

from .person_tracker import TrackedPerson

logger = logging.getLogger("cafe_cv.table_zone_manager")

Point = Tuple[float, float]


@dataclass
class TableZone:
    table_id: str
    table_name: str
    polygon: List[Point]
    enabled: bool = True
    occupancy_threshold: float = 0.15
    min_confidence: float = 0.40
    association_mode: str = "hybrid"  # "foot_point" | "bbox_overlap" | "hybrid"

    def centroid(self) -> Point:
        if not self.polygon:
            return (0.0, 0.0)
        xs = [p[0] for p in self.polygon]
        ys = [p[1] for p in self.polygon]
        return (sum(xs) / len(xs), sum(ys) / len(ys))

    def to_dict(self) -> Dict[str, Any]:
        return {
            "table_id": self.table_id,
            "table_name": self.table_name,
            "enabled": self.enabled,
            "polygon": [[round(float(x), 4), round(float(y), 4)] for x, y in self.polygon],
            "occupancy_threshold": self.occupancy_threshold,
            "min_confidence": self.min_confidence,
            "association_mode": self.association_mode,
        }

    @classmethod
    def from_dict(cls, raw: Dict[str, Any]) -> "TableZone":
        pts: List[Point] = []
        for pair in raw.get("polygon", []):
            if len(pair) >= 2:
                pts.append((float(pair[0]), float(pair[1])))
        return cls(
            table_id=str(raw["table_id"]),
            table_name=str(raw.get("table_name", raw["table_id"])),
            polygon=pts,
            enabled=bool(raw.get("enabled", True)),
            occupancy_threshold=float(raw.get("occupancy_threshold", 0.15)),
            min_confidence=float(raw.get("min_confidence", 0.40)),
            association_mode=str(raw.get("association_mode", "hybrid")).lower(),
        )


@dataclass
class AssociationResult:
    track_id: int
    table_id: str
    score: float
    confidence: float
    foot_in_zone: bool
    overlap_ratio: float


def polygon_area(polygon: Sequence[Point]) -> float:
    """Compute unsigned polygon area using the shoelace formula."""
    n = len(polygon)
    if n < 3:
        return 0.0
    area = 0.0
    for i in range(n):
        x1, y1 = polygon[i]
        x2, y2 = polygon[(i + 1) % n]
        area += (x1 * y2) - (x2 * y1)
    return abs(area) * 0.5


def validate_polygon(polygon: Sequence[Point]) -> Tuple[bool, str]:
    """Validate that a polygon has >= 3 normalized points and non-zero area."""
    if len(polygon) < 3:
        return False, "Polygon must have at least 3 points."
    for idx, pt in enumerate(polygon):
        if len(pt) != 2:
            return False, f"Point {idx} must have (x, y) coordinates."
        x, y = pt
        if not (0.0 <= x <= 1.0 and 0.0 <= y <= 1.0):
            return False, f"Point {idx} ({x:.3f}, {y:.3f}) is outside normalized [0, 1] bounds."
    if polygon_area(polygon) < 1e-5:
        return False, "Polygon area is too small or degenerate."
    return True, ""


def point_in_polygon(px: float, py: float, polygon: Sequence[Point]) -> bool:
    """Ray-casting point-in-polygon check (inclusive of boundary)."""
    n = len(polygon)
    if n < 3:
        return False
    inside = False
    j = n - 1
    for i in range(n):
        xi, yi = polygon[i]
        xj, yj = polygon[j]
        # Boundary check
        if min(xi, xj) - 1e-9 <= px <= max(xi, xj) + 1e-9 and min(yi, yj) - 1e-9 <= py <= max(yi, yj) + 1e-9:
            dx = xj - xi
            dy = yj - yi
            cross = (px - xi) * dy - (py - yi) * dx
            if abs(cross) <= 1e-9:
                return True
        if ((yi > py) != (yj > py)) and (px < (xj - xi) * (py - yi) / ((yj - yi) or 1e-12) + xi):
            inside = not inside
        j = i
    return inside


def _clip_polygon_halfplane(
    subject: List[Point],
    edge_fn,
    intersect_fn,
) -> List[Point]:
    if not subject:
        return []
    output: List[Point] = []
    prev = subject[-1]
    prev_in = edge_fn(prev)
    for curr in subject:
        curr_in = edge_fn(curr)
        if curr_in:
            if not prev_in:
                output.append(intersect_fn(prev, curr))
            output.append(curr)
        elif prev_in:
            output.append(intersect_fn(prev, curr))
        prev = curr
        prev_in = curr_in
    return output


def _intersect_x(a: Point, b: Point, x_edge: float) -> Point:
    dx = b[0] - a[0]
    t = 0.0 if abs(dx) < 1e-12 else (x_edge - a[0]) / dx
    return (x_edge, a[1] + t * (b[1] - a[1]))


def _intersect_y(a: Point, b: Point, y_edge: float) -> Point:
    dy = b[1] - a[1]
    t = 0.0 if abs(dy) < 1e-12 else (y_edge - a[1]) / dy
    return (a[0] + t * (b[0] - a[0]), y_edge)


def bbox_polygon_overlap_ratio(norm_bbox: Tuple[float, float, float, float], polygon: Sequence[Point]) -> float:
    """Fraction of normalized bbox area overlapping with the polygon (Sutherland-Hodgman)."""
    x1, y1, x2, y2 = norm_bbox
    bw = max(0.0, x2 - x1)
    bh = max(0.0, y2 - y1)
    bbox_area = bw * bh
    if bbox_area <= 1e-9 or len(polygon) < 3:
        return 0.0

    clipped = list(polygon)
    clipped = _clip_polygon_halfplane(clipped, lambda p: p[0] >= x1, lambda a, b: _intersect_x(a, b, x1))
    clipped = _clip_polygon_halfplane(clipped, lambda p: p[0] <= x2, lambda a, b: _intersect_x(a, b, x2))
    clipped = _clip_polygon_halfplane(clipped, lambda p: p[1] >= y1, lambda a, b: _intersect_y(a, b, y1))
    clipped = _clip_polygon_halfplane(clipped, lambda p: p[1] <= y2, lambda a, b: _intersect_y(a, b, y2))

    if len(clipped) < 3:
        return 0.0
    inter_area = polygon_area(clipped)
    return min(1.0, max(0.0, inter_area / bbox_area))


class TableZoneManager:
    """Manages normalized table polygon zones and person-to-table geometric association."""

    def __init__(
        self,
        camera_id: str = "cam_overhead_seating",
        zones: Optional[List[TableZone]] = None,
        association_config: Optional[Dict[str, Any]] = None,
        engine_config: Optional[Dict[str, Any]] = None,
    ) -> None:
        self.camera_id = camera_id
        self.zones: Dict[str, TableZone] = {}
        self.association_config = association_config or {
            "method": "hybrid",
            "min_confidence": 0.40,
            "min_bbox_overlap": 0.15,
            "foot_point_weight": 0.70,
        }
        self.engine_config = engine_config or {}
        if zones:
            for z in zones:
                self.add_zone(z)

    @classmethod
    def from_json(cls, path: str | Path) -> "TableZoneManager":
        cfg_path = Path(path)
        if not cfg_path.exists():
            raise FileNotFoundError(f"Table zones config not found: {cfg_path}")
        with cfg_path.open("r", encoding="utf-8") as fh:
            payload = json.load(fh)

        mgr = cls(
            camera_id=str(payload.get("camera_id", "cam_overhead_seating")),
            association_config=payload.get("association"),
            engine_config=payload.get("engine"),
        )
        for raw_zone in payload.get("zones", []):
            zone = TableZone.from_dict(raw_zone)
            ok, err = validate_polygon(zone.polygon)
            if not ok:
                logger.warning("Skipping invalid zone '%s': %s", zone.table_id, err)
                continue
            mgr.zones[zone.table_id] = zone
        return mgr

    def save_to_json(self, path: str | Path) -> None:
        cfg_path = Path(path)
        cfg_path.parent.mkdir(parents=True, exist_ok=True)
        payload = {
            "camera_id": self.camera_id,
            "coordinate_system": "normalized",
            "association": self.association_config,
            "engine": self.engine_config,
            "zones": [z.to_dict() for z in self.zones.values()],
        }
        with cfg_path.open("w", encoding="utf-8") as fh:
            json.dump(payload, fh, indent=2)
        logger.info("Saved %d table zone(s) to %s", len(self.zones), cfg_path)

    def add_zone(self, zone: TableZone) -> None:
        ok, err = validate_polygon(zone.polygon)
        if not ok:
            raise ValueError(err)
        self.zones[zone.table_id] = zone

    def delete_zone(self, table_id: str) -> bool:
        return self.zones.pop(table_id, None) is not None

    def get_zone(self, table_id: str) -> Optional[TableZone]:
        return self.zones.get(table_id)

    def list_zones(self, enabled_only: bool = False) -> List[TableZone]:
        zones = list(self.zones.values())
        return [z for z in zones if z.enabled] if enabled_only else zones

    def associate_people(
        self,
        tracked_people: Sequence[TrackedPerson],
        frame_width: int,
        frame_height: int,
    ) -> Tuple[Dict[str, List[AssociationResult]], List[int]]:
        """Assign each valid tracked person to at most one highest-scoring table zone."""
        associations: Dict[str, List[AssociationResult]] = {
            z.table_id: [] for z in self.zones.values() if z.enabled
        }
        unassigned: List[int] = []

        if frame_width <= 0 or frame_height <= 0:
            return associations, unassigned

        enabled_zones = self.list_zones(enabled_only=True)
        if not enabled_zones:
            for p in tracked_people:
                if p.track_id is not None and p.track_id >= 0:
                    unassigned.append(p.track_id)
            return associations, unassigned

        foot_weight = float(self.association_config.get("foot_point_weight", 0.70))
        global_min_conf = float(self.association_config.get("min_confidence", 0.40))

        for person in tracked_people:
            if person.track_id is None or person.track_id < 0:
                continue
            if person.confidence < global_min_conf or len(person.bbox) != 4:
                continue

            x1, y1, x2, y2 = person.bbox
            nx1 = max(0.0, min(1.0, x1 / frame_width))
            ny1 = max(0.0, min(1.0, y1 / frame_height))
            nx2 = max(0.0, min(1.0, x2 / frame_width))
            ny2 = max(0.0, min(1.0, y2 / frame_height))
            if nx2 <= nx1 or ny2 <= ny1:
                continue

            foot_x = (nx1 + nx2) * 0.5
            foot_y = ny2
            norm_bbox = (nx1, ny1, nx2, ny2)

            best_candidate: Optional[AssociationResult] = None
            best_dist_sq = float("inf")

            for zone in enabled_zones:
                if person.confidence < zone.min_confidence:
                    continue

                foot_in = point_in_polygon(foot_x, foot_y, zone.polygon)
                overlap = bbox_polygon_overlap_ratio(norm_bbox, zone.polygon)
                mode = zone.association_mode or str(self.association_config.get("method", "hybrid"))

                eligible = False
                score = 0.0
                if mode == "foot_point":
                    eligible = foot_in
                    score = (1.0 if foot_in else 0.0) + overlap * 0.25
                elif mode == "bbox_overlap":
                    eligible = overlap >= zone.occupancy_threshold
                    score = overlap
                else:  # hybrid
                    eligible = foot_in or (overlap >= zone.occupancy_threshold)
                    score = (foot_weight if foot_in else 0.0) + (1.0 - foot_weight) * overlap

                if not eligible:
                    continue

                cx, cy = zone.centroid()
                dist_sq = (foot_x - cx) ** 2 + (foot_y - cy) ** 2

                if best_candidate is None or score > best_candidate.score + 1e-6 or (
                    abs(score - best_candidate.score) <= 1e-6 and dist_sq < best_dist_sq
                ):
                    best_candidate = AssociationResult(
                        track_id=person.track_id,
                        table_id=zone.table_id,
                        score=score,
                        confidence=person.confidence,
                        foot_in_zone=foot_in,
                        overlap_ratio=overlap,
                    )
                    best_dist_sq = dist_sq

            if best_candidate is not None:
                associations[best_candidate.table_id].append(best_candidate)
            else:
                unassigned.append(person.track_id)

        return associations, unassigned
