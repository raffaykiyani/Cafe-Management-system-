from __future__ import annotations

import json
import logging
import tempfile
from dataclasses import dataclass
from pathlib import Path
from typing import Any, List, Optional

import numpy as np

from .person_detector import PersonDetector

logger = logging.getLogger("cafe_cv.person_tracker")


@dataclass
class TrackerConfig:
    tracker_type: str = "bytetrack.yaml"
    persist: bool = True
    track_high_thresh: float = 0.45
    track_low_thresh: float = 0.10
    new_track_thresh: float = 0.50
    track_buffer: int = 30
    match_thresh: float = 0.80
    fuse_score: bool = True

    @classmethod
    def from_json(cls, config_path: str | Path) -> "TrackerConfig":
        path = Path(config_path)
        if not path.exists():
            raise FileNotFoundError(f"Model config file not found: {path}")
        with path.open("r", encoding="utf-8") as fh:
            payload = json.load(fh)
        raw = payload.get("tracker", {})
        return cls(
            tracker_type=str(raw.get("tracker_type", "bytetrack.yaml")),
            persist=bool(raw.get("persist", True)),
            track_high_thresh=float(raw.get("track_high_thresh", 0.45)),
            track_low_thresh=float(raw.get("track_low_thresh", 0.10)),
            new_track_thresh=float(raw.get("new_track_thresh", 0.50)),
            track_buffer=int(raw.get("track_buffer", 30)),
            match_thresh=float(raw.get("match_thresh", 0.80)),
            fuse_score=bool(raw.get("fuse_score", True)),
        )


@dataclass
class TrackedPerson:
    track_id: int
    bbox: List[float]  # [x1, y1, x2, y2]
    confidence: float
    class_id: int = 0


class PersonTracker:
    """ByteTrack person tracker backed by a single shared PersonDetector YOLO model."""

    def __init__(self, detector: PersonDetector, config: Optional[TrackerConfig] = None) -> None:
        self.detector = detector
        self.config = config or TrackerConfig()
        self._tracker_yaml_path = self._write_tracker_yaml()

    def _write_tracker_yaml(self) -> str:
        """Materialize configurable ByteTrack parameters into a runtime YAML file."""
        content = (
            "tracker_type: bytetrack\n"
            f"track_high_thresh: {self.config.track_high_thresh}\n"
            f"track_low_thresh: {self.config.track_low_thresh}\n"
            f"new_track_thresh: {self.config.new_track_thresh}\n"
            f"track_buffer: {self.config.track_buffer}\n"
            f"match_thresh: {self.config.match_thresh}\n"
            f"fuse_score: {str(self.config.fuse_score).lower()}\n"
        )
        tmp = tempfile.NamedTemporaryFile(
            mode="w",
            suffix="_bytetrack.yaml",
            prefix="cafe_cv_",
            delete=False,
            encoding="utf-8",
        )
        with tmp:
            tmp.write(content)
        return tmp.name

    def update(self, frame: np.ndarray) -> List[TrackedPerson]:
        """Track people in the frame using Ultralytics ByteTrack and return active tracks."""
        if frame is None or not isinstance(frame, np.ndarray) or frame.size == 0 or frame.ndim < 2:
            logger.warning("Invalid frame passed to PersonTracker.update")
            return []

        model = self.detector.model
        if model is None:
            return []

        det_cfg = self.detector.config
        try:
            results = model.track(
                source=frame,
                persist=self.config.persist,
                tracker=self._tracker_yaml_path,
                classes=[det_cfg.person_class_id],
                conf=det_cfg.confidence_threshold,
                iou=det_cfg.iou_threshold,
                imgsz=det_cfg.imgsz,
                device=det_cfg.device,
                max_det=det_cfg.max_det,
                verbose=False,
            )
        except Exception as exc:
            logger.error("ByteTrack update failed: %s", exc)
            return []

        if not results:
            return []

        boxes = getattr(results[0], "boxes", None)
        if boxes is None or len(boxes) == 0:
            return []

        ids_attr = getattr(boxes, "id", None)
        if ids_attr is None:
            return []

        xyxy_list = boxes.xyxy.tolist()
        conf_list = boxes.conf.tolist()
        cls_list = boxes.cls.tolist()
        id_list = ids_attr.tolist()

        tracked: List[TrackedPerson] = []
        for coords, conf, cls_id, tid in zip(xyxy_list, conf_list, cls_list, id_list):
            cid = int(cls_id)
            score = float(conf)
            if cid != det_cfg.person_class_id or score < det_cfg.confidence_threshold:
                continue
            tracked.append(
                TrackedPerson(
                    track_id=int(tid),
                    bbox=[float(c) for c in coords],
                    confidence=score,
                    class_id=cid,
                )
            )
        return tracked

    def reset(self) -> None:
        """Reset Ultralytics ByteTrack state (e.g. on camera reconnect or manual 'R')."""
        model = self.detector.model
        if model is not None:
            predictor = getattr(model, "predictor", None)
            if predictor is not None:
                if hasattr(predictor, "trackers") and predictor.trackers:
                    for tr in predictor.trackers:
                        if hasattr(tr, "reset"):
                            tr.reset()
                model.predictor = None
        logger.info("ByteTrack state reset")

    def close(self) -> None:
        try:
            Path(self._tracker_yaml_path).unlink(missing_ok=True)
        except Exception:
            pass
