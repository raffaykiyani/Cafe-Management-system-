"""
Offline YOLOv8 -> TensorFlow Lite / LiteRT Export Script for CafeManagement Android App.

Usage (on Linux / macOS / WSL2):
    python export_tflite.py
    # or with FP32 (unquantized):
    python export_tflite.py --quantize fp32 --imgsz 640

Note for Windows users:
    Ultralytics 8.4+ LiteRT/TFLite export requires Linux x86_64 or macOS
    (ai-edge-litert does not publish Windows wheels). On Windows, run this
    script inside WSL2 (Ubuntu) or export via Google Colab, then place the
    resulting file at:
        app/src/main/assets/yolov8n.tflite
"""

import argparse
import platform
import shutil
import sys
from pathlib import Path
from ultralytics import YOLO


def main() -> None:
    parser = argparse.ArgumentParser(description="Export YOLOv8n .pt to TFLite/LiteRT for Android")
    parser.add_argument("--weights", default="models/yolov8n.pt", help="Path to .pt weights")
    parser.add_argument("--imgsz", type=int, default=640, help="Model input size (e.g., 480 or 640)")
    parser.add_argument(
        "--quantize",
        default="w8a32",
        choices=["w8a32", "fp32"],
        help="Quantization mode: 'w8a32' (dynamic INT8 weights, float32 I/O) or 'fp32' (full float32)",
    )
    parser.add_argument(
        "--assets-dir",
        default="../app/src/main/assets",
        help="Target Android assets directory",
    )
    args = parser.parse_args()

    weights_path = Path(args.weights).resolve()
    assets_dir = Path(args.assets_dir).resolve()
    assets_dir.mkdir(parents=True, exist_ok=True)

    print(f"Loading model: {weights_path}")
    model = YOLO(str(weights_path))

    # Always write labels.txt ordered by class index (works on all OSes)
    names = model.names
    labels_path = assets_dir / "labels.txt"
    with labels_path.open("w", encoding="utf-8") as f:
        for idx in sorted(names.keys()):
            f.write(f"{names[idx]}\n")
    print(f"Wrote {len(names)} class labels to: {labels_path}")

    if platform.system() == "Windows":
        print(
            "\n[!] Ultralytics LiteRT/TFLite export is only supported on Linux x86_64 and macOS.\n"
            "    To generate yolov8n.tflite on Windows, use one of these two options:\n\n"
            "    Option A — WSL2 (Ubuntu on Windows):\n"
            "      wsl -e bash -c \"pip install -q ultralytics && yolo export model='models/yolov8n.pt' format=litert quantize=w8a32 imgsz=640\"\n\n"
            "    Option B — Google Colab (1 minute):\n"
            "      !pip install -q ultralytics\n"
            "      from ultralytics import YOLO\n"
            "      YOLO('yolov8n.pt').export(format='litert', imgsz=640, quantize='w8a32')\n\n"
            f"    Then copy the exported .tflite file to:\n"
            f"      {assets_dir / 'yolov8n.tflite'}\n"
        )
        sys.exit(0)

    quant_arg = None if args.quantize == "fp32" else args.quantize
    exported_path = Path(
        model.export(format="litert", imgsz=args.imgsz, quantize=quant_arg)
    )

    target_tflite = assets_dir / "yolov8n.tflite"
    shutil.copy2(exported_path, target_tflite)
    print(f"Copied TFLite model to: {target_tflite}")


if __name__ == "__main__":
    main()
