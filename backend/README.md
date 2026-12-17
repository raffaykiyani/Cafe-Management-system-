# Cafe House — Python + Firebase Backend

FastAPI + Firebase Admin SDK (Cloud Firestore & Firebase Auth) backend for the **CafeManagement** Android app (`com.example.cafemanagement`, Firebase project `ai-cafe-management-system`).

## Folder Structure

```text
backend/
├── app/
│   ├── main.py              # FastAPI app, CORS, lifespan, /health
│   ├── config.py            # .env configuration
│   ├── firebase_client.py   # Firebase Admin SDK (Firestore + Auth) & memory fallback
│   ├── dependencies.py      # Firebase ID token verification
│   ├── schemas/             # Pydantic request/response models
│   ├── services/            # Firestore business logic per module
│   └── routers/             # REST endpoints (/api/v1/...)
├── scripts/
│   └── seed_firestore.py    # Seeds default 12 tables, menu items & sample inventory
├── tests/
│   └── test_api.py          # Pytest integration suite
├── .env.example
├── requirements.txt
└── run.bat                  # Quick start script for Windows
```

## Setup

### 1. Connect Firebase Service Account
1. Open [Firebase Console](https://console.firebase.google.com/) → select **`ai-cafe-management-system`**.
2. Go to **Project Settings → Service accounts → Generate new private key**.
3. Save the downloaded JSON file as:
   ```text
   backend/serviceAccountKey.json
   ```
4. Copy `.env.example` to `.env` (optional — defaults already match `ai-cafe-management-system`):
   ```powershell
   Copy-Item .env.example .env
   ```
   > **Note:** If `serviceAccountKey.json` is not placed yet and `STORAGE_BACKEND=auto`, the server automatically starts with an in-memory Firestore-compatible store so you can test immediately. Once `serviceAccountKey.json` is added, it connects directly to live Cloud Firestore.

### 2. Run the Backend Server
```powershell
cd backend
.\.venv\Scripts\python.exe -m uvicorn app.main:app --host 0.0.0.0 --port 8000 --reload
```
Or double-click / run `.\run.bat`.

Interactive API docs (Swagger UI): **http://localhost:8000/docs**  
Health check: **http://localhost:8000/health**

### 3. Seed Starter Data (Optional)
```powershell
cd backend
.\.venv\Scripts\python.exe scripts\seed_firestore.py
```

### 4. Run Tests
```powershell
cd backend
.\.venv\Scripts\pytest.exe -v
```

## API Endpoints (`/api/v1`)

| Screen | Method & Endpoint | Description |
|---|---|---|
| **Login & JWT Auth** | `POST /api/v1/auth/register` | Create staff account (salted PBKDF2-SHA256) & issue JWT access + refresh tokens |
| | `POST /api/v1/auth/login` | Authenticate staff (demo: `staff@cafehouse.local` / `Cafe@1234`) & issue JWTs |
| | `POST /api/v1/auth/refresh` | Exchange valid refresh JWT for new access + refresh tokens |
| | `GET /api/v1/auth/me` | Verify active Bearer JWT and return signed-in staff identity |
| | `POST /api/v1/auth/logout` | Revoke active JWT session (bumps `sessionVersion`) & Firebase tokens |
| **Staff Dashboard** | `GET /api/v1/dashboard` | Today's orders, pending/ready counts, revenue, table occupancy, low-stock count & latest 5 orders |
| **New & Manage Orders** | `GET /api/v1/orders` | List orders with `status`, `scope=today\|all`, `search` + statistics |
| | `POST /api/v1/orders` | Create new order (auto-increments `orderNumber` from 1001) |
| | `PATCH /api/v1/orders/{id}/status` | Update status (`Pending`, `Preparing`, `Ready`, `Completed`, `Cancelled`) |
| | `POST /api/v1/orders/{id}/payment` | Record payment (`Cash`, `Card`, `Mobile Wallet`) |
| | `GET /api/v1/orders/{id}/bill` | Generate itemized invoice/bill |
| **Manage Menu** | `GET/POST /api/v1/menu` | List (filter by `category`, `search`) or add menu item |
| | `PUT/DELETE /api/v1/menu/{id}` | Edit or delete menu item |
| | `POST /api/v1/menu/initialize` | Seed starter Cappuccino, Cold Coffee & Club Sandwich |
| **Manage Inventory** | `GET/POST /api/v1/inventory` | List supplies with `CRITICAL`/`LOW STOCK`/`IN STOCK` status & valuation |
| | `GET /api/v1/inventory/summary` | Total items, low stock count, total inventory value |
| | `PUT/DELETE /api/v1/inventory/{id}` | Edit or delete inventory supply |
| **Manage Tables** | `GET/POST /api/v1/tables` | List tables (auto-seeds Table 01–12) or create table + optional first reservation |
| | `PUT /api/v1/tables/{id}` | Edit table name, seats, location, status |
| | `PATCH /api/v1/tables/{id}/status` | Update table status with reservation rules |
| | `DELETE /api/v1/tables/{id}` | Delete table and cascade-remove its reservations |
| **Reservations** | `GET/POST /api/v1/reservations` | List/filter reservations or create booking with overlap detection |
| | `PUT /api/v1/reservations/{id}` | Edit active reservation with conflict checks |
| | `POST /api/v1/reservations/{id}/cancel` | Cancel reservation and recalculate table availability |
| **Staff Reports** | `GET /api/v1/reports` | `today`, `yesterday`, or `last_7_days` charts & KPIs |
| | `POST /api/v1/reports/ai-summary` | Generate AI report insights (built-in engine + optional Gemini API) |
| **Staff Profile** | `GET/PUT /api/v1/staff/profile` | Fetch or update staff member profile in Firestore |
| | `POST /api/v1/staff/logout` | Revoke Firebase refresh tokens |

## Android Emulator Connection
The Android app's `ApiClient` points to **`http://10.0.2.2:8000/api/v1`** by default (which routes to your PC's `localhost:8000` from an Android Emulator).  
If running on a physical Android phone on the same Wi-Fi, update `BASE_URL` in `app/src/main/java/com/example/cafemanagement/api/ApiClient.java` to your PC's local IP (e.g., `http://192.168.1.10:8000/api/v1`).
