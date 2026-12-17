"""Authentication & JWT session router (/api/v1/auth)."""

from __future__ import annotations

from typing import Any

from fastapi import APIRouter, Depends, status

from app.dependencies import (
    StaffContext,
    get_current_staff,
    require_authenticated_staff,
)
from app.firebase_client import get_db
from app.schemas.auth import (
    AuthLogoutResponse,
    AuthUserResponse,
    LoginRequest,
    RefreshTokenRequest,
    RegisterRequest,
    TokenResponse,
)
from app.services import auth_service

router = APIRouter(prefix="/auth", tags=["Authentication & JWT Sessions"])


@router.post(
    "/register", response_model=TokenResponse, status_code=status.HTTP_201_CREATED
)
def register(
    payload: RegisterRequest,
    db: Any = Depends(get_db),
) -> TokenResponse:
    """Create a new staff account in Firestore and issue JWT access + refresh tokens."""
    return auth_service.register_staff(db=db, payload=payload)


@router.post("/login", response_model=TokenResponse)
def login(
    payload: LoginRequest,
    db: Any = Depends(get_db),
) -> TokenResponse:
    """Authenticate a staff member with email + password and issue JWT tokens."""
    return auth_service.login_staff(db=db, payload=payload)


@router.post("/refresh", response_model=TokenResponse)
def refresh_token(
    payload: RefreshTokenRequest,
    db: Any = Depends(get_db),
) -> TokenResponse:
    """Exchange a valid refresh JWT for a fresh access + refresh token pair."""
    return auth_service.refresh_session(db=db, payload=payload)


@router.get("/me", response_model=AuthUserResponse)
def get_me(
    staff: StaffContext = Depends(require_authenticated_staff),
) -> AuthUserResponse:
    """Verify the current Bearer JWT and return the signed-in staff identity."""
    initial = staff.name.strip()[0].upper() if staff.name.strip() else "S"
    return AuthUserResponse(
        uid=staff.uid,
        name=staff.name,
        email=staff.email,
        role=staff.role,
        initial=initial,
    )


@router.post("/logout", response_model=AuthLogoutResponse)
def logout(
    db: Any = Depends(get_db),
    staff: StaffContext = Depends(get_current_staff),
) -> AuthLogoutResponse:
    """Invalidate the current staff member's JWT session and Firebase tokens."""
    return auth_service.logout_jwt_session(
        db=db, uid=staff.uid, authenticated=staff.authenticated
    )
