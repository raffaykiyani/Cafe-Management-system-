"""JWT authentication, salted password hashing, and session management service."""

from __future__ import annotations

import hashlib
import hmac
import re
import secrets
import time
import uuid
from typing import Any

import jwt
from fastapi import HTTPException, status

from app.config import Settings, get_settings
from app.firebase_client import firebase_manager
from app.schemas.auth import (
    AuthLogoutResponse,
    AuthUserResponse,
    LoginRequest,
    RefreshTokenRequest,
    RegisterRequest,
    TokenResponse,
)
from app.services.time_utils import now_ms

STAFF_COLLECTION = "staff"
EMAIL_REGEX = re.compile(r"^[^@\s]+@[^@\s]+\.[^@\s]+$")
PBKDF2_ITERATIONS = 260_000


def _normalize_email(email: str) -> str:
    cleaned = email.strip().lower()
    if not EMAIL_REGEX.match(cleaned):
        raise HTTPException(
            status_code=status.HTTP_400_BAD_REQUEST,
            detail="Please enter a valid email address.",
        )
    return cleaned


def hash_password(password: str, salt: str | None = None) -> str:
    salt_hex = salt or secrets.token_hex(16)
    dk = hashlib.pbkdf2_hmac(
        "sha256",
        password.encode("utf-8"),
        salt_hex.encode("utf-8"),
        PBKDF2_ITERATIONS,
    )
    return f"pbkdf2_sha256${PBKDF2_ITERATIONS}${salt_hex}${dk.hex()}"


def verify_password(password: str, stored_hash: str) -> bool:
    try:
        scheme, iter_str, salt_hex, expected_hex = stored_hash.split("$", 3)
        if scheme != "pbkdf2_sha256":
            return False
        dk = hashlib.pbkdf2_hmac(
            "sha256",
            password.encode("utf-8"),
            salt_hex.encode("utf-8"),
            int(iter_str),
        )
        return hmac.compare_digest(dk.hex(), expected_hex)
    except Exception:
        return False


def _initial_for(name: str) -> str:
    cleaned = name.strip()
    return cleaned[0].upper() if cleaned else "S"


def _find_staff_by_email(db: Any, email_lower: str) -> tuple[str, dict[str, Any]] | None:
    for doc in db.collection(STAFF_COLLECTION).stream():
        data = doc.to_dict() or {}
        if str(data.get("email", "")).strip().lower() == email_lower:
            return doc.id, data
    return None


def ensure_default_staff_user(db: Any, settings: Settings | None = None) -> None:
    """Seed the default demo staff account so staff can log in immediately."""
    cfg = settings or get_settings()
    email_lower = cfg.default_staff_email.strip().lower()
    existing = _find_staff_by_email(db, email_lower)
    if existing is not None:
        doc_id, data = existing
        if not data.get("passwordHash"):
            db.collection(STAFF_COLLECTION).document(doc_id).set(
                {
                    "passwordHash": hash_password(cfg.default_staff_password),
                    "sessionVersion": int(data.get("sessionVersion", 1)),
                    "updatedAt": now_ms(),
                },
                merge=True,
            )
        return

    ts = now_ms()
    db.collection(STAFF_COLLECTION).document(cfg.default_staff_uid).set(
        {
            "uid": cfg.default_staff_uid,
            "name": cfg.default_staff_name,
            "email": email_lower,
            "role": cfg.default_staff_role,
            "phone": "",
            "shift": "Morning",
            "passwordHash": hash_password(cfg.default_staff_password),
            "sessionVersion": 1,
            "createdAt": ts,
            "updatedAt": ts,
        }
    )


def _issue_tokens(
    uid: str,
    name: str,
    email: str,
    role: str,
    session_version: int,
    settings: Settings | None = None,
) -> TokenResponse:
    cfg = settings or get_settings()
    now_sec = int(time.time())
    access_ttl_sec = cfg.jwt_access_token_expire_minutes * 60
    refresh_ttl_sec = cfg.jwt_refresh_token_expire_days * 86400

    access_exp = now_sec + access_ttl_sec
    refresh_exp = now_sec + refresh_ttl_sec

    access_payload = {
        "sub": uid,
        "email": email,
        "name": name,
        "role": role,
        "ver": session_version,
        "type": "access",
        "jti": uuid.uuid4().hex,
        "iat": now_sec,
        "exp": access_exp,
    }
    refresh_payload = {
        "sub": uid,
        "email": email,
        "ver": session_version,
        "type": "refresh",
        "jti": uuid.uuid4().hex,
        "iat": now_sec,
        "exp": refresh_exp,
    }

    access_token = jwt.encode(
        access_payload, cfg.jwt_secret_key, algorithm=cfg.jwt_algorithm
    )
    refresh_token = jwt.encode(
        refresh_payload, cfg.jwt_secret_key, algorithm=cfg.jwt_algorithm
    )

    return TokenResponse(
        accessToken=access_token,
        refreshToken=refresh_token,
        tokenType="Bearer",
        expiresIn=access_ttl_sec,
        expiresAt=access_exp * 1000,
        user=AuthUserResponse(
            uid=uid,
            name=name,
            email=email,
            role=role,
            initial=_initial_for(name),
        ),
    )


def verify_jwt_token(
    db: Any,
    token: str,
    expected_type: str = "access",
    settings: Settings | None = None,
) -> dict[str, Any]:
    cfg = settings or get_settings()
    try:
        payload = jwt.decode(
            token,
            cfg.jwt_secret_key,
            algorithms=[cfg.jwt_algorithm],
        )
    except jwt.ExpiredSignatureError as exc:
        raise HTTPException(
            status_code=status.HTTP_401_UNAUTHORIZED,
            detail="Session expired. Please sign in again.",
        ) from exc
    except jwt.InvalidTokenError as exc:
        raise HTTPException(
            status_code=status.HTTP_401_UNAUTHORIZED,
            detail="Invalid authentication token.",
        ) from exc

    if payload.get("type") != expected_type:
        raise HTTPException(
            status_code=status.HTTP_401_UNAUTHORIZED,
            detail=f"Invalid token type; expected '{expected_type}'.",
        )

    uid = str(payload.get("sub", "")).strip()
    if not uid:
        raise HTTPException(
            status_code=status.HTTP_401_UNAUTHORIZED,
            detail="Token subject missing.",
        )

    # Check sessionVersion so logged-out / revoked tokens are immediately rejected
    snap = db.collection(STAFF_COLLECTION).document(uid).get()
    if snap.exists:
        doc_data = snap.to_dict() or {}
        current_ver = int(doc_data.get("sessionVersion", 1))
        token_ver = int(payload.get("ver", 0))
        if token_ver < current_ver:
            raise HTTPException(
                status_code=status.HTTP_401_UNAUTHORIZED,
                detail="Session has been logged out. Please sign in again.",
            )
        payload["name"] = str(doc_data.get("name") or payload.get("name", "Staff Member"))
        payload["email"] = str(doc_data.get("email") or payload.get("email", ""))
        payload["role"] = str(doc_data.get("role") or payload.get("role", "Café Staff"))

    return payload


def register_staff(db: Any, payload: RegisterRequest) -> TokenResponse:
    ensure_default_staff_user(db)
    email_lower = _normalize_email(payload.email)
    if _find_staff_by_email(db, email_lower) is not None:
        raise HTTPException(
            status_code=status.HTTP_409_CONFLICT,
            detail="An account with this email already exists. Please sign in.",
        )

    uid = f"staff-{uuid.uuid4().hex[:16]}"
    name = payload.name.strip()
    role = payload.role.strip() or "Café Staff"
    ts = now_ms()
    doc_data = {
        "uid": uid,
        "name": name,
        "email": email_lower,
        "role": role,
        "phone": "",
        "shift": "Morning",
        "passwordHash": hash_password(payload.password),
        "sessionVersion": 1,
        "createdAt": ts,
        "updatedAt": ts,
    }
    db.collection(STAFF_COLLECTION).document(uid).set(doc_data)
    return _issue_tokens(uid=uid, name=name, email=email_lower, role=role, session_version=1)


def login_staff(db: Any, payload: LoginRequest) -> TokenResponse:
    ensure_default_staff_user(db)
    email_lower = _normalize_email(payload.email)
    found = _find_staff_by_email(db, email_lower)
    if found is None:
        raise HTTPException(
            status_code=status.HTTP_401_UNAUTHORIZED,
            detail="Invalid email or password.",
        )

    uid, data = found
    stored_hash = str(data.get("passwordHash", ""))
    if not stored_hash or not verify_password(payload.password, stored_hash):
        raise HTTPException(
            status_code=status.HTTP_401_UNAUTHORIZED,
            detail="Invalid email or password.",
        )

    session_ver = int(data.get("sessionVersion", 1))
    name = str(data.get("name", "Staff Member"))
    role = str(data.get("role", "Café Staff"))
    return _issue_tokens(
        uid=uid,
        name=name,
        email=email_lower,
        role=role,
        session_version=session_ver,
    )


def refresh_session(db: Any, payload: RefreshTokenRequest) -> TokenResponse:
    decoded = verify_jwt_token(db, payload.refreshToken, expected_type="refresh")
    uid = str(decoded["sub"])
    snap = db.collection(STAFF_COLLECTION).document(uid).get()
    if not snap.exists:
        raise HTTPException(
            status_code=status.HTTP_401_UNAUTHORIZED,
            detail="Staff account not found.",
        )
    data = snap.to_dict() or {}
    return _issue_tokens(
        uid=uid,
        name=str(data.get("name", "Staff Member")),
        email=str(data.get("email", "")),
        role=str(data.get("role", "Café Staff")),
        session_version=int(data.get("sessionVersion", 1)),
    )


def logout_jwt_session(db: Any, uid: str, authenticated: bool) -> AuthLogoutResponse:
    revoked = False
    snap = db.collection(STAFF_COLLECTION).document(uid).get()
    if snap.exists:
        data = snap.to_dict() or {}
        next_ver = int(data.get("sessionVersion", 1)) + 1
        db.collection(STAFF_COLLECTION).document(uid).set(
            {"sessionVersion": next_ver, "updatedAt": now_ms()},
            merge=True,
        )
        revoked = True

    if authenticated and firebase_manager.is_firebase_active:
        try:
            firebase_manager.revoke_refresh_tokens(uid)
            revoked = True
        except Exception:
            pass

    return AuthLogoutResponse(
        success=True,
        tokensRevoked=revoked,
        message=(
            "Session revoked successfully."
            if revoked
            else "Signed out successfully."
        ),
    )
