"""Orders, payments, and billing router (NewOrderActivity & ManageOrdersActivity)."""

from __future__ import annotations

from typing import Any

from fastapi import APIRouter, Depends, Query, status

from app.dependencies import StaffContext, get_current_staff
from app.firebase_client import get_db
from app.schemas.order import (
    OrderBillResponse,
    OrderCreate,
    OrderListResponse,
    OrderPaymentRequest,
    OrderResponse,
    OrderStatusUpdate,
)
from app.services import order_service

router = APIRouter(prefix="/orders", tags=["Orders"])


@router.get("", response_model=OrderListResponse)
def list_orders(
    status_filter: str = Query(default="All", alias="status"),
    scope: str = Query(default="today", pattern="^(today|all)$"),
    search: str | None = Query(default=None),
    include_cancelled: bool = Query(default=False),
    tz_offset_minutes: int = Query(default=0, ge=-720, le=840),
    db: Any = Depends(get_db),
    _: StaffContext = Depends(get_current_staff),
) -> OrderListResponse:
    return order_service.list_orders(
        db=db,
        status_filter=status_filter,
        scope=scope,
        search=search,
        include_cancelled=include_cancelled,
        tz_offset_minutes=tz_offset_minutes,
    )


@router.post("", response_model=OrderResponse, status_code=status.HTTP_201_CREATED)
def create_order(
    payload: OrderCreate,
    db: Any = Depends(get_db),
    staff: StaffContext = Depends(get_current_staff),
) -> OrderResponse:
    return order_service.create_order(db=db, payload=payload, staff_uid=staff.uid)


@router.get("/{order_id}", response_model=OrderResponse)
def get_order(
    order_id: str,
    db: Any = Depends(get_db),
    _: StaffContext = Depends(get_current_staff),
) -> OrderResponse:
    return order_service.get_order(db=db, order_id=order_id)


@router.patch("/{order_id}/status", response_model=OrderResponse)
def update_order_status(
    order_id: str,
    payload: OrderStatusUpdate,
    db: Any = Depends(get_db),
    _: StaffContext = Depends(get_current_staff),
) -> OrderResponse:
    return order_service.update_order_status(db=db, order_id=order_id, payload=payload)


@router.post("/{order_id}/payment", response_model=OrderResponse)
def record_order_payment(
    order_id: str,
    payload: OrderPaymentRequest,
    db: Any = Depends(get_db),
    _: StaffContext = Depends(get_current_staff),
) -> OrderResponse:
    return order_service.record_payment(db=db, order_id=order_id, payload=payload)


@router.get("/{order_id}/bill", response_model=OrderBillResponse)
def get_order_bill(
    order_id: str,
    db: Any = Depends(get_db),
    _: StaffContext = Depends(get_current_staff),
) -> OrderBillResponse:
    return order_service.generate_bill(db=db, order_id=order_id)
