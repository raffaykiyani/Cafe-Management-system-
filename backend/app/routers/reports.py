"""Reports & AI analytics router (StaffReportsActivity)."""

from __future__ import annotations

from typing import Any

from fastapi import APIRouter, Depends, Query

from app.dependencies import StaffContext, get_current_staff
from app.firebase_client import get_db
from app.schemas.report import (
    AIReportRequest,
    AIReportResponse,
    ReportPeriod,
    StaffReportResponse,
)
from app.services import report_service

router = APIRouter(prefix="/reports", tags=["Reports & AI Insights"])


@router.get("", response_model=StaffReportResponse)
def get_staff_report(
    period: ReportPeriod = Query(default="today"),
    tz_offset_minutes: int = Query(default=0, ge=-720, le=840),
    db: Any = Depends(get_db),
    _: StaffContext = Depends(get_current_staff),
) -> StaffReportResponse:
    return report_service.build_staff_report(
        db=db, period=period, tz_offset_minutes=tz_offset_minutes
    )


@router.post("/ai-summary", response_model=AIReportResponse)
def generate_ai_summary(
    payload: AIReportRequest,
    db: Any = Depends(get_db),
    _: StaffContext = Depends(get_current_staff),
) -> AIReportResponse:
    return report_service.generate_ai_report_summary(
        db=db,
        period=payload.period,
        tz_offset_minutes=payload.tzOffsetMinutes,
    )
