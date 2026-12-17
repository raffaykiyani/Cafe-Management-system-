"""Staff Dashboard router (MainActivity)."""

from __future__ import annotations

from typing import Any

from fastapi import APIRouter, Depends, Query

from app.dependencies import StaffContext, get_current_staff
from app.firebase_client import get_db
from app.schemas.dashboard import DashboardResponse
from app.services import dashboard_service

router = APIRouter(prefix="/dashboard", tags=["Staff Dashboard"])


@router.get("", response_model=DashboardResponse)
def get_dashboard(
    tz_offset_minutes: int = Query(default=0, ge=-720, le=840),
    recent_limit: int = Query(default=5, ge=1, le=50),
    db: Any = Depends(get_db),
    _: StaffContext = Depends(get_current_staff),
) -> DashboardResponse:
    """Return today's overview metrics, table occupancy, low-stock count, and recent orders."""
    return dashboard_service.get_staff_dashboard(
        db=db,
        tz_offset_minutes=tz_offset_minutes,
        recent_limit=recent_limit,
    )
