from __future__ import annotations

import logging
import time
from dataclasses import dataclass, field
from enum import Enum
from typing import Any, Dict, List, Optional, Sequence

from .person_tracker import TrackedPerson
from .table_zone_manager import AssociationResult, TableZoneManager

logger = logging.getLogger("cafe_cv.occupancy_engine")


class TableStatus(str, Enum):
    AVAILABLE = "Available"
    OCCUPIED = "Occupied"
    RESERVED = "Reserved"
    CLEANING = "Cleaning"
    UNKNOWN = "Unknown"
    OFFLINE = "Offline"


PROTECTED_STATUSES = {TableStatus.RESERVED, TableStatus.CLEANING}


@dataclass
class OccupancyEngineConfig:
    occupancy_confirmation_sec: float = 4.0
    departure_confirmation_sec: float = 6.0
    min_consecutive_detections: int = 3
    detection_loss_grace_sec: float = 2.5
    detection_confidence_threshold: float = 0.45
    unreliable_confidence_threshold: float = 0.30

    @classmethod
    def from_dict(cls, raw: Optional[Dict[str, Any]]) -> "OccupancyEngineConfig":
        if not raw:
            return cls()
        return cls(
            occupancy_confirmation_sec=max(0.0, float(raw.get("occupancy_confirmation_sec", 4.0))),
            departure_confirmation_sec=max(0.0, float(raw.get("departure_confirmation_sec", 6.0))),
            min_consecutive_detections=max(1, int(raw.get("min_consecutive_detections", 3))),
            detection_loss_grace_sec=max(0.0, float(raw.get("detection_loss_grace_sec", 2.5))),
            detection_confidence_threshold=float(raw.get("detection_confidence_threshold", 0.45)),
            unreliable_confidence_threshold=float(raw.get("unreliable_confidence_threshold", 0.30)),
        )


@dataclass
class TableRuntimeState:
    table_id: str
    table_name: str
    status: TableStatus = TableStatus.AVAILABLE
    occupancy_source: str = "vision"
    detected_people: int = 0
    associated_track_ids: List[int] = field(default_factory=list)
    detection_confidence: float = 0.0
    manual_override: Optional[TableStatus] = None
    manual_override_at: Optional[float] = None
    manual_override_reason: str = ""
    first_seen_at: Optional[float] = None
    last_seen_at: Optional[float] = None
    consecutive_detections: int = 0
    empty_since: Optional[float] = None
    last_changed_at: float = field(default_factory=time.time)
    last_detected_at: Optional[float] = None

    def to_dict(self) -> Dict[str, Any]:
        return {
            "table_id": self.table_id,
            "table_name": self.table_name,
            "status": self.status.value,
            "occupancy_source": self.occupancy_source,
            "detected_people": self.detected_people,
            "associated_track_ids": list(self.associated_track_ids),
            "detection_confidence": round(self.detection_confidence, 3),
            "manual_override": self.manual_override.value if self.manual_override else None,
            "manual_override_at": self.manual_override_at,
            "last_changed_at": self.last_changed_at,
            "last_detected_at": self.last_detected_at,
        }


class OccupancyEngine:
    """Time-based, override-safe café table occupancy decision engine."""

    def __init__(
        self,
        zone_manager: TableZoneManager,
        config: Optional[OccupancyEngineConfig] = None,
    ) -> None:
        self.zone_manager = zone_manager
        self.config = config or OccupancyEngineConfig.from_dict(zone_manager.engine_config)
        self.states: Dict[str, TableRuntimeState] = {}
        self.sync_zones()

    def sync_zones(self) -> None:
        """Ensure runtime states match enabled zones in TableZoneManager."""
        enabled_zones = self.zone_manager.list_zones(enabled_only=True)
        active_ids = {z.table_id for z in enabled_zones}

        for z in enabled_zones:
            if z.table_id not in self.states:
                self.states[z.table_id] = TableRuntimeState(table_id=z.table_id, table_name=z.table_name)
            else:
                self.states[z.table_id].table_name = z.table_name

        for stale_id in [tid for tid in list(self.states.keys()) if tid not in active_ids]:
            self.states.pop(stale_id, None)

    def _get_or_create_state(self, table_id: str) -> TableRuntimeState:
        if table_id not in self.states:
            zone = self.zone_manager.get_zone(table_id)
            name = zone.table_name if zone else table_id
            self.states[table_id] = TableRuntimeState(table_id=table_id, table_name=name)
        return self.states[table_id]

    def set_protected_status(self, table_id: str, status: TableStatus, timestamp: Optional[float] = None) -> None:
        """Apply Reserved or Cleaning status (never overwritten automatically by vision)."""
        if status not in PROTECTED_STATUSES:
            raise ValueError(f"Expected Reserved or Cleaning, got {status}")
        now = timestamp if timestamp is not None else time.time()
        st = self._get_or_create_state(table_id)
        st.status = status
        st.occupancy_source = "reservation" if status == TableStatus.RESERVED else "staff_cleaning"
        st.last_changed_at = now
        logger.info("[%s] Protected status set -> %s", table_id, status.value)

    def set_manual_override(
        self,
        table_id: str,
        status: TableStatus,
        reason: str = "staff_override",
        timestamp: Optional[float] = None,
    ) -> None:
        """Lock a table to a staff/admin manual override until cleared."""
        now = timestamp if timestamp is not None else time.time()
        st = self._get_or_create_state(table_id)
        st.manual_override = status
        st.manual_override_at = now
        st.manual_override_reason = reason
        st.status = status
        st.occupancy_source = "manual_override"
        st.last_changed_at = now
        logger.info("[%s] Manual override set -> %s (%s)", table_id, status.value, reason)

    def clear_manual_override(self, table_id: str, timestamp: Optional[float] = None) -> None:
        """Clear manual override (or Reserved/Cleaning lock) and allow vision updates again."""
        now = timestamp if timestamp is not None else time.time()
        st = self._get_or_create_state(table_id)
        st.manual_override = None
        st.manual_override_at = None
        st.manual_override_reason = ""
        if st.status in PROTECTED_STATUSES:
            st.status = TableStatus.AVAILABLE
        st.occupancy_source = "vision"
        st.first_seen_at = None
        st.consecutive_detections = 0
        st.empty_since = None
        st.last_changed_at = now
        logger.info("[%s] Manual override cleared", table_id)

    def _set_status(self, st: TableRuntimeState, new_status: TableStatus, source: str, now: float) -> None:
        if st.status != new_status:
            logger.info("[%s] Status %s -> %s (source=%s)", st.table_id, st.status.value, new_status.value, source)
            st.status = new_status
            st.last_changed_at = now
        st.occupancy_source = source

    def update(
        self,
        tracked_people: Sequence[TrackedPerson],
        frame_width: int,
        frame_height: int,
        camera_online: bool = True,
        timestamp: Optional[float] = None,
    ) -> Dict[str, TableRuntimeState]:
        """Update table occupancy states from current frame tracks and elapsed time."""
        self.sync_zones()
        now = timestamp if timestamp is not None else time.time()

        if not camera_online:
            for st in self.states.values():
                st.detected_people = 0
                st.associated_track_ids = []
                st.detection_confidence = 0.0
                if st.manual_override is not None or st.status in PROTECTED_STATUSES:
                    continue
                self._set_status(st, TableStatus.OFFLINE, "camera_offline", now)
            return self.states

        associations, _ = self.zone_manager.associate_people(tracked_people, frame_width, frame_height)

        for table_id, st in self.states.items():
            # Recover cleanly from Offline before evaluating new detections
            if st.status == TableStatus.OFFLINE:
                st.first_seen_at = None
                st.consecutive_detections = 0
                st.empty_since = None
                self._set_status(st, TableStatus.AVAILABLE, "vision", now)

            assigned: List[AssociationResult] = associations.get(table_id, [])
            st.detected_people = len(assigned)
            st.associated_track_ids = [a.track_id for a in assigned]
            max_conf = max((a.confidence for a in assigned), default=0.0)
            st.detection_confidence = max_conf
            if assigned:
                st.last_detected_at = now

            # Never automatically overwrite manual overrides, Reserved, or Cleaning
            if st.manual_override is not None or st.status in PROTECTED_STATUSES:
                continue

            if assigned:
                if max_conf < self.config.unreliable_confidence_threshold:
                    if st.status != TableStatus.OCCUPIED:
                        self._set_status(st, TableStatus.UNKNOWN, "vision", now)
                    continue

                if max_conf < self.config.detection_confidence_threshold:
                    # Below confirmation confidence: treat as unreliable if not already Occupied
                    if st.status != TableStatus.OCCUPIED:
                        self._set_status(st, TableStatus.UNKNOWN, "vision", now)
                    else:
                        st.last_seen_at = now
                    continue

                if st.first_seen_at is None:
                    st.first_seen_at = now
                st.last_seen_at = now
                st.empty_since = None
                st.consecutive_detections += 1

                elapsed_seated = now - st.first_seen_at
                if (
                    elapsed_seated >= self.config.occupancy_confirmation_sec
                    and st.consecutive_detections >= self.config.min_consecutive_detections
                ):
                    self._set_status(st, TableStatus.OCCUPIED, "vision", now)
            else:
                if st.status == TableStatus.OCCUPIED:
                    last_seen = st.last_seen_at or now
                    if (now - last_seen) <= self.config.detection_loss_grace_sec:
                        # Temporary missed detection tolerance
                        continue
                    if st.empty_since is None:
                        st.empty_since = now
                    if (now - st.empty_since) >= self.config.departure_confirmation_sec:
                        st.first_seen_at = None
                        st.consecutive_detections = 0
                        st.empty_since = None
                        self._set_status(st, TableStatus.AVAILABLE, "vision", now)
                else:
                    st.first_seen_at = None
                    st.consecutive_detections = 0
                    st.empty_since = None
                    self._set_status(st, TableStatus.AVAILABLE, "vision", now)

        return self.states

    def get_summary(self) -> Dict[str, Any]:
        counts = {s.value: 0 for s in TableStatus}
        for st in self.states.values():
            counts[st.status.value] = counts.get(st.status.value, 0) + 1
        total = len(self.states)
        occupied = counts[TableStatus.OCCUPIED.value]
        pct = round((occupied / total) * 100.0, 1) if total > 0 else 0.0
        return {
            "total_tables": total,
            "available": counts[TableStatus.AVAILABLE.value],
            "occupied": occupied,
            "reserved": counts[TableStatus.RESERVED.value],
            "cleaning": counts[TableStatus.CLEANING.value],
            "unknown": counts[TableStatus.UNKNOWN.value],
            "offline": counts[TableStatus.OFFLINE.value],
            "occupancy_percentage": pct,
        }
