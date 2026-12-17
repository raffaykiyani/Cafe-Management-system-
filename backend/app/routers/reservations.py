"""Reservations router (ManageReservationsActivity & ManageTablesActivity)."""

from __future__ import annotations

from typing import Any

from fastapi import APIRouter, Depends, Query, status

from app.dependencies import StaffContext, get_current_staff
from app.firebase_client import get_db
from app.schemas.reservation import (
    ReservationCreate,
    ReservationListResponse,
    ReservationResponse,
    ReservationUpdate,
)
from app.services import reservation_service

router = APIRouter(prefix="/reservations", tags=["Reservations"])


@router.get("", response_model=ReservationListResponse)
def list_reservations(
    status_filter: str = Query(default="All", alias="status"),
    table_name: str | None = Query(default=None),
    search: str | None = Query(default=None),
    db: Any = Depends(get_db),
    _: StaffContext = Depends(get_current_staff),
) -> ReservationListResponse:
    return reservation_service.list_reservations(
        db=db,
        status_filter=status_filter,
        table_name=table_name,
        search=search,
    )


@router.post("", response_model=ReservationResponse, status_code=status.HTTP_201_CREATED)
def create_reservation(
    payload: ReservationCreate,
    tz_offset_minutes: int = Query(default=0, ge=-720, le=840),
    db: Any = Depends(get_db),
    _: StaffContext = Depends(get_current_staff),
) -> ReservationResponse:
    return reservation_service.create_reservation(
        db=db, payload=payload, tz_offset_minutes=tz_offset_minutes
    )


@router.put("/{reservation_id}", response_model=ReservationResponse)
def update_reservation(
    reservation_id: str,
    payload: ReservationUpdate,
    db: Any = Depends(get_db),
    _: StaffContext = Depends(get_current_staff),
) -> ReservationResponse:
    return reservation_service.update_reservation(
        db=db, reservation_id=reservation_id, payload=payload
    )


@router.post("/{reservation_id}/cancel", response_model=ReservationResponse)
def cancel_reservation(
    reservation_id: str,
    db: Any = Depends(get_db),
    _: StaffContext = Depends(get_current_staff),
) -> ReservationResponse:
    return reservation_service.cancel_reservation(db=db, reservation_id=reservation_id)
