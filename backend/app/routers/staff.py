"""Staff profile & authentication router (StaffProfileActivity)."""

from __future__ import annotations

from typing import Any

from fastapi import APIRouter, Depends

from app.dependencies import StaffContext, get_current_staff
from app.firebase_client import get_db
from app.schemas.staff import LogoutResponse, StaffProfileResponse, StaffProfileUpdate
from app.services import staff_service

router = APIRouter(prefix="/staff", tags=["Staff Profile"])


@router.get("/profile", response_model=StaffProfileResponse)
def get_profile(
    db: Any = Depends(get_db),
    staff: StaffContext = Depends(get_current_staff),
) -> StaffProfileResponse:
    return staff_service.get_or_create_profile(db=db, staff=staff)


@router.put("/profile", response_model=StaffProfileResponse)
def update_profile(
    payload: StaffProfileUpdate,
    db: Any = Depends(get_db),
    staff: StaffContext = Depends(get_current_staff),
) -> StaffProfileResponse:
    return staff_service.update_profile(db=db, staff=staff, payload=payload)


@router.post("/logout", response_model=LogoutResponse)
def logout(
    db: Any = Depends(get_db),
    staff: StaffContext = Depends(get_current_staff),
) -> LogoutResponse:
    from app.services import auth_service

    res = auth_service.logout_jwt_session(
        db=db, uid=staff.uid, authenticated=staff.authenticated
    )
    return LogoutResponse(
        success=res.success,
        tokensRevoked=res.tokensRevoked,
        message=res.message,
    )
