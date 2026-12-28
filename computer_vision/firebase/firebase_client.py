from __future__ import annotations

import logging
import os
from pathlib import Path
from typing import Any, Optional

logger = logging.getLogger("cafe_cv.firebase_client")


class FirebaseClient:
    """Initializes Firebase Admin SDK securely from an external service-account path."""

    def __init__(self, credentials_path: Optional[str | Path] = None) -> None:
        self.credentials_path = str(
            credentials_path or os.getenv("FIREBASE_CREDENTIALS_PATH", "")
        ).strip()
        self._app: Any = None
        self._db: Any = None

    @property
    def is_configured(self) -> bool:
        return bool(self.credentials_path) and Path(self.credentials_path).exists()

    def connect(self) -> Any:
        if self._db is not None:
            return self._db
        if not self.credentials_path:
            raise FileNotFoundError(
                "FIREBASE_CREDENTIALS_PATH is not set. Point it to your serviceAccountKey.json outside Android/Git."
            )
        cred_file = Path(self.credentials_path)
        if not cred_file.exists():
            raise FileNotFoundError(f"Firebase service account file not found: {cred_file}")

        import firebase_admin
        from firebase_admin import credentials, firestore

        if not firebase_admin._apps:
            cred = credentials.Certificate(str(cred_file))
            self._app = firebase_admin.initialize_app(cred)
        else:
            self._app = firebase_admin.get_app()

        self._db = firestore.client(app=self._app)
        logger.info("Connected to Cloud Firestore via Firebase Admin SDK")
        return self._db

    @property
    def db(self) -> Any:
        return self.connect()
