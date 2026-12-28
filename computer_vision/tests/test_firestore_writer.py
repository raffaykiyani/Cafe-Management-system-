from __future__ import annotations

import sys
from pathlib import Path
from typing import Any, Dict, List

CV_ROOT = Path(__file__).resolve().parents[1]
if str(CV_ROOT) not in sys.path:
    sys.path.insert(0, str(CV_ROOT))

from firebase.firestore_writer import FirestoreOccupancyWriter
from occupancy.occupancy_engine import OccupancyEngine, OccupancyEngineConfig, TableStatus
from occupancy.person_tracker import TrackedPerson
from occupancy.table_zone_manager import TableZone, TableZoneManager


class _FakeDocRef:
    def __init__(self, store: Dict[str, Dict[str, Any]], col: str, doc_id: str, fail: bool = False) -> None:
        self._store = store
        self._col = col
        self._id = doc_id
        self._fail = fail

    def set(self, payload: Dict[str, Any], merge: bool = False) -> None:
        if self._fail:
            raise RuntimeError("Simulated Firestore write failure")
        col_map = self._store.setdefault(self._col, {})
        if merge and self._id in col_map:
            col_map[self._id].update(payload)
        else:
            col_map[self._id] = dict(payload)


class _FakeCollection:
    def __init__(self, store: Dict[str, Dict[str, Any]], name: str, fail: bool = False) -> None:
        self._store = store
        self._name = name
        self._fail = fail
        self._auto_id = 0

    def document(self, doc_id: str) -> _FakeDocRef:
        return _FakeDocRef(self._store, self._name, doc_id, fail=self._fail)

    def add(self, payload: Dict[str, Any]) -> None:
        if self._fail:
            raise RuntimeError("Simulated Firestore add failure")
        self._auto_id += 1
        self._store.setdefault(self._name, {})[f"log_{self._auto_id}"] = dict(payload)

    def stream(self) -> List[Any]:
        return []


class _FakeDb:
    def __init__(self, fail: bool = False) -> None:
        self.store: Dict[str, Dict[str, Any]] = {}
        self._fail = fail

    def collection(self, name: str) -> _FakeCollection:
        return _FakeCollection(self.store, name, fail=self._fail)


def test_firestore_writer_skips_unchanged_writes_and_logs_transitions() -> None:
    mgr = TableZoneManager()
    mgr.add_zone(TableZone("table-01", "Table 01", [(0.1, 0.2), (0.4, 0.2), (0.4, 0.6), (0.1, 0.6)]))
    eng = OccupancyEngine(mgr, OccupancyEngineConfig(occupancy_confirmation_sec=2.0, min_consecutive_detections=2))

    db = _FakeDb()
    writer = FirestoreOccupancyWriter(db, heartbeat_interval_sec=30.0)

    # First write -> writes initial state
    eng.update([], 1000, 1000, True, timestamp=100.0)
    w1 = writer.write_table_states(eng.states, "cam_overhead_seating", "ONLINE", now=100.0)
    assert w1 == 1

    # Unchanged 2s later -> 0 writes
    eng.update([], 1000, 1000, True, timestamp=102.0)
    w2 = writer.write_table_states(eng.states, "cam_overhead_seating", "ONLINE", now=102.0)
    assert w2 == 0

    # Transition Available -> Occupied -> writes table update + 1 detection log
    p = TrackedPerson(1, [150, 250, 260, 520], 0.90)
    eng.update([p], 1000, 1000, True, timestamp=110.0)
    eng.update([p], 1000, 1000, True, timestamp=113.0)
    w3 = writer.write_table_states(eng.states, "cam_overhead_seating", "ONLINE", now=113.0)
    assert w3 == 2
    assert db.store["tables"]["table-01"]["status"] == "Occupied"
    assert len(db.store["vision_detection_logs"]) == 1


def test_firestore_writer_respects_reserved_and_handles_failures() -> None:
    mgr = TableZoneManager()
    mgr.add_zone(TableZone("table-01", "Table 01", [(0.1, 0.2), (0.4, 0.2), (0.4, 0.6), (0.1, 0.6)]))
    eng = OccupancyEngine(mgr)
    eng.set_protected_status("table-01", TableStatus.RESERVED, timestamp=100.0)

    db_fail = _FakeDb(fail=True)
    writer = FirestoreOccupancyWriter(db_fail)
    eng.update([], 1000, 1000, camera_online=False, timestamp=105.0)
    # Should not crash on Firestore outage
    writes = writer.write_table_states(eng.states, "cam_overhead_seating", "OFFLINE", now=105.0)
    assert writes == 0
    assert eng.states["table-01"].status == TableStatus.RESERVED
