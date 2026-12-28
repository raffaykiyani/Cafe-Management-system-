from __future__ import annotations

import json
import logging
from dataclasses import dataclass
from pathlib import Path
from typing import Any, Callable, List, Optional

import numpy as np

logger = logging.getLogger("cafe_cv.person_detector")


@dataclass
class PersonDetectorConfig:
    model_path: str = "models/yolov8n.pt"
    device: str = "cpu"
    imgsz: int = 480
    confidence_threshold: float = 0.40
    iou_threshold: float = 0.50
    person_class_id: int = 0
    half: bool = False
    max_det: int = 30
    cpu_threads: int = 2

    @classmethod
    def from_json(cls, config_path: str | Path, base_dir: Optional[Path] = None) -> "PersonDetectorConfig":
        path = Path(config_path)
        if not path.exists():
            raise FileNotFoundError(f"Model config file not found: {path}")
        with path.open("r", encoding="utf-8") as fh:
            payload = json.load(fh)
        raw = payload.get("person_detection", payload)
        model_path = str(raw.get("model_path", "models/yolov8n.pt"))
        if base_dir is not None and not Path(model_path).is_absolute():
            model_path = str((base_dir / model_path).resolve())
        return cls(
            model_path=model_path,
            device=str(raw.get("device", "cpu")),
            imgsz=int(raw.get("imgsz", 480)),
            confidence_threshold=float(raw.get("confidence_threshold", 0.40)),
            iou_threshold=float(raw.get("iou_threshold", 0.50)),
            person_class_id=int(raw.get("person_class_id", 0)),
            half=bool(raw.get("half", False)),
            max_det=int(raw.get("max_det", 30)),
            cpu_threads=max(1, int(raw.get("cpu_threads", 2))),
        )


@dataclass
class PersonDetection:
    bbox: List[float]  # [x1, y1, x2, y2]
    confidence: float
    class_id: int = 0


def _default_yolo_loader(model_path: str) -> Any:
    from ultralytics import YOLO

    return YOLO(model_path)


class PersonDetector:
    """CPU-optimized pretrained YOLOv8n person detector (COCO class 0 only)."""

    def __init__(
        self,
        config: PersonDetectorConfig,
        model_loader: Callable[[str], Any] = _default_yolo_loader,
        skip_file_check: bool = False,
    ) -> None:
        self.config = config
        self._model: Any = None
        self._status: str = "UNINITIALIZED"
        self._load_model(model_loader, skip_file_check=skip_file_check)

    def _load_model(self, model_loader: Callable[[str], Any], skip_file_check: bool = False) -> None:
        weights = Path(self.config.model_path)
        if not skip_file_check and not weights.exists():
            self._status = "MISSING_WEIGHTS"
            raise FileNotFoundError(
                f"YOLO weights not found at '{weights}'. "
                "Download yolov8n.pt once into computer_vision/models/yolov8n.pt before starting."
            )

        try:
            import torch

            torch.set_num_threads(self.config.cpu_threads)
        except Exception:
            pass

        self._model = model_loader(str(weights))
        self._status = "READY"
        logger.info("Loaded person detection model from %s (device=%s)", weights, self.config.device)

    @property
    def model(self) -> Any:
        return self._model

    @property
    def status(self) -> str:
        return self._status

    def detect(self, frame: np.ndarray) -> List[PersonDetection]:
        """Run YOLOv8n inference and return person-only detections."""
        if frame is None or not isinstance(frame, np.ndarray) or frame.size == 0 or frame.ndim < 2:
            logger.warning("Invalid frame passed to PersonDetector.detect")
            return []

        if self._model is None:
            return []

        try:
            results = self._model.predict(
                source=frame,
                classes=[self.config.person_class_id],
                conf=self.config.confidence_threshold,
                iou=self.config.iou_threshold,
                imgsz=self.config.imgsz,
                device=self.config.device,
                max_det=self.config.max_det,
                verbose=False,
            )
        except Exception as exc:
            self._status = "ERROR"
            logger.error("Person detection inference failed: %s", exc)
            return []

        if not results:
            return []

        boxes = getattr(results[0], "boxes", None)
        if boxes is None or len(boxes) == 0:
            return []

        detections: List[PersonDetection] = []
        xyxy_list = boxes.xyxy.tolist()
        conf_list = boxes.conf.tolist()
        cls_list = boxes.cls.tolist()

        for coords, conf, cls_id in zip(xyxy_list, conf_list, cls_list):
            cid = int(cls_id)
            score = float(conf)
            if cid != self.config.person_class_id:
                continue
            if score < self.config.confidence_threshold:
                continue
            detections.append(
                PersonDetection(
                    bbox=[float(c) for c in coords],
                    confidence=score,
                    class_id=cid,
                )
            )

        self._status = "READY"
        return detections
