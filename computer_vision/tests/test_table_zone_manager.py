from __future__ import annotations

import sys
from pathlib import Path

import pytest

CV_ROOT = Path(__file__).resolve().parents[1]
if str(CV_ROOT) not in sys.path:
    sys.path.insert(0, str(CV_ROOT))

from occupancy.person_tracker import TrackedPerson
from occupancy.table_zone_manager import (
    TableZone,
    TableZoneManager,
    bbox_polygon_overlap_ratio,
    point_in_polygon,
    validate_polygon,
)


def _rect(x1: float, y1: float, x2: float, y2: float):
    return [(x1, y1), (x2, y1), (x2, y2), (x1, y2)]


def test_valid_and_invalid_polygons() -> None:
    ok, err = validate_polygon(_rect(0.1, 0.2, 0.4, 0.5))
    assert ok is True and err == ""

    ok_few, _ = validate_polygon([(0.1, 0.1), (0.2, 0.2)])
    assert ok_few is False

    ok_oob, _ = validate_polygon([(0.1, 0.1), (1.2, 0.1), (0.5, 0.5)])
    assert ok_oob is False

    ok_collinear, _ = validate_polygon([(0.1, 0.1), (0.2, 0.2), (0.3, 0.3)])
    assert ok_collinear is False


def test_point_in_polygon_and_bbox_overlap() -> None:
    poly = _rect(0.2, 0.2, 0.5, 0.6)
    assert point_in_polygon(0.35, 0.40, poly) is True
    assert point_in_polygon(0.20, 0.20, poly) is True  # boundary
    assert point_in_polygon(0.10, 0.10, poly) is False

    overlap_full = bbox_polygon_overlap_ratio((0.25, 0.25, 0.45, 0.55), poly)
    assert overlap_full == pytest.approx(1.0)

    overlap_none = bbox_polygon_overlap_ratio((0.60, 0.60, 0.80, 0.80), poly)
    assert overlap_none == pytest.approx(0.0)


def test_save_and_load_zones_roundtrip(tmp_path: Path) -> None:
    mgr = TableZoneManager()
    mgr.add_zone(TableZone(table_id="t1", table_name="Table 1", polygon=_rect(0.1, 0.1, 0.3, 0.4)))
    mgr.add_zone(TableZone(table_id="t2", table_name="Table 2", polygon=_rect(0.5, 0.1, 0.8, 0.4)))

    out_path = tmp_path / "zones.json"
    mgr.save_to_json(out_path)
    loaded = TableZoneManager.from_json(out_path)
    assert set(loaded.zones.keys()) == {"t1", "t2"}
    assert loaded.zones["t1"].table_name == "Table 1"


def test_person_association_rules() -> None:
    mgr = TableZoneManager()
    mgr.add_zone(TableZone(table_id="t1", table_name="Table 1", polygon=_rect(0.1, 0.2, 0.35, 0.6)))
    mgr.add_zone(TableZone(table_id="t2", table_name="Table 2", polygon=_rect(0.6, 0.2, 0.85, 0.6)))

    w, h = 1000, 1000
    people = [
        # Inside t1
        TrackedPerson(track_id=1, bbox=[150, 250, 260, 520], confidence=0.88),
        # Second person at t1
        TrackedPerson(track_id=2, bbox=[240, 260, 330, 540], confidence=0.82),
        # Walking in aisle between t1 and t2
        TrackedPerson(track_id=3, bbox=[440, 250, 520, 550], confidence=0.90),
        # Missing/invalid track ID
        TrackedPerson(track_id=-1, bbox=[650, 250, 750, 500], confidence=0.90),
        # Low confidence
        TrackedPerson(track_id=4, bbox=[650, 250, 750, 500], confidence=0.20),
    ]
    assoc, unassigned = mgr.associate_people(people, w, h)
    assert [a.track_id for a in assoc["t1"]] == [1, 2]
    assert assoc["t2"] == []
    assert 3 in unassigned


def test_overlapping_zones_assign_person_to_single_best_table() -> None:
    mgr = TableZoneManager()
    mgr.add_zone(TableZone(table_id="t1", table_name="Table 1", polygon=_rect(0.1, 0.2, 0.5, 0.6)))
    mgr.add_zone(TableZone(table_id="t2", table_name="Table 2", polygon=_rect(0.4, 0.2, 0.8, 0.6)))

    # Foot point at x=0.25 -> squarely inside t1, far from t2
    p = TrackedPerson(track_id=7, bbox=[200, 250, 300, 500], confidence=0.90)
    assoc, _ = mgr.associate_people([p], 1000, 1000)
    assert len(assoc["t1"]) == 1
    assert len(assoc["t2"]) == 0
