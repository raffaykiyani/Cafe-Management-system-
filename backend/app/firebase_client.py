"""Firebase Admin SDK initialization with Cloud Firestore and Auth.

Supports two storage modes:
- ``firebase``: Live Cloud Firestore via ``firebase_admin``.
- ``memory``: Lightweight Firestore-compatible in-memory store for local
  development and automated testing when ``serviceAccountKey.json`` is not
  yet configured.
"""

from __future__ import annotations

import copy
import logging
import os
import threading
import uuid
from typing import Any, Iterator

from app.config import Settings, get_settings

logger = logging.getLogger(__name__)


# ---------------------------------------------------------------------------
# In-memory Firestore-compatible fallback (for tests & offline dev)
# ---------------------------------------------------------------------------


class InMemoryDocumentSnapshot:
    def __init__(self, doc_id: str, data: dict[str, Any] | None) -> None:
        self.id = doc_id
        self._data = copy.deepcopy(data) if data is not None else None

    @property
    def exists(self) -> bool:
        return self._data is not None

    def to_dict(self) -> dict[str, Any] | None:
        return copy.deepcopy(self._data) if self._data is not None else None


class InMemoryDocumentReference:
    def __init__(self, store: dict[str, dict[str, Any]], lock: threading.RLock, doc_id: str) -> None:
        self._store = store
        self._lock = lock
        self.id = doc_id

    def get(self) -> InMemoryDocumentSnapshot:
        with self._lock:
            return InMemoryDocumentSnapshot(self.id, self._store.get(self.id))

    def set(self, data: dict[str, Any], merge: bool = False) -> None:
        with self._lock:
            if merge and self.id in self._store:
                self._store[self.id].update(copy.deepcopy(data))
            else:
                self._store[self.id] = copy.deepcopy(data)

    def update(self, fields: dict[str, Any]) -> None:
        with self._lock:
            if self.id not in self._store:
                raise KeyError(f"Document {self.id} does not exist")
            self._store[self.id].update(copy.deepcopy(fields))

    def delete(self) -> None:
        with self._lock:
            self._store.pop(self.id, None)


class InMemoryQuery:
    def __init__(
        self,
        store: dict[str, dict[str, Any]],
        lock: threading.RLock,
        filters: list[tuple[str, str, Any]],
    ) -> None:
        self._store = store
        self._lock = lock
        self._filters = filters

    def where(self, field_path: str, op_string: str, value: Any) -> "InMemoryQuery":
        return InMemoryQuery(
            self._store, self._lock, [*self._filters, (field_path, op_string, value)]
        )

    def _matches(self, doc: dict[str, Any]) -> bool:
        for field_path, op_string, expected in self._filters:
            actual = doc.get(field_path)
            if op_string == "==" and actual != expected:
                return False
            if op_string == "!=" and actual == expected:
                return False
            if op_string == ">" and not (actual is not None and actual > expected):
                return False
            if op_string == ">=" and not (actual is not None and actual >= expected):
                return False
            if op_string == "<" and not (actual is not None and actual < expected):
                return False
            if op_string == "<=" and not (actual is not None and actual <= expected):
                return False
        return True

    def stream(self) -> Iterator[InMemoryDocumentSnapshot]:
        with self._lock:
            items = list(self._store.items())
        for doc_id, data in items:
            if self._matches(data):
                yield InMemoryDocumentSnapshot(doc_id, data)


class InMemoryCollectionReference:
    def __init__(self, store: dict[str, dict[str, Any]], lock: threading.RLock) -> None:
        self._store = store
        self._lock = lock

    def document(self, document_id: str | None = None) -> InMemoryDocumentReference:
        doc_id = document_id or uuid.uuid4().hex[:20]
        return InMemoryDocumentReference(self._store, self._lock, doc_id)

    def add(self, data: dict[str, Any]) -> tuple[None, InMemoryDocumentReference]:
        ref = self.document()
        ref.set(data)
        return None, ref

    def stream(self) -> Iterator[InMemoryDocumentSnapshot]:
        with self._lock:
            items = list(self._store.items())
        for doc_id, data in items:
            yield InMemoryDocumentSnapshot(doc_id, data)

    def where(self, field_path: str, op_string: str, value: Any) -> InMemoryQuery:
        return InMemoryQuery(self._store, self._lock, [(field_path, op_string, value)])


class InMemoryFirestoreClient:
    """Thread-safe in-memory Firestore-compatible client."""

    def __init__(self) -> None:
        self._collections: dict[str, dict[str, dict[str, Any]]] = {}
        self._lock = threading.RLock()

    def collection(self, name: str) -> InMemoryCollectionReference:
        with self._lock:
            store = self._collections.setdefault(name, {})
        return InMemoryCollectionReference(store, self._lock)

    def clear(self) -> None:
        with self._lock:
            self._collections.clear()


# ---------------------------------------------------------------------------
# Firebase client manager
# ---------------------------------------------------------------------------


class FirebaseManager:
    """Manages Firebase Admin SDK lifecycle and Firestore access."""

    def __init__(self) -> None:
        self._lock = threading.RLock()
        self._db: Any = None
        self._mode: str = "uninitialized"
        self._firebase_app: Any = None

    @property
    def mode(self) -> str:
        if self._db is None:
            self.initialize()
        return self._mode

    @property
    def is_firebase_active(self) -> bool:
        return self.mode == "firebase"

    def initialize(self, settings: Settings | None = None) -> None:
        with self._lock:
            if self._db is not None:
                return

            cfg = settings or get_settings()
            requested = cfg.storage_backend

            if requested == "memory":
                logger.info("Using in-memory Firestore store (STORAGE_BACKEND=memory).")
                self._db = InMemoryFirestoreClient()
                self._mode = "memory"
                return

            cred_exists = cfg.firebase_credentials_path.is_file()
            gac_exists = bool(os.getenv("GOOGLE_APPLICATION_CREDENTIALS"))

            if not cred_exists and not gac_exists:
                if requested == "firebase":
                    raise RuntimeError(
                        f"Firebase credentials not found at '{cfg.firebase_credentials_path}'. "
                        "Download serviceAccountKey.json from Firebase Console -> Project Settings "
                        "-> Service Accounts, or set STORAGE_BACKEND=memory for offline testing."
                    )
                logger.warning(
                    "Firebase service account key not found at '%s'. "
                    "Falling back to in-memory Firestore store. Place serviceAccountKey.json "
                    "in the backend folder to connect to live Firestore project '%s'.",
                    cfg.firebase_credentials_path,
                    cfg.firebase_project_id,
                )
                self._db = InMemoryFirestoreClient()
                self._mode = "memory"
                return

            import firebase_admin
            from firebase_admin import credentials, firestore

            if not firebase_admin._apps:
                if cred_exists:
                    cred = credentials.Certificate(str(cfg.firebase_credentials_path))
                else:
                    cred = credentials.ApplicationDefault()

                self._firebase_app = firebase_admin.initialize_app(
                    cred,
                    {
                        "projectId": cfg.firebase_project_id,
                        "storageBucket": cfg.firebase_storage_bucket,
                    },
                )
            else:
                self._firebase_app = firebase_admin.get_app()

            self._db = firestore.client(app=self._firebase_app)
            self._mode = "firebase"
            logger.info(
                "Connected to Firebase Cloud Firestore (project=%s).",
                cfg.firebase_project_id,
            )

    def get_db(self) -> Any:
        if self._db is None:
            self.initialize()
        return self._db

    def verify_id_token(self, id_token: str) -> dict[str, Any]:
        if not self.is_firebase_active:
            raise RuntimeError("Firebase Auth is not active in memory storage mode.")
        from firebase_admin import auth

        return auth.verify_id_token(id_token, app=self._firebase_app)

    def revoke_refresh_tokens(self, uid: str) -> bool:
        if not self.is_firebase_active:
            return False
        from firebase_admin import auth

        auth.revoke_refresh_tokens(uid, app=self._firebase_app)
        return True

    def reset_for_testing(self, use_memory: bool = True) -> None:
        with self._lock:
            if use_memory:
                self._db = InMemoryFirestoreClient()
                self._mode = "memory"
            else:
                self._db = None
                self._mode = "uninitialized"


firebase_manager = FirebaseManager()


def get_db() -> Any:
    """FastAPI dependency returning the active Firestore client."""
    return firebase_manager.get_db()
