from __future__ import annotations

import sys
from pathlib import Path

CV_ROOT = Path(__file__).resolve().parents[1]
if str(CV_ROOT) not in sys.path:
    sys.path.insert(0, str(CV_ROOT))

from occupancy.occupancy_engine import OccupancyEngine, OccupancyEngineConfig, TableStatus
from occupancy.person_tracker import TrackedPerson
from occupancy.table_zone_manager import TableZone, TableZoneManager


def _setup_engine() -> OccupancyEngine:
    mgr = TableZoneManager()
    mgr.add_zone(TableZone(table_id="t1", table_name="Table 1", polygon=[(0.1, 0.2), (0.4, 0.2), (0.4, 0.6), (0.1, 0.6)]))
    mgr.add_zone(TableZone(table_id="t2", table_name="Table 2", polygon=[(0.6, 0.2), (0.9, 0.2), (0.9, 0.6), (0.6, 0.6)]))
    cfg = OccupancyEngineConfig(
        occupancy_confirmation_sec=4.0,
        departure_confirmation_sec=6.0,
        min_consecutive_detections=3,
        detection_loss_grace_sec=2.5,
        detection_confidence_threshold=0.45,
        unreliable_confidence_threshold=0.30,
    )
    return OccupancyEngine(mgr, config=cfg)


def _person_t1(tid: int = 1, conf: float = 0.85) -> TrackedPerson:
    return TrackedPerson(track_id=tid, bbox=[180, 250, 280, 520], confidence=conf)


def test_empty_table_stays_available() -> None:
    eng = _setup_engine()
    states = eng.update([], 1000, 1000, camera_online=True, timestamp=100.0)
    assert states["t1"].status == TableStatus.AVAILABLE
    assert states["t2"].status == TableStatus.AVAILABLE


def test_walk_by_does_not_mark_occupied_and_seated_does() -> None:
    eng = _setup_engine()
    # Brief pass-through (0s -> 2s < 4s confirmation)
    eng.update([_person_t1()], 1000, 1000, True, timestamp=100.0)
    eng.update([_person_t1()], 1000, 1000, True, timestamp=101.0)
    eng.update([_person_t1()], 1000, 1000, True, timestamp=102.0)
    assert eng.states["t1"].status == TableStatus.AVAILABLE

    # Person leaves immediately -> resets
    eng.update([], 1000, 1000, True, timestamp=103.0)
    assert eng.states["t1"].status == TableStatus.AVAILABLE

    # Seated continuously >= 4s and >= 3 detections
    eng.update([_person_t1()], 1000, 1000, True, timestamp=200.0)
    eng.update([_person_t1()], 1000, 1000, True, timestamp=202.0)
    eng.update([_person_t1()], 1000, 1000, True, timestamp=204.5)
    assert eng.states["t1"].status == TableStatus.OCCUPIED
    assert eng.states["t1"].detected_people == 1


def test_missed_detection_grace_period_and_departure_confirmation() -> None:
    eng = _setup_engine()
    eng.update([_person_t1(), _person_t1(tid=2)], 1000, 1000, True, timestamp=100.0)
    eng.update([_person_t1(), _person_t1(tid=2)], 1000, 1000, True, timestamp=102.0)
    eng.update([_person_t1(), _person_t1(tid=2)], 1000, 1000, True, timestamp=105.0)
    assert eng.states["t1"].status == TableStatus.OCCUPIED
    assert eng.states["t1"].detected_people == 2

    # Temporary missed detection (within 2.5s grace) -> stays Occupied
    eng.update([], 1000, 1000, True, timestamp=107.0)
    assert eng.states["t1"].status == TableStatus.OCCUPIED

    # Grace expires (108.0 -> empty_since=108.0), still within 6s departure delay
    eng.update([], 1000, 1000, True, timestamp=108.0)
    eng.update([], 1000, 1000, True, timestamp=112.0)
    assert eng.states["t1"].status == TableStatus.OCCUPIED

    # Departure delay elapsed (114.5 - 108.0 >= 6.0) -> Available
    eng.update([], 1000, 1000, True, timestamp=114.5)
    assert eng.states["t1"].status == TableStatus.AVAILABLE


def test_reserved_cleaning_and_manual_override_protection() -> None:
    eng = _setup_engine()
    eng.set_protected_status("t1", TableStatus.RESERVED, timestamp=100.0)
    eng.set_manual_override("t2", TableStatus.CLEANING, reason="spill", timestamp=100.0)

    # Even with people detected for 10s, Reserved & Cleaning/Override are never overwritten
    for t in (100.0, 103.0, 106.0, 110.0):
        eng.update([_person_t1(1), TrackedPerson(2, [700, 250, 800, 520], 0.90)], 1000, 1000, True, timestamp=t)

    assert eng.states["t1"].status == TableStatus.RESERVED
    assert eng.states["t2"].status == TableStatus.CLEANING

    # Clearing manual override restores vision control
    eng.clear_manual_override("t2", timestamp=111.0)
    eng.update([], 1000, 1000, True, timestamp=112.0)
    assert eng.states["t2"].status == TableStatus.AVAILABLE


def test_camera_offline_and_recovery() -> None:
    eng = _setup_engine()
    eng.set_protected_status("t2", TableStatus.RESERVED, timestamp=100.0)

    eng.update([], 1000, 1000, camera_online=False, timestamp=105.0)
    assert eng.states["t1"].status == TableStatus.OFFLINE
    assert eng.states["t2"].status == TableStatus.RESERVED

    # Camera reconnects
    eng.update([], 1000, 1000, camera_online=True, timestamp=110.0)
    assert eng.states["t1"].status == TableStatus.AVAILABLE
    assert eng.states["t2"].status == TableStatus.RESERVED


def test_unreliable_low_confidence_sets_unknown() -> None:
    eng = _setup_engine()
    # Confidence 0.42 (>= min_confidence 0.40 in zone, < detection_confidence_threshold 0.45)
    eng.update([_person_t1(conf=0.42)], 1000, 1000, True, timestamp=100.0)
    assert eng.states["t1"].status == TableStatus.UNKNOWN
