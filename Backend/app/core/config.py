
import os
from pathlib import Path
from dotenv import load_dotenv

# Locate the Backend folder
BASE_DIR = Path(__file__).resolve().parents[2]

# Load environment variables
load_dotenv(BASE_DIR / ".env")


class Settings:
    PROJECT_NAME = "AI-Powered Cafe Management System"
    API_VERSION = "1.0.0"

    # Firebase configuration
    FIREBASE_PROJECT_ID = os.getenv("FIREBASE_PROJECT_ID")

    FIREBASE_CREDENTIALS_PATH = (
        BASE_DIR / "secrets" / "firebase-service-account.json"
    )

    # JWT configuration
    JWT_SECRET_KEY = os.getenv("JWT_SECRET_KEY")
    JWT_ALGORITHM = os.getenv("JWT_ALGORITHM", "HS256")


settings = Settings()
