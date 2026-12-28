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


class _FakeTensor:
    def __init__(self, data) -> None:
        self._data = data

    def tolist(self):
        return self._data


class _FakeBoxes:
    def __init__(self, xyxy, conf, cls_ids) -> None:
        self.xyxy = _FakeTensor(xyxy)
        self.conf = _FakeTensor(conf)
        self.cls = _FakeTensor(cls_ids)

    def __len__(self) -> int:
        return len(self.xyxy._data)


class _FakeYoloModel:
    def __init__(self, boxes=None, raise_error: bool = False) -> None:
        self._boxes = boxes
        self._raise_error = raise_error

    def predict(self, **kwargs):
        if self._raise_error:
            raise RuntimeError("Simulated inference error")
        return [SimpleNamespace(boxes=self._boxes)]


def test_missing_model_weights_raises_clear_error(tmp_path: Path) -> None:
    cfg = PersonDetectorConfig(model_path=str(tmp_path / "does_not_exist.pt"))
    with pytest.raises(FileNotFoundError, match="YOLO weights not found"):
        PersonDetector(cfg)


def test_model_loading_with_real_yolov8n_weights() -> None:
    cfg_path = CV_ROOT / "config" / "model_config.json"
    cfg = PersonDetectorConfig.from_json(cfg_path, base_dir=CV_ROOT)
    detector = PersonDetector(cfg)
    assert detector.status == "READY"
    blank = np.zeros((480, 640, 3), dtype=np.uint8)
    results = detector.detect(blank)
    assert results == []


def test_person_class_filtering_and_bbox_output() -> None:
    boxes = _FakeBoxes(
        xyxy=[[10.0, 20.0, 100.0, 220.0], [200.0, 50.0, 260.0, 120.0], [300.0, 60.0, 360.0, 200.0]],
        conf=[0.88, 0.91, 0.25],
        cls_ids=[0, 56, 0],  # 0=person, 56=chair, 0=low-conf person
    )
    cfg = PersonDetectorConfig(confidence_threshold=0.40, person_class_id=0)
    detector = PersonDetector(cfg, model_loader=lambda p: _FakeYoloModel(boxes=boxes), skip_file_check=True)
    frame = np.zeros((480, 640, 3), dtype=np.uint8)
    detections = detector.detect(frame)
    assert len(detections) == 1
    assert detections[0].class_id == 0
    assert detections[0].bbox == [10.0, 20.0, 100.0, 220.0]
    assert detections[0].confidence == pytest.approx(0.88)


def test_empty_detections_and_invalid_frames() -> None:
    cfg = PersonDetectorConfig()
    detector = PersonDetector(cfg, model_loader=lambda p: _FakeYoloModel(boxes=None), skip_file_check=True)
    assert detector.detect(None) == []  # type: ignore[arg-type]
    assert detector.detect(np.array([])) == []
    assert detector.detect(np.zeros((480, 640, 3), dtype=np.uint8)) == []


def test_inference_error_handled_gracefully() -> None:
    cfg = PersonDetectorConfig()
    detector = PersonDetector(cfg, model_loader=lambda p: _FakeYoloModel(raise_error=True), skip_file_check=True)
    detections = detector.detect(np.zeros((480, 640, 3), dtype=np.uint8))
    assert detections == []
    assert detector.status == "ERROR"
