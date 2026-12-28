from __future__ import annotations

import json
import logging
import os
import threading
import time
from dataclasses import dataclass, field
from enum import Enum
from pathlib import Path
from typing import Any, Callable, Dict, Optional, Tuple, Union
from urllib.parse import urlparse

import cv2
import numpy as np

logger = logging.getLogger("cafe_cv.camera_manager")

SUPPORTED_STREAM_SCHEMES = {"http", "https", "rtsp", "rtmp"}
PLACEHOLDER_SOURCES = {"", "YOUR_SMARTPHONE_STREAM_URL", "CHANGEME"}


class CameraStatus(str, Enum):
    ONLINE = "ONLINE"
    OFFLINE = "OFFLINE"
    RECONNECTING = "RECONNECTING"
    DISABLED = "DISABLED"


@dataclass
class CameraConfig:
    key: str
    camera_id: str
    label: str
    camera_type: str = "usb_camera"
    enabled: bool = True
    source: Union[int, str] = 0
    backend: str = "dshow"
    width: int = 640
    height: int = 480
    fps: int = 10
    frame_skip: int = 1
    capture_interval_sec: float = 0.0
    reconnect_delay_sec: float = 3.0
    max_consecutive_failures: int = 5
    open_timeout_ms: int = 5000
    read_timeout_ms: int = 5000

    @classmethod
    def from_dict(cls, key: str, raw: Dict[str, Any]) -> "CameraConfig":
        source_val: Union[int, str] = raw.get("source", 0)
        if isinstance(source_val, str) and source_val.strip().isdigit():
            source_val = int(source_val.strip())
        elif isinstance(source_val, str):
            source_val = source_val.strip()

        reconnect = raw.get("reconnect_interval", raw.get("reconnect_delay_sec", 3.0))
        cam_type = str(raw.get("type", "ip_camera" if isinstance(source_val, str) else "usb_camera")).lower()

        return cls(
            key=key,
            camera_id=str(raw.get("camera_id", f"cam_{key}")),
            label=str(raw.get("label", key.title())),
            camera_type=cam_type,
            enabled=bool(raw.get("enabled", True)),
            source=source_val,
            backend=str(raw.get("backend", "ffmpeg" if cam_type == "ip_camera" else "dshow")).lower(),
            width=int(raw.get("width", 640)),
            height=int(raw.get("height", 480)),
            fps=int(raw.get("fps", 10)),
            frame_skip=max(1, int(raw.get("frame_skip", 1))),
            capture_interval_sec=float(raw.get("capture_interval_sec", 0.0)),
            reconnect_delay_sec=max(0.1, float(reconnect)),
            max_consecutive_failures=max(1, int(raw.get("max_consecutive_failures", 5))),
            open_timeout_ms=max(500, int(raw.get("open_timeout_ms", 5000))),
            read_timeout_ms=max(500, int(raw.get("read_timeout_ms", 5000))),
        )


def validate_camera_source(config: CameraConfig) -> Optional[str]:
    """Return an error string if the configured source is invalid/unconfigured, else None."""
    if isinstance(config.source, int):
        if config.source < 0:
            return f"Invalid camera index: {config.source}"
        return None

    src = str(config.source).strip()
    if src in PLACEHOLDER_SOURCES:
        return "Smartphone IP camera stream URL is not configured yet (placeholder value)."

    if config.camera_type == "ip_camera" or "://" in src:
        parsed = urlparse(src)
        if parsed.scheme.lower() not in SUPPORTED_STREAM_SCHEMES or not parsed.netloc:
            return f"Invalid IP camera stream URL: {src}"
        return None

    # Local video file path fallback
    if not Path(src).exists():
        return f"Video source file not found: {src}"
    return None


def _resolve_backend_flag(backend_name: str) -> int:
    if os.name == "nt" and backend_name == "dshow":
        return cv2.CAP_DSHOW
    if os.name == "nt" and backend_name == "msmf":
        return cv2.CAP_MSMF
    if backend_name == "ffmpeg":
        return cv2.CAP_FFMPEG
    return cv2.CAP_ANY


def _default_capture_factory(source: Union[int, str], backend: str) -> Any:
    if isinstance(source, int):
        return cv2.VideoCapture(source, _resolve_backend_flag(backend))
    if backend == "ffmpeg":
        return cv2.VideoCapture(source, cv2.CAP_FFMPEG)
    return cv2.VideoCapture(source)


@dataclass
class ManagedCamera:
    config: CameraConfig
    capture_factory: Callable[[Union[int, str], str], Any] = _default_capture_factory
    _cap: Any = field(default=None, init=False, repr=False)
    _lock: threading.Lock = field(default_factory=threading.Lock, init=False, repr=False)
    _status: CameraStatus = field(default=CameraStatus.OFFLINE, init=False)
    _consecutive_failures: int = field(default=0, init=False)
    _last_frame_at: float = field(default=0.0, init=False)
    _last_reconnect_attempt: float = field(default=0.0, init=False)
    _last_error: str = field(default="", init=False)
    _actual_width: int = field(default=0, init=False)
    _actual_height: int = field(default=0, init=False)

    def __post_init__(self) -> None:
        if not self.config.enabled:
            self._status = CameraStatus.DISABLED

    def _configure_capture(self, cap: Any) -> None:
        for prop_name, val in (
            ("CAP_PROP_OPEN_TIMEOUT_MSEC", float(self.config.open_timeout_ms)),
            ("CAP_PROP_READ_TIMEOUT_MSEC", float(self.config.read_timeout_ms)),
        ):
            prop_id = getattr(cv2, prop_name, None)
            if prop_id is not None:
                try:
                    cap.set(prop_id, val)
                except Exception:
                    pass

        cap.set(cv2.CAP_PROP_FRAME_WIDTH, float(self.config.width))
        cap.set(cv2.CAP_PROP_FRAME_HEIGHT, float(self.config.height))
        cap.set(cv2.CAP_PROP_FPS, float(self.config.fps))
        cap.set(cv2.CAP_PROP_BUFFERSIZE, 1.0)

    def open(self) -> bool:
        """Initialize the OpenCV capture device or IP stream and apply settings."""
        with self._lock:
            if not self.config.enabled:
                self._status = CameraStatus.DISABLED
                return False

            validation_err = validate_camera_source(self.config)
            if validation_err is not None:
                self._status = CameraStatus.OFFLINE
                self._last_error = validation_err
                logger.warning("[%s] %s", self.config.camera_id, validation_err)
                return False

            self._release_unlocked()
            try:
                cap = self.capture_factory(self.config.source, self.config.backend)
            except Exception as exc:
                self._status = CameraStatus.OFFLINE
                self._last_error = f"Capture initialization error: {exc}"
                logger.error("[%s] %s", self.config.camera_id, self._last_error)
                return False

            if cap is None or not cap.isOpened():
                if cap is not None:
                    cap.release()
                self._status = CameraStatus.OFFLINE
                self._last_error = f"Unable to open camera source: {self.config.source}"
                logger.warning("[%s] %s", self.config.camera_id, self._last_error)
                return False

            self._configure_capture(cap)
            self._cap = cap
            self._actual_width = int(cap.get(cv2.CAP_PROP_FRAME_WIDTH) or self.config.width)
            self._actual_height = int(cap.get(cv2.CAP_PROP_FRAME_HEIGHT) or self.config.height)
            self._consecutive_failures = 0
            self._last_error = ""
            self._status = CameraStatus.ONLINE
            logger.info(
                "[%s] Camera opened (%s, %dx%d @ %d fps)",
                self.config.camera_id,
                self.config.camera_type,
                self._actual_width,
                self._actual_height,
                self.config.fps,
            )
            return True

    def read_frame(self, allow_reconnect: bool = True) -> Tuple[bool, Optional[np.ndarray]]:
        """Capture a single frame, handling failures and offline/reconnection transitions."""
        with self._lock:
            if not self.config.enabled:
                self._status = CameraStatus.DISABLED
                return False, None

            if self._cap is None or not self._cap.isOpened():
                self._status = CameraStatus.OFFLINE
                if not allow_reconnect:
                    return False, None
                if not self._try_reconnect_unlocked():
                    return False, None

            try:
                ok, frame = self._cap.read()
            except Exception as exc:
                ok, frame = False, None
                self._last_error = f"Frame read exception: {exc}"

            if ok and frame is not None and frame.size > 0:
                self._consecutive_failures = 0
                self._last_frame_at = time.time()
                self._last_error = ""
                self._status = CameraStatus.ONLINE
                return True, frame

            self._consecutive_failures += 1
            if not self._last_error:
                self._last_error = "Empty or failed frame read"

            if self._consecutive_failures >= self.config.max_consecutive_failures:
                if self._status != CameraStatus.OFFLINE:
                    logger.warning(
                        "[%s] Marking camera OFFLINE after %d consecutive failures",
                        self.config.camera_id,
                        self._consecutive_failures,
                    )
                self._status = CameraStatus.OFFLINE
                self._release_unlocked()
                if allow_reconnect:
                    self._try_reconnect_unlocked()

            return False, None

    def _try_reconnect_unlocked(self) -> bool:
        validation_err = validate_camera_source(self.config)
        if validation_err is not None:
            self._status = CameraStatus.OFFLINE
            self._last_error = validation_err
            return False

        now = time.time()
        if (now - self._last_reconnect_attempt) < self.config.reconnect_delay_sec:
            return False

        self._last_reconnect_attempt = now
        self._status = CameraStatus.RECONNECTING
        logger.info("[%s] Attempting camera reconnect...", self.config.camera_id)

        self._release_unlocked()
        try:
            cap = self.capture_factory(self.config.source, self.config.backend)
        except Exception as exc:
            self._status = CameraStatus.OFFLINE
            self._last_error = f"Reconnect failed: {exc}"
            return False

        if cap is None or not cap.isOpened():
            if cap is not None:
                cap.release()
            self._status = CameraStatus.OFFLINE
            self._last_error = f"Reconnect failed for source: {self.config.source}"
            return False

        self._configure_capture(cap)
        self._cap = cap
        self._actual_width = int(cap.get(cv2.CAP_PROP_FRAME_WIDTH) or self.config.width)
        self._actual_height = int(cap.get(cv2.CAP_PROP_FRAME_HEIGHT) or self.config.height)
        self._consecutive_failures = 0
        self._last_error = ""
        self._status = CameraStatus.ONLINE
        logger.info("[%s] Camera reconnected successfully", self.config.camera_id)
        return True

    def get_status(self) -> Dict[str, Any]:
        with self._lock:
            return {
                "key": self.config.key,
                "camera_id": self.config.camera_id,
                "label": self.config.label,
                "type": self.config.camera_type,
                "enabled": self.config.enabled,
                "status": self._status.value,
                "online": self._status == CameraStatus.ONLINE,
                "width": self._actual_width or self.config.width,
                "height": self._actual_height or self.config.height,
                "fps": self.config.fps,
                "frame_skip": self.config.frame_skip,
                "consecutive_failures": self._consecutive_failures,
                "last_frame_at": self._last_frame_at,
                "last_error": self._last_error,
            }

    def _release_unlocked(self) -> None:
        if self._cap is not None:
            try:
                self._cap.release()
            except Exception:
                pass
            self._cap = None

    def release(self) -> None:
        with self._lock:
            self._release_unlocked()
            if self.config.enabled:
                self._status = CameraStatus.OFFLINE


class CameraManager:
    """Loads camera configurations from JSON and manages camera lifecycles."""

    def __init__(
        self,
        configs: Dict[str, CameraConfig],
        runtime_config: Optional[Dict[str, Any]] = None,
        capture_factory: Callable[[Union[int, str], str], Any] = _default_capture_factory,
    ) -> None:
        self.runtime_config = runtime_config or {}
        self.cameras: Dict[str, ManagedCamera] = {
            key: ManagedCamera(config=cfg, capture_factory=capture_factory)
            for key, cfg in configs.items()
        }
        self._apply_cpu_limits()

    def _apply_cpu_limits(self) -> None:
        threads = int(os.getenv("CV_CPU_THREADS", self.runtime_config.get("cpu_threads", 2)))
        try:
            cv2.setNumThreads(max(1, threads))
        except Exception:
            pass

    @classmethod
    def from_json(
        cls,
        config_path: str | Path,
        capture_factory: Callable[[Union[int, str], str], Any] = _default_capture_factory,
    ) -> "CameraManager":
        path = Path(config_path)
        if not path.exists():
            raise FileNotFoundError(f"Camera config file not found: {path}")

        with path.open("r", encoding="utf-8") as fh:
            payload = json.load(fh)

        runtime = payload.get("runtime", {})
        raw_cameras = payload.get("cameras", {})
        configs: Dict[str, CameraConfig] = {}

        for key, cam_dict in raw_cameras.items():
            cfg = CameraConfig.from_dict(key, cam_dict)
            env_keys = [
                f"{key.upper()}_CAMERA_SOURCE",
                f"{cfg.camera_id.upper()}_SOURCE",
            ]
            for env_key in env_keys:
                env_override = os.getenv(env_key, "").strip()
                if env_override:
                    cfg.source = int(env_override) if env_override.isdigit() else env_override
                    if not isinstance(cfg.source, int) and "://" in str(cfg.source):
                        cfg.camera_type = "ip_camera"
                        cfg.backend = "ffmpeg"
                    break
            configs[key] = cfg

        return cls(configs=configs, runtime_config=runtime, capture_factory=capture_factory)

    def open_all(self) -> Dict[str, bool]:
        return {key: cam.open() for key, cam in self.cameras.items()}

    def get_camera(self, key: str) -> Optional[ManagedCamera]:
        if key in self.cameras:
            return self.cameras[key]
        for cam in self.cameras.values():
            if cam.config.camera_id == key:
                return cam
        return None

    def get_all_statuses(self) -> Dict[str, Dict[str, Any]]:
        return {key: cam.get_status() for key, cam in self.cameras.items()}

    def release_all(self) -> None:
        for cam in self.cameras.values():
            cam.release()

    def __enter__(self) -> "CameraManager":
        self.open_all()
        return self

    def __exit__(self, exc_type: Any, exc: Any, tb: Any) -> None:
        self.release_all()
