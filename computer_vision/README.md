# AI Café Management System — Computer Vision Service

Standalone Python computer vision service for **Cafe House** (Windows 10, CPU-optimized for Intel Core i5 6th Gen / 8 GB RAM).  
Communicates directly with Firebase via Firebase Admin SDK in Phase 5+ (no FastAPI backend required).

## Python Compatibility
- Verified on **Python 3.14.7** (`torch 2.16.0`, `ultralytics 8.4.251`, `opencv-python 5.1.0.95`, `lap 0.5.14`, `firebase-admin 7.8.0`).
- **Python 3.12.10** is also installed on this machine if you ever want a separate 3.12 `.venv`.

## Setup (Windows 10 PowerShell)

```powershell
cd "C:\Users\Laptop Lab\AndroidStudioProjects\CafeManagement\computer_vision"
python -m venv .venv
.\.venv\Scripts\python.exe -m pip install --upgrade pip
.\.venv\Scripts\python.exe -m pip install -r requirements.txt
Copy-Item .env.example .env
```

---

## Automated Tests (No Camera Required)

```powershell
cd "C:\Users\Laptop Lab\AndroidStudioProjects\CafeManagement\computer_vision"
.\.venv\Scripts\python.exe -m pytest tests/ -v
```

---

## Tomorrow's Real Café Testing Guide (Step-by-Step)

1. **Connect smartphone to café Wi-Fi**: Connect both your Android smartphone and your Lenovo laptop to the **same** café Wi-Fi network.
2. **Start IP Webcam on smartphone**: Open **IP Webcam** (or DroidCam), tap **Start server**, and note the IPv4 address shown on screen (e.g. `http://192.168.1.50:8080`).  
   *(Recommended in IP Webcam → Video Preferences: set Video Resolution to `640x480` to reduce Wi-Fi lag and CPU load.)*
3. **Configure the stream URL (kept out of Git)**: Open `computer_vision\.env` and set:
   ```env
   OCCUPANCY_CAMERA_SOURCE=http://<PHONE_IP>:8080/video
   ```
4. **Position smartphone**: Mount the phone at an elevated corner/angle overlooking the café tables so table surfaces and seated customers are clearly visible and aisles are distinct from table seats.
5. **Run camera connectivity check**:
   ```powershell
   cd "C:\Users\Laptop Lab\AndroidStudioProjects\CafeManagement\computer_vision"
   .\.venv\Scripts\python.exe main.py --mode check --camera occupancy --frames 5
   ```
   Verify `"status": "ONLINE"` and `Captured 5/5 test frames`.
6. **Open calibration mode**:
   ```powershell
   .\.venv\Scripts\python.exe main.py --mode calibrate --camera occupancy
   ```
7. **Draw polygons around actual café tables**:
   - Press **`F`** to freeze a clear frame of the tables.
   - **Left-click** the 4+ corners around a table seat area (avoid extending into walking aisles).
   - Press **`Enter`** and type the `Table ID` (e.g., `table_1`) and `Table Name` (e.g., `Table 1`) in PowerShell when prompted.
   - Use **`U`** to undo a point, **`C`** to clear a draft, **Right-click** + **`D`** to delete a zone.
8. **Save the zones**: Press **`S`** to save normalized coordinates to `config/table_zones.json`, then **`Q`** to quit calibration.
9. **Start live occupancy detection**:
   ```powershell
   .\.venv\Scripts\python.exe main.py --mode occupancy --camera occupancy
   ```
10. **Test empty vs occupied tables**:
    - With no one seated, verify tables show `Available` (green).
    - Have 1–2 people sit at a calibrated table for at least `4` seconds (`occupancy_confirmation_sec` in `config/table_zones.json`) and verify it turns `Occupied` with the correct people count.
    - Have them leave and wait `6` seconds (`departure_confirmation_sec`) to verify it returns to `Available`.
11. **Test people walking past tables**: Walk through the aisle / across the edge of a table for 1–2 seconds and verify the table does **not** falsely switch to `Occupied`.
12. **Troubleshooting**:
    - *Camera `OFFLINE` / connection error*: Confirm phone and laptop are on the same Wi-Fi, IP Webcam server is running, and `.env` ends with `/video`.
    - *Low FPS*: Lower IP Webcam resolution to `640x480` or increase `frame_skip` from `2` to `3` in `config/camera_config.json`.
    - *Missed detections / false aisle triggers*: Adjust `polygon` boundaries tightly around chairs/tables in `--mode calibrate`, or tune `occupancy_confirmation_sec` and `min_confidence` in `config/table_zones.json`.
