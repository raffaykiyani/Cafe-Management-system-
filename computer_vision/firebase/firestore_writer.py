from __future__ import annotations

import logging
import time
from typing import Any, Dict, Optional

from occupancy.occupancy_engine import TableRuntimeState, TableStatus

logger = logging.getLogger("cafe_cv.firestore_writer")


class FirestoreOccupancyWriter:
    """Writes meaningful occupancy transitions and throttled heartbeats to Firestore."""

    def __init__(
        self,
        db: Any,
        heartbeat_interval_sec: float = 30.0,
        camera_heartbeat_sec: float = 15.0,
    ) -> None:
        self.db = db
        self.heartbeat_interval_sec = max(5.0, heartbeat_interval_sec)
        self.camera_heartbeat_sec = max(5.0, camera_heartbeat_sec)
        self._last_table_snapshot: Dict[str, Dict[str, Any]] = {}
        self._last_table_write_at: Dict[str, float] = {}
        self._last_camera_status: Dict[str, str] = {}
        self._last_camera_write_at: Dict[str, float] = {}

    @staticmethod
    def _server_timestamp() -> Any:
        try:
            from firebase_admin import firestore

            return firestore.SERVER_TIMESTAMP
        except Exception:
            return int(time.time() * 1000)

    def sync_table_overrides_from_firestore(self, engine: Any) -> None:
        """Pull manual overrides / Reserved / Cleaning states from Firestore into OccupancyEngine."""
        try:
            docs = self.db.collection("tables").stream()
            for doc in docs:
                data = doc.to_dict() or {}
                tid = doc.id
                if tid not in engine.states:
                    continue
                status_str = str(data.get("status", "")).strip()
                manual_override = bool(data.get("manual_override", False))
                if manual_override and status_str:
                    try:
                        engine.set_manual_override(tid, TableStatus(status_str), reason="firestore_sync")
                    except ValueError:
                        pass
                elif status_str in ("Reserved", "Cleaning"):
                    engine.set_protected_status(tid, TableStatus(status_str))
                elif engine.states[tid].manual_override is not None and not manual_override:
                    engine.clear_manual_override(tid)
        except Exception as exc:
            logger.warning("Failed to sync overrides from Firestore: %s", exc)

    def write_table_states(
        self,
        states: Dict[str, TableRuntimeState],
        camera_id: str,
        camera_status: str,
        now: Optional[float] = None,
    ) -> int:
        """Update existing table docs only on state/count changes or heartbeat interval. Returns write count."""
        ts = now if now is not None else time.time()
        writes = 0

        for tid, st in states.items():
            prev = self._last_table_snapshot.get(tid)
            last_write = self._last_table_write_at.get(tid, 0.0)

            status_changed = prev is None or prev["status"] != st.status.value
            count_changed = prev is None or prev["people"] != st.detected_people
            cam_changed = prev is None or prev["camera_status"] != camera_status
            heartbeat_due = (ts - last_write) >= self.heartbeat_interval_sec

            if not (status_changed or count_changed or cam_changed or heartbeat_due):
                continue

            payload: Dict[str, Any] = {
                "occupancy_status": st.status.value,
                "detected_people_count": st.detected_people,
                "detection_source": st.occupancy_source,
                "camera_status": camera_status,
                "camera_id": camera_id,
                "zone_id": tid,
                "detection_confidence": round(st.detection_confidence, 3),
                "last_occupancy_update": self._server_timestamp(),
                "updatedAt": int(ts * 1000),
            }
            if st.first_seen_at is not None and st.status == TableStatus.OCCUPIED:
                payload["occupancy_started_at"] = int(st.first_seen_at * 1000)

            # Never overwrite Reserved/Cleaning/manual override status from vision
            if st.manual_override is None and st.status not in (TableStatus.RESERVED, TableStatus.CLEANING):
                payload["status"] = st.status.value

            try:
                self.db.collection("tables").document(tid).set(payload, merge=True)
                writes += 1

                if status_changed and prev is not None and prev["status"] != st.status.value:
                    self._write_detection_log(
                        table_id=tid,
                        table_name=st.table_name,
                        previous_status=prev["status"],
                        new_status=st.status.value,
                        people_count=st.detected_people,
                        source=st.occupancy_source,
                        ts_ms=int(ts * 1000),
                    )
                    writes += 1

                self._last_table_snapshot[tid] = {
                    "status": st.status.value,
                    "people": st.detected_people,
                    "camera_status": camera_status,
                }
                self._last_table_write_at[tid] = ts
            except Exception as exc:
                logger.error("[%s] Failed to write occupancy update to Firestore: %s", tid, exc)

        return writes

    def _write_detection_log(
        self,
        table_id: str,
        table_name: str,
        previous_status: str,
        new_status: str,
        people_count: int,
        source: str,
        ts_ms: int,
    ) -> None:
        log_doc = {
            "table_id": table_id,
            "table_name": table_name,
            "previous_status": previous_status,
            "new_status": new_status,
            "detected_people_count": people_count,
            "detection_source": source,
            "timestamp": self._server_timestamp(),
            "timestamp_ms": ts_ms,
        }
        self.db.collection("vision_detection_logs").add(log_doc)

    def write_camera_status(
        self,
        camera_info: Dict[str, Any],
        fps: float = 0.0,
        model_status: str = "READY",
        now: Optional[float] = None,
    ) -> bool:
        """Write camera health/FPS telemetry on status change or throttled heartbeat."""
        ts = now if now is not None else time.time()
        cam_id = str(camera_info.get("camera_id", "cam_overhead_seating"))
        cur_status = str(camera_info.get("status", "OFFLINE"))
        prev_status = self._last_camera_status.get(cam_id)
        last_write = self._last_camera_write_at.get(cam_id, 0.0)

        if prev_status == cur_status and (ts - last_write) < self.camera_heartbeat_sec:
            return False

        doc = {
            "camera_id": cam_id,
            "label": camera_info.get("label", cam_id),
            "type": camera_info.get("type", "ip_camera"),
            "status": cur_status,
            "online": bool(camera_info.get("online", False)),
            "width": int(camera_info.get("width", 0)),
            "height": int(camera_info.get("height", 0)),
            "inference_fps": round(fps, 2),
            "model_status": model_status,
            "last_frame_at_ms": int(float(camera_info.get("last_frame_at", 0.0)) * 1000),
            "last_error": str(camera_info.get("last_error", "")),
            "updated_at": self._server_timestamp(),
            "updated_at_ms": int(ts * 1000),
        }
        try:
            self.db.collection("vision_camera_status").document(cam_id).set(doc, merge=True)
            self._last_camera_status[cam_id] = cur_status
            self._last_camera_write_at[cam_id] = ts
            return True
        except Exception as exc:
            logger.error("[%s] Failed to write camera status to Firestore: %s", cam_id, exc)
            return False
