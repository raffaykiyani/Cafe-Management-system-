"""Application configuration loaded from environment variables / .env."""

from __future__ import annotations

import os
from functools import lru_cache
from pathlib import Path

from dotenv import load_dotenv

BACKEND_ROOT = Path(__file__).resolve().parent.parent
load_dotenv(BACKEND_ROOT / ".env")


class Settings:
    """Centralized backend settings."""

    def __init__(self) -> None:
        self.app_name: str = "Cafe House Staff Management API"
        self.app_version: str = "1.0.0"

        # Matches app/google-services.json
        self.firebase_project_id: str = os.getenv(
            "FIREBASE_PROJECT_ID", "ai-cafe-management-system"
        )
        self.firebase_storage_bucket: str = os.getenv(
            "FIREBASE_STORAGE_BUCKET",
            "ai-cafe-management-system.firebasestorage.app",
        )

        cred_env = os.getenv("FIREBASE_CREDENTIALS_PATH", "./serviceAccountKey.json")
        cred_path = Path(cred_env)
        if not cred_path.is_absolute():
            cred_path = (BACKEND_ROOT / cred_path).resolve()
        self.firebase_credentials_path: Path = cred_path

        self.storage_backend: str = os.getenv("STORAGE_BACKEND", "auto").strip().lower()
        self.require_auth: bool = (
            os.getenv("REQUIRE_AUTH", "false").strip().lower() == "true"
        )

        self.default_staff_uid: str = os.getenv("DEFAULT_STAFF_UID", "staff-default")
        self.default_staff_name: str = os.getenv("DEFAULT_STAFF_NAME", "Staff Member")
        self.default_staff_email: str = os.getenv(
            "DEFAULT_STAFF_EMAIL", "staff@cafehouse.local"
        )
        self.default_staff_password: str = os.getenv(
            "DEFAULT_STAFF_PASSWORD", "Cafe@1234"
        )
        self.default_staff_role: str = os.getenv("DEFAULT_STAFF_ROLE", "Café Staff")

        # JWT Session configuration
        self.jwt_secret_key: str = os.getenv(
            "JWT_SECRET_KEY",
            "cafe-house-dev-jwt-secret-change-in-production-2026",
        )
        self.jwt_algorithm: str = os.getenv("JWT_ALGORITHM", "HS256")
        self.jwt_access_token_expire_minutes: int = int(
            os.getenv("JWT_ACCESS_TOKEN_EXPIRE_MINUTES", "60")
        )
        self.jwt_refresh_token_expire_days: int = int(
            os.getenv("JWT_REFRESH_TOKEN_EXPIRE_DAYS", "7")
        )

        self.gemini_api_key: str = os.getenv("GEMINI_API_KEY", "").strip()

        self.host: str = os.getenv("APP_HOST", "0.0.0.0")
        self.port: int = int(os.getenv("APP_PORT", "8000"))

        raw_origins = os.getenv("CORS_ORIGINS", "*")
        self.cors_origins: list[str] = [
            o.strip() for o in raw_origins.split(",") if o.strip()
        ] or ["*"]


@lru_cache(maxsize=1)
def get_settings() -> Settings:
    return Settings()
