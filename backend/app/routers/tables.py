"""Tables router (ManageTablesActivity & AddTableActivity)."""

from __future__ import annotations

from typing import Any

from fastapi import APIRouter, Depends, Query, status

from app.dependencies import StaffContext, get_current_staff, require_administrator
from app.firebase_client import get_db
from app.schemas.table import (
    TableCreate,
    TableListResponse,
    TableResponse,
    TableStatusUpdate,
    TableUpdate,
)
from app.services import table_service

router = APIRouter(prefix="/tables", tags=["Tables"])


@router.get("", response_model=TableListResponse)
def list_tables(
    status_filter: str = Query(default="All", alias="status"),
    search: str | None = Query(default=None),
    auto_initialize: bool = Query(default=True),
    db: Any = Depends(get_db),
    _: StaffContext = Depends(get_current_staff),
) -> TableListResponse:
    if auto_initialize:
        table_service.ensure_default_tables(db)
    return table_service.list_tables(db=db, status_filter=status_filter, search=search)


@router.post("/initialize", response_model=TableListResponse)
def initialize_default_tables(
    db: Any = Depends(get_db),
    _: StaffContext = Depends(get_current_staff),
) -> TableListResponse:
    table_service.ensure_default_tables(db)
    return table_service.list_tables(db=db)


@router.post("", response_model=TableResponse, status_code=status.HTTP_201_CREATED)
def create_table(
    payload: TableCreate,
    tz_offset_minutes: int = Query(default=0, ge=-720, le=840),
    allow_past_reservation: bool = Query(default=False),
    db: Any = Depends(get_db),
    _: StaffContext = Depends(require_administrator),
) -> TableResponse:
    return table_service.create_table(
        db=db,
        payload=payload,
        tz_offset_minutes=tz_offset_minutes,
        allow_past_reservation=allow_past_reservation,
    )


@router.put("/{table_id}", response_model=TableResponse)
def update_table(
    table_id: str,
    payload: TableUpdate,
    db: Any = Depends(get_db),
    _: StaffContext = Depends(require_administrator),
) -> TableResponse:
    return table_service.update_table(db=db, table_id=table_id, payload=payload)


@router.patch("/{table_id}/status", response_model=TableResponse)
def update_table_status(
    table_id: str,
    payload: TableStatusUpdate,
    db: Any = Depends(get_db),
    _: StaffContext = Depends(get_current_staff),
) -> TableResponse:
    return table_service.update_table_status(db=db, table_id=table_id, payload=payload)


@router.delete("/{table_id}")
def delete_table(
    table_id: str,
    db: Any = Depends(get_db),
    _: StaffContext = Depends(require_administrator),
) -> dict[str, Any]:
    return table_service.delete_table(db=db, table_id=table_id)
