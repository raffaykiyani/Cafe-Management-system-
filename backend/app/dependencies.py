"""FastAPI authentication and shared dependencies (JWT + Firebase ID token)."""

from __future__ import annotations

from dataclasses import dataclass
from typing import Any

from fastapi import Depends, Header, HTTPException, status

from app.config import Settings, get_settings
from app.firebase_client import firebase_manager, get_db
from app.services import auth_service


@dataclass
class StaffContext:
    uid: str
    email: str
    name: str
    role: str
    authenticated: bool
    auth_scheme: str = "dev"


def get_current_staff(
    authorization: str | None = Header(default=None),
    x_staff_uid: str | None = Header(default=None),
    db: Any = Depends(get_db),
    settings: Settings = Depends(get_settings),
) -> StaffContext:
    """Verify Bearer JWT (preferred) or Firebase Auth ID token if provided.

    When ``REQUIRE_AUTH=true``, a valid Bearer token is mandatory.
    When ``REQUIRE_AUTH=false``, an unauthenticated request falls back to the
    configured default staff profile, while ANY supplied Bearer token is
    strictly validated so invalid/expired/revoked sessions return 401.
    """
    if authorization and authorization.lower().startswith("bearer "):
        token = authorization.split(" ", 1)[1].strip()
        if not token:
            raise HTTPException(
                status_code=status.HTTP_401_UNAUTHORIZED,
                detail="Empty Bearer token.",
            )

        # 1. Try backend HS256 JWT first
        try:
            decoded_jwt = auth_service.verify_jwt_token(
                db=db, token=token, expected_type="access", settings=settings
            )
            return StaffContext(
                uid=str(decoded_jwt["sub"]),
                email=str(decoded_jwt.get("email", settings.default_staff_email)),
                name=str(decoded_jwt.get("name", settings.default_staff_name)),
                role=str(decoded_jwt.get("role", settings.default_staff_role)),
                authenticated=True,
                auth_scheme="jwt",
            )
        except HTTPException as jwt_exc:
            # 2. If Firebase Admin is active, fall back to Firebase ID token verification
            if firebase_manager.is_firebase_active:
                try:
                    decoded = firebase_manager.verify_id_token(token)
                    return StaffContext(
                        uid=decoded.get("uid") or decoded.get("user_id", ""),
                        email=decoded.get("email", settings.default_staff_email),
                        name=decoded.get("name") or settings.default_staff_name,
                        role=decoded.get("role") or settings.default_staff_role,
                        authenticated=True,
                        auth_scheme="firebase",
                    )
                except Exception:
                    raise jwt_exc
            raise jwt_exc

    if settings.require_auth:
        raise HTTPException(
            status_code=status.HTTP_401_UNAUTHORIZED,
            detail="Authorization Bearer token is required.",
        )

    uid = (x_staff_uid or settings.default_staff_uid).strip() or settings.default_staff_uid
    return StaffContext(
        uid=uid,
        email=settings.default_staff_email,
        name=settings.default_staff_name,
        role=settings.default_staff_role,
        authenticated=False,
        auth_scheme="dev",
    )


def require_authenticated_staff(
    staff: StaffContext = Depends(get_current_staff),
) -> StaffContext:
    """Strict dependency requiring a verified JWT or Firebase Bearer token."""
    if not staff.authenticated:
        raise HTTPException(
            status_code=status.HTTP_401_UNAUTHORIZED,
            detail="Authentication required. Please sign in.",
        )
    return staff


def require_administrator(
    staff: StaffContext = Depends(require_authenticated_staff),
) -> StaffContext:
    """Strict dependency requiring an authenticated Administrator role."""
    if staff.role.strip().lower() != "administrator":
        raise HTTPException(
            status_code=status.HTTP_403_FORBIDDEN,
            detail="Administrator privileges required.",
        )
    return staff
