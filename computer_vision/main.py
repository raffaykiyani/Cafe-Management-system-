from __future__ import annotations

import argparse
import json
import os
import time
from pathlib import Path
from typing import List

import cv2
import numpy as np
from dotenv import load_dotenv

from cameras.camera_manager import CameraManager, CameraStatus
from firebase.firebase_client import FirebaseClient
from firebase.firestore_writer import FirestoreOccupancyWriter
from occupancy.calibration_ui import draw_zones_overlay, run_calibration_mode
from occupancy.occupancy_engine import OccupancyEngine
from occupancy.person_detector import PersonDetector, PersonDetectorConfig
from occupancy.person_tracker import PersonTracker, TrackedPerson, TrackerConfig
from occupancy.table_zone_manager import TableZoneManager
from utils.logging_config import setup_logging


def parse_args() -> argparse.Namespace:
    parser = argparse.ArgumentParser(description="Cafe House Computer Vision Service (Phase 4)")
    parser.add_argument(
        "--mode",
        choices=["check", "live", "calibrate", "occupancy"],
        default="check",
        help="check | live (Phase 3) | calibrate (draw table polygons) | occupancy (Phase 4)",
    )
    parser.add_argument(
        "--config",
        default=os.getenv("CV_CAMERA_CONFIG_PATH", "config/camera_config.json"),
        help="Path to camera_config.json",
    )
    parser.add_argument(
        "--model-config",
        default=os.getenv("CV_MODEL_CONFIG_PATH", "config/model_config.json"),
        help="Path to model_config.json",
    )
    parser.add_argument(
        "--zones",
        default=os.getenv("CV_TABLE_ZONES_PATH", "config/table_zones.json"),
        help="Path to table_zones.json",
    )
    parser.add_argument(
        "--camera",
        default="occupancy",
        help="Camera key or camera_id ('all' supported in check mode)",
    )
    parser.add_argument(
        "--frames",
        type=int,
        default=3,
        help="Number of test frames in check mode",
    )
    parser.add_argument(
        "--firebase",
        action="store_true",
        help="Sync occupancy and camera status to Cloud Firestore (requires FIREBASE_CREDENTIALS_PATH)",
    )
    return parser.parse_args()


def _resize_for_display(frame: np.ndarray, max_width: int = 960) -> np.ndarray:
    if frame.shape[1] > max_width:
        scale = max_width / float(frame.shape[1])
        return cv2.resize(frame, (max_width, int(frame.shape[0] * scale)))
    return frame


def _draw_hud_and_tracks(
    frame: np.ndarray,
    tracks: List[TrackedPerson],
    cam_status: str,
    model_status: str,
    fps: float,
    paused: bool,
    summary_line: str = "",
) -> None:
    """Draw bounding boxes, tracking IDs, confidence, and status HUD in-place."""
    for tr in tracks:
        x1, y1, x2, y2 = [int(v) for v in tr.bbox]
        cv2.rectangle(frame, (x1, y1), (x2, y2), (46, 160, 67), 2)
        label = f"ID #{tr.track_id} ({tr.confidence:.2f})"
        cv2.rectangle(frame, (x1, max(0, y1 - 22)), (x1 + len(label) * 8 + 8, y1), (46, 160, 67), -1)
        cv2.putText(
            frame,
            label,
            (x1 + 4, max(14, y1 - 6)),
            cv2.FONT_HERSHEY_SIMPLEX,
            0.5,
            (255, 255, 255),
            1,
            cv2.LINE_AA,
        )

    box_h = 128 if summary_line else 104
    cv2.rectangle(frame, (8, 8), (460, box_h), (20, 20, 20), -1)
    cv2.putText(
        frame,
        f"Camera: {cam_status} | Model: {model_status}",
        (16, 30),
        cv2.FONT_HERSHEY_SIMPLEX,
        0.5,
        (240, 240, 240),
        1,
        cv2.LINE_AA,
    )
    cv2.putText(
        frame,
        f"FPS: {fps:.1f} | People: {len(tracks)}" + (" [PAUSED]" if paused else ""),
        (16, 56),
        cv2.FONT_HERSHEY_SIMPLEX,
        0.5,
        (180, 220, 255),
        1,
        cv2.LINE_AA,
    )
    if summary_line:
        cv2.putText(
            frame,
            summary_line,
            (16, 82),
            cv2.FONT_HERSHEY_SIMPLEX,
            0.46,
            (245, 213, 179),
            1,
            cv2.LINE_AA,
        )
    cv2.putText(
        frame,
        "Controls: [Q] Quit  [P] Pause  [R] Reset Tracker",
        (16, box_h - 16),
        cv2.FONT_HERSHEY_SIMPLEX,
        0.44,
        (200, 200, 200),
        1,
        cv2.LINE_AA,
    )


def _offline_canvas(width: int, height: int, cam_status: str, err: str) -> np.ndarray:
    canvas = np.zeros((max(240, height), max(320, width), 3), dtype=np.uint8)
    cv2.putText(canvas, f"CAMERA {cam_status}", (24, 60), cv2.FONT_HERSHEY_SIMPLEX, 0.8, (80, 80, 240), 2, cv2.LINE_AA)
    cv2.putText(
        canvas,
        err[:64] if err else "Waiting for smartphone stream...",
        (24, 100),
        cv2.FONT_HERSHEY_SIMPLEX,
        0.5,
        (220, 220, 220),
        1,
        cv2.LINE_AA,
    )
    cv2.putText(canvas, "Press [Q] to Quit or [R] to Retry/Reset", (24, 140), cv2.FONT_HERSHEY_SIMPLEX, 0.5, (180, 180, 180), 1, cv2.LINE_AA)
    return canvas


def run_check_mode(manager: CameraManager, camera_arg: str, frames: int, logger) -> int:
    targets = list(manager.cameras.keys()) if camera_arg == "all" else [camera_arg]
    try:
        for key in targets:
            cam = manager.get_camera(key)
            if cam is None:
                logger.error("Camera '%s' not found in config", key)
                continue
            if cam.open():
                captured = 0
                for _ in range(max(1, frames)):
                    ok, frame = cam.read_frame(allow_reconnect=False)
                    if ok and frame is not None:
                        captured += 1
                logger.info("[%s] Captured %d/%d test frames", cam.config.camera_id, captured, frames)
            else:
                logger.warning("[%s] Camera offline or unavailable: %s", cam.config.camera_id, cam.get_status()["last_error"])

        print(json.dumps(manager.get_all_statuses(), indent=2))
        return 0
    finally:
        manager.release_all()


def run_live_or_occupancy_mode(
    manager: CameraManager,
    camera_arg: str,
    model_config_path: Path,
    zones_path: Path,
    base_dir: Path,
    occupancy_mode: bool,
    enable_firebase: bool,
    logger,
) -> int:
    cam = manager.get_camera(camera_arg)
    if cam is None:
        logger.error("Camera '%s' not found in camera_config.json", camera_arg)
        return 1

    det_cfg = PersonDetectorConfig.from_json(model_config_path, base_dir=base_dir)
    trk_cfg = TrackerConfig.from_json(model_config_path)
    detector = PersonDetector(det_cfg)
    tracker = PersonTracker(detector, trk_cfg)

    zone_manager = TableZoneManager.from_json(zones_path) if occupancy_mode else None
    engine = OccupancyEngine(zone_manager) if zone_manager else None

    writer = None
    if occupancy_mode and enable_firebase:
        fb = FirebaseClient()
        if fb.is_configured:
            writer = FirestoreOccupancyWriter(fb.connect())
            writer.sync_table_overrides_from_firestore(engine)
        else:
            logger.warning("Firebase requested but FIREBASE_CREDENTIALS_PATH is missing/invalid; running locally.")

    window_name = (
        "Cafe House - Live Table Occupancy" if occupancy_mode else "Cafe House - Person Detection & ByteTrack"
    )
    paused = False
    frame_index = 0
    last_tracks: List[TrackedPerson] = []
    was_offline = not cam.open()
    prev_time = time.perf_counter()
    fps = 0.0

    try:
        while True:
            if not paused:
                ok, frame = cam.read_frame(allow_reconnect=True)
                status_info = cam.get_status()
                if ok and frame is not None:
                    frame = _resize_for_display(frame)
                    h, w = frame.shape[:2]
                    if was_offline:
                        tracker.reset()
                        last_tracks = []
                        was_offline = False

                    frame_index += 1
                    if frame_index % cam.config.frame_skip == 0 or not last_tracks:
                        last_tracks = tracker.update(frame)

                    summary_line = ""
                    if engine is not None and zone_manager is not None:
                        engine.update(last_tracks, w, h, camera_online=True)
                        if writer is not None:
                            writer.write_table_states(engine.states, cam.config.camera_id, status_info["status"])
                            writer.write_camera_status(status_info, fps=fps, model_status=detector.status)
                        s = engine.get_summary()
                        summary_line = (
                            f"Tables: {s['total_tables']} | Occ: {s['occupied']} | Avail: {s['available']} "
                            f"| Res: {s['reserved']} | {s['occupancy_percentage']:.0f}%"
                        )
                        draw_zones_overlay(frame, zone_manager, engine=engine)

                    now = time.perf_counter()
                    dt = max(1e-6, now - prev_time)
                    fps = 0.8 * fps + 0.2 * (1.0 / dt) if fps > 0 else (1.0 / dt)
                    prev_time = now

                    _draw_hud_and_tracks(
                        frame,
                        last_tracks,
                        status_info["status"],
                        detector.status,
                        fps,
                        paused=False,
                        summary_line=summary_line,
                    )
                    display_frame = frame
                else:
                    was_offline = True
                    last_tracks = []
                    if engine is not None:
                        engine.update([], cam.config.width, cam.config.height, camera_online=False)
                        if writer is not None:
                            writer.write_table_states(engine.states, cam.config.camera_id, status_info["status"])
                            writer.write_camera_status(status_info, fps=0.0, model_status=detector.status)
                    display_frame = _offline_canvas(
                        cam.config.width,
                        cam.config.height,
                        status_info["status"],
                        status_info.get("last_error", ""),
                    )
            else:
                display_frame = _offline_canvas(
                    cam.config.width,
                    cam.config.height,
                    CameraStatus.ONLINE.value if cam.get_status()["online"] else cam.get_status()["status"],
                    "Paused — press [P] to resume",
                )

            cv2.imshow(window_name, display_frame)
            key = cv2.waitKey(30 if not paused else 100) & 0xFF
            if key in (ord("q"), ord("Q")):
                break
            if key in (ord("p"), ord("P")):
                paused = not paused
                logger.info("Stream %s", "paused" if paused else "resumed")
            if key in (ord("r"), ord("R")):
                tracker.reset()
                last_tracks = []
                logger.info("Manual tracker reset requested")
        return 0
    except KeyboardInterrupt:
        logger.info("Interrupted by user; shutting down cleanly.")
        return 0
    finally:
        tracker.close()
        manager.release_all()
        cv2.destroyAllWindows()


def main() -> int:
    base_dir = Path(__file__).resolve().parent
    load_dotenv(base_dir / ".env")
    logger = setup_logging(os.getenv("CV_LOG_LEVEL", "INFO"), base_dir / "logs")

    args = parse_args()
    config_path = Path(args.config)
    if not config_path.is_absolute():
        config_path = base_dir / config_path

    model_config_path = Path(args.model_config)
    if not model_config_path.is_absolute():
        model_config_path = base_dir / model_config_path

    zones_path = Path(args.zones)
    if not zones_path.is_absolute():
        zones_path = base_dir / zones_path

    manager = CameraManager.from_json(config_path)
    if args.mode == "check":
        return run_check_mode(manager, args.camera, args.frames, logger)

    if args.mode == "calibrate":
        cam = manager.get_camera(args.camera)
        if cam is None:
            logger.error("Camera '%s' not found in config", args.camera)
            return 1
        zone_mgr = TableZoneManager.from_json(zones_path) if zones_path.exists() else TableZoneManager()
        det_cfg = PersonDetectorConfig.from_json(model_config_path, base_dir=base_dir)
        trk_cfg = TrackerConfig.from_json(model_config_path)
        detector = PersonDetector(det_cfg)
        tracker = PersonTracker(detector, trk_cfg)
        try:
            return run_calibration_mode(cam, zone_mgr, zones_path, tracker=tracker)
        finally:
            tracker.close()
            manager.release_all()

    return run_live_or_occupancy_mode(
        manager,
        args.camera,
        model_config_path,
        zones_path,
        base_dir,
        occupancy_mode=(args.mode == "occupancy"),
        enable_firebase=args.firebase,
        logger=logger,
    )


if __name__ == "__main__":
    raise SystemExit(main())
