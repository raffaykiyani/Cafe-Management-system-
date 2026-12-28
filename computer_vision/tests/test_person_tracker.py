from __future__ import annotations

import sys
from pathlib import Path
from types import SimpleNamespace

import numpy as np
import pytest

CV_ROOT = Path(__file__).resolve().parents[1]
if str(CV_ROOT) not in sys.path:
    sys.path.insert(0, str(CV_ROOT))

from occupancy.person_detector import PersonDetector, PersonDetectorConfig
from occupancy.person_tracker import PersonTracker, TrackerConfig


class _FakeTensor:
    def __init__(self, data) -> None:
        self._data = data

    def tolist(self):
        return self._data


class _FakeTrackBoxes:
    def __init__(self, xyxy, conf, cls_ids, track_ids) -> None:
        self.xyxy = _FakeTensor(xyxy)
        self.conf = _FakeTensor(conf)
        self.cls = _FakeTensor(cls_ids)
        self.id = _FakeTensor(track_ids) if track_ids is not None else None

    def __len__(self) -> int:
        return len(self.xyxy._data)


class _FakeTrackerEngine:
    def __init__(self) -> None:
        self.reset_calls = 0

    def reset(self) -> None:
        self.reset_calls += 1


class _FakeTrackModel:
    def __init__(self, sequence) -> None:
        self._seq = list(sequence)
        self._idx = 0
        self.tracker_engine = _FakeTrackerEngine()
        self.predictor = SimpleNamespace(trackers=[self.tracker_engine])

    def track(self, **kwargs):
        if self._idx >= len(self._seq):
            return [SimpleNamespace(boxes=None)]
        boxes = self._seq[self._idx]
        self._idx += 1
        return [SimpleNamespace(boxes=boxes)]


def test_tracking_id_assignment_and_persistence() -> None:
    seq = [
        _FakeTrackBoxes([[10, 10, 80, 180]], [0.85], [0], [1]),
        _FakeTrackBoxes([[15, 12, 85, 182], [200, 30, 270, 200]], [0.87, 0.79], [0, 0], [1, 2]),
    ]
    fake_model = _FakeTrackModel(seq)
    detector = PersonDetector(PersonDetectorConfig(), model_loader=lambda p: fake_model, skip_file_check=True)
    tracker = PersonTracker(detector, TrackerConfig())

    try:
        frame = np.zeros((480, 640, 3), dtype=np.uint8)
        t1 = tracker.update(frame)
        assert len(t1) == 1
        assert t1[0].track_id == 1

        t2 = tracker.update(frame)
        assert [p.track_id for p in t2] == [1, 2]
        assert t2[0].confidence == pytest.approx(0.87)
    finally:
        tracker.close()


def test_tracker_empty_detections_and_missing_ids() -> None:
    seq = [
        _FakeTrackBoxes([[10, 10, 80, 180]], [0.85], [0], None),
        None,
    ]
    fake_model = _FakeTrackModel(seq)
    detector = PersonDetector(PersonDetectorConfig(), model_loader=lambda p: fake_model, skip_file_check=True)
    tracker = PersonTracker(detector, TrackerConfig())

    try:
        frame = np.zeros((480, 640, 3), dtype=np.uint8)
        assert tracker.update(frame) == []
        assert tracker.update(frame) == []
        assert tracker.update(None) == []  # type: ignore[arg-type]
    finally:
        tracker.close()


def test_tracker_reset_and_camera_reconnect_behavior() -> None:
    fake_model = _FakeTrackModel([None])
    detector = PersonDetector(PersonDetectorConfig(), model_loader=lambda p: fake_model, skip_file_check=True)
    tracker = PersonTracker(detector, TrackerConfig())

    try:
        assert fake_model.predictor is not None
        tracker.reset()
        assert fake_model.tracker_engine.reset_calls == 1
        assert fake_model.predictor is None
    finally:
        tracker.close()
