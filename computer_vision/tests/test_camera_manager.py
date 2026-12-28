from __future__ import annotations

import sys
from pathlib import Path

import cv2
import numpy as np

CV_ROOT = Path(__file__).resolve().parents[1]
if str(CV_ROOT) not in sys.path:
    sys.path.insert(0, str(CV_ROOT))

from cameras.camera_manager import (
    CameraConfig,
    CameraManager,
    CameraStatus,
    ManagedCamera,
    validate_camera_source,
)


class FakeVideoCapture:
    def __init__(
        self,
        opened: bool = True,
        frames_before_fail: int = 10,
        width: int = 640,
        height: int = 480,
    ) -> None:
        self._opened = opened
        self._frames_left = frames_before_fail
        self._props = {
            cv2.CAP_PROP_FRAME_WIDTH: float(width),
            cv2.CAP_PROP_FRAME_HEIGHT: float(height),
            cv2.CAP_PROP_FPS: 10.0,
        }
        self.released = False

    def isOpened(self) -> bool:
        return self._opened and not self.released

    def set(self, prop_id: int, value: float) -> bool:
        self._props[prop_id] = float(value)
        return True

    def get(self, prop_id: int) -> float:
        return self._props.get(prop_id, 0.0)

    def read(self):
        if not self.isOpened() or self._frames_left <= 0:
            return False, None
        self._frames_left -= 1
        w = int(self._props.get(cv2.CAP_PROP_FRAME_WIDTH, 640))
        h = int(self._props.get(cv2.CAP_PROP_FRAME_HEIGHT, 480))
        return True, np.zeros((h, w, 3), dtype=np.uint8)

    def release(self) -> None:
        self.released = True
        self._opened = False


def test_load_camera_config_json() -> None:
    cfg_path = CV_ROOT / "config" / "camera_config.json"
    manager = CameraManager.from_json(cfg_path, capture_factory=lambda s, b: FakeVideoCapture())
    assert manager.get_camera("occupancy") is not None
    assert manager.get_camera("cam_overhead_seating") is not None
    assert manager.get_camera("inventory") is not None
    assert manager.cameras["occupancy"].config.camera_type == "ip_camera"
    assert manager.cameras["occupancy"].config.width == 640
    assert manager.cameras["occupancy"].config.height == 480
    manager.release_all()


def test_valid_ip_camera_stream_mocked() -> None:
    cfg = CameraConfig(
        key="occupancy",
        camera_id="cam_overhead_seating",
        label="Smartphone Stream",
        camera_type="ip_camera",
        source="http://192.168.1.50:8080/video",
        backend="ffmpeg",
        width=640,
        height=480,
        fps=10,
        frame_skip=2,
        reconnect_delay_sec=0.1,
    )
    assert validate_camera_source(cfg) is None
    cam = ManagedCamera(config=cfg, capture_factory=lambda s, b: FakeVideoCapture(opened=True))
    assert cam.open() is True
    ok, frame = cam.read_frame()
    assert ok is True
    assert frame is not None and frame.shape == (480, 640, 3)
    assert cam.get_status()["status"] == CameraStatus.ONLINE.value
    cam.release()
    assert cam.get_status()["status"] == CameraStatus.OFFLINE.value


def test_invalid_and_placeholder_ip_urls_rejected() -> None:
    placeholder_cfg = CameraConfig(
        key="occupancy",
        camera_id="cam_overhead_seating",
        label="Placeholder",
        camera_type="ip_camera",
        source="YOUR_SMARTPHONE_STREAM_URL",
    )
    assert validate_camera_source(placeholder_cfg) is not None
    cam1 = ManagedCamera(config=placeholder_cfg, capture_factory=lambda s, b: FakeVideoCapture(opened=True))
    assert cam1.open() is False
    assert cam1.get_status()["status"] == CameraStatus.OFFLINE.value

    bad_url_cfg = CameraConfig(
        key="occupancy",
        camera_id="cam_bad",
        label="Bad URL",
        camera_type="ip_camera",
        source="ftp://invalid-scheme/stream",
    )
    assert validate_camera_source(bad_url_cfg) is not None
    cam2 = ManagedCamera(config=bad_url_cfg, capture_factory=lambda s, b: FakeVideoCapture(opened=True))
    assert cam2.open() is False
    assert cam2.get_status()["status"] == CameraStatus.OFFLINE.value


def test_camera_marks_offline_after_consecutive_failures_and_reconnects() -> None:
    attempts = {"count": 0}

    def factory(source, backend):
        attempts["count"] += 1
        if attempts["count"] == 1:
            return FakeVideoCapture(opened=True, frames_before_fail=1)
        return FakeVideoCapture(opened=True, frames_before_fail=5)

    cfg = CameraConfig(
        key="occupancy",
        camera_id="cam_retry",
        label="Retry Cam",
        camera_type="ip_camera",
        source="rtsp://192.168.1.50:8554/live",
        reconnect_delay_sec=0.1,
        max_consecutive_failures=2,
    )
    cam = ManagedCamera(config=cfg, capture_factory=factory)
    assert cam.open() is True

    ok1, _ = cam.read_frame()
    assert ok1 is True

    ok2, _ = cam.read_frame()
    assert ok2 is False
    assert cam.get_status()["consecutive_failures"] == 1

    ok3, _ = cam.read_frame(allow_reconnect=True)
    assert ok3 is False
    assert attempts["count"] == 2
    assert cam.get_status()["status"] == CameraStatus.ONLINE.value

    ok4, frame4 = cam.read_frame()
    assert ok4 is True
    assert frame4 is not None
    cam.release()


def test_unavailable_camera_stays_offline_gracefully() -> None:
    cfg = CameraConfig(
        key="inventory",
        camera_id="cam_missing",
        label="Missing Cam",
        source=99,
        max_consecutive_failures=2,
    )
    cam = ManagedCamera(config=cfg, capture_factory=lambda s, b: FakeVideoCapture(opened=False))
    assert cam.open() is False
    status = cam.get_status()
    assert status["status"] == CameraStatus.OFFLINE.value
    assert status["online"] is False
    ok, frame = cam.read_frame(allow_reconnect=False)
    assert ok is False
    assert frame is None


def test_disabled_camera_status() -> None:
    cfg = CameraConfig(key="inventory", camera_id="cam_disabled", label="Disabled", enabled=False)
    cam = ManagedCamera(config=cfg, capture_factory=lambda s, b: FakeVideoCapture(opened=True))
    assert cam.open() is False
    assert cam.get_status()["status"] == CameraStatus.DISABLED.value
