from __future__ import annotations

import logging
from pathlib import Path
from typing import List, Optional, Tuple

import cv2
import numpy as np

from cameras.camera_manager import ManagedCamera
from .occupancy_engine import OccupancyEngine, TableStatus
from .person_tracker import PersonTracker, TrackedPerson
from .table_zone_manager import (
    Point,
    TableZone,
    TableZoneManager,
    point_in_polygon,
    validate_polygon,
)

logger = logging.getLogger("cafe_cv.calibration_ui")

STATUS_COLORS = {
    TableStatus.AVAILABLE: (60, 180, 75),
    TableStatus.OCCUPIED: (45, 85, 230),
    TableStatus.RESERVED: (0, 180, 240),
    TableStatus.CLEANING: (210, 130, 40),
    TableStatus.UNKNOWN: (150, 150, 150),
    TableStatus.OFFLINE: (50, 50, 160),
}


def draw_zones_overlay(
    frame: np.ndarray,
    zone_manager: TableZoneManager,
    engine: Optional[OccupancyEngine] = None,
    selected_table_id: Optional[str] = None,
    draft_points: Optional[List[Point]] = None,
) -> None:
    """Draw configured table polygons, occupancy labels, and draft polygon in-place."""
    h, w = frame.shape[:2]

    for zone in zone_manager.list_zones(enabled_only=False):
        pts = np.array([[int(px * w), int(py * h)] for px, py in zone.polygon], dtype=np.int32)
        if len(pts) < 3:
            continue

        state = engine.states.get(zone.table_id) if engine else None
        status = state.status if state else TableStatus.AVAILABLE
        color = STATUS_COLORS.get(status, (180, 180, 180))
        if not zone.enabled:
            color = (120, 120, 120)

        thickness = 3 if zone.table_id == selected_table_id else 2
        cv2.polylines(frame, [pts], isClosed=True, color=color, thickness=thickness)

        cx, cy = zone.centroid()
        tx, ty = int(cx * w), int(cy * h)
        people_cnt = state.detected_people if state else 0
        tag = f"{zone.table_name}: {status.value}" + (f" ({people_cnt})" if people_cnt > 0 else "")
        if not zone.enabled:
            tag = f"{zone.table_name} [DISABLED]"

        cv2.rectangle(frame, (max(4, tx - 80), max(4, ty - 16)), (min(w - 4, tx + 110), min(h - 4, ty + 8)), (20, 20, 20), -1)
        cv2.putText(
            frame,
            tag,
            (max(8, tx - 76), max(18, ty + 2)),
            cv2.FONT_HERSHEY_SIMPLEX,
            0.46,
            color,
            1,
            cv2.LINE_AA,
        )

    if draft_points:
        dpts = [(int(px * w), int(py * h)) for px, py in draft_points]
        for idx, pt in enumerate(dpts):
            cv2.circle(frame, pt, 5, (0, 255, 255), -1)
            if idx > 0:
                cv2.line(frame, dpts[idx - 1], pt, (0, 255, 255), 2)
        if len(dpts) >= 3:
            cv2.line(frame, dpts[-1], dpts[0], (0, 200, 200), 1)


def run_calibration_mode(
    cam: ManagedCamera,
    zone_manager: TableZoneManager,
    zones_path: Path,
    tracker: Optional[PersonTracker] = None,
) -> int:
    """Interactive OpenCV mouse+keyboard calibration tool for table polygons."""
    window_name = "Cafe House - Table Zone Calibration"
    draft_points: List[Point] = []
    selected_table_id: Optional[str] = None
    frozen = False
    frozen_frame: Optional[np.ndarray] = None
    status_msg = "Left-click: add point | Enter: finish | F: freeze | S: save"

    cam.open()
    engine = OccupancyEngine(zone_manager)
    state_ref = {"w": cam.config.width, "h": cam.config.height}

    def on_mouse(event: int, x: int, y: int, flags: int, param: object) -> None:
        nonlocal selected_table_id, status_msg
        w = max(1, state_ref["w"])
        h = max(1, state_ref["h"])
        nx = max(0.0, min(1.0, x / w))
        ny = max(0.0, min(1.0, y / h))
        if event == cv2.EVENT_LBUTTONDOWN:
            draft_points.append((nx, ny))
            status_msg = f"Point {len(draft_points)} added ({nx:.3f}, {ny:.3f})"
        elif event == cv2.EVENT_RBUTTONDOWN:
            selected_table_id = None
            for z in zone_manager.list_zones(enabled_only=False):
                if point_in_polygon(nx, ny, z.polygon):
                    selected_table_id = z.table_id
                    status_msg = f"Selected zone: {z.table_name} ({z.table_id})"
                    break

    cv2.namedWindow(window_name, cv2.WINDOW_NORMAL)
    cv2.setMouseCallback(window_name, on_mouse)

    try:
        while True:
            if not frozen or frozen_frame is None:
                ok, raw_frame = cam.read_frame(allow_reconnect=True)
                if ok and raw_frame is not None:
                    if raw_frame.shape[1] > 960:
                        scale = 960.0 / raw_frame.shape[1]
                        raw_frame = cv2.resize(raw_frame, (960, int(raw_frame.shape[0] * scale)))
                    frozen_frame = raw_frame
                elif frozen_frame is None:
                    frozen_frame = np.zeros((480, 640, 3), dtype=np.uint8)

            canvas = frozen_frame.copy()
            h, w = canvas.shape[:2]
            state_ref["w"] = w
            state_ref["h"] = h

            tracks: List[TrackedPerson] = []
            if tracker is not None and cam.get_status()["online"] and not frozen:
                tracks = tracker.update(canvas)
                engine.update(tracks, w, h, camera_online=True)

            for tr in tracks:
                x1, y1, x2, y2 = [int(v) for v in tr.bbox]
                cv2.rectangle(canvas, (x1, y1), (x2, y2), (100, 220, 120), 1)
                cv2.putText(canvas, f"#{tr.track_id}", (x1, max(12, y1 - 4)), cv2.FONT_HERSHEY_SIMPLEX, 0.45, (100, 220, 120), 1)

            draw_zones_overlay(canvas, zone_manager, engine=engine, selected_table_id=selected_table_id, draft_points=draft_points)

            # HUD bar
            cv2.rectangle(canvas, (6, 6), (w - 6, 78), (20, 20, 20), -1)
            cv2.putText(
                canvas,
                f"CALIBRATION ({'FROZEN' if frozen else 'LIVE'}) | Zones: {len(zone_manager.zones)} | {status_msg}",
                (12, 28),
                cv2.FONT_HERSHEY_SIMPLEX,
                0.48,
                (255, 240, 220),
                1,
                cv2.LINE_AA,
            )
            cv2.putText(
                canvas,
                "L-Click: Pt | R-Click: Select | Enter: Add | U: Undo | C: Clear | D: Del | F: Freeze | S: Save | L: Load | Q: Quit",
                (12, 56),
                cv2.FONT_HERSHEY_SIMPLEX,
                0.42,
                (200, 200, 200),
                1,
                cv2.LINE_AA,
            )

            cv2.imshow(window_name, canvas)
            key = cv2.waitKey(30) & 0xFF
            if key in (ord("q"), ord("Q")):
                break
            elif key in (ord("f"), ord("F")):
                frozen = not frozen
                status_msg = "Frame frozen for drawing" if frozen else "Live preview resumed"
            elif key in (ord("u"), ord("U")):
                if draft_points:
                    draft_points.pop()
                    status_msg = f"Undid point ({len(draft_points)} remaining)"
            elif key in (ord("c"), ord("C")):
                draft_points.clear()
                status_msg = "Cleared draft polygon"
            elif key in (ord("d"), ord("D")):
                target = selected_table_id or (list(zone_manager.zones.keys())[-1] if zone_manager.zones else None)
                if target and zone_manager.delete_zone(target):
                    engine.sync_zones()
                    selected_table_id = None
                    status_msg = f"Deleted zone {target}"
            elif key in (13, 10):  # Enter
                ok_poly, err = validate_polygon(draft_points)
                if not ok_poly:
                    status_msg = f"Invalid polygon: {err}"
                else:
                    next_num = len(zone_manager.zones) + 1
                    default_id = f"table_{next_num}"
                    default_name = f"Table {next_num}"
                    print(f"\nCompleting polygon ({len(draft_points)} pts).")
                    entered_id = input(f"Enter Table ID [{default_id}]: ").strip() or default_id
                    entered_name = input(f"Enter Table Name [{default_name}]: ").strip() or default_name
                    zone_manager.add_zone(
                        TableZone(
                            table_id=entered_id,
                            table_name=entered_name,
                            polygon=list(draft_points),
                            enabled=True,
                        )
                    )
                    engine.sync_zones()
                    draft_points.clear()
                    selected_table_id = entered_id
                    status_msg = f"Added {entered_name} ({entered_id}) — press S to save!"
            elif key in (ord("s"), ord("S")):
                zone_manager.save_to_json(zones_path)
                status_msg = f"Saved {len(zone_manager.zones)} zone(s) to {zones_path.name}"
            elif key in (ord("l"), ord("L")):
                if zones_path.exists():
                    loaded = TableZoneManager.from_json(zones_path)
                    zone_manager.zones = loaded.zones
                    engine.sync_zones()
                    status_msg = f"Loaded {len(zone_manager.zones)} zone(s) from {zones_path.name}"
        return 0
    finally:
        cv2.destroyAllWindows()
