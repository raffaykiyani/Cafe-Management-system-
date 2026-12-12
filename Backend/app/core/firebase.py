
import firebase_admin
from firebase_admin import credentials, firestore

from app.core.config import settings

# Initialize Firebase only once
if not firebase_admin._apps:
    if not settings.FIREBASE_PROJECT_ID:
        raise ValueError("FIREBASE_PROJECT_ID is missing from .env")

    if not settings.FIREBASE_CREDENTIALS_PATH.exists():
        raise FileNotFoundError(
            "Firebase service account JSON file was not found."
        )

    credential = credentials.Certificate(
        str(settings.FIREBASE_CREDENTIALS_PATH)
    )

    firebase_admin.initialize_app(
        credential,
        {
            "projectId": settings.FIREBASE_PROJECT_ID
        }
    )

# Create Firestore database connection
db = firestore.client()
