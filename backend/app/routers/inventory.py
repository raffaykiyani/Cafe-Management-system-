"""Inventory router (ManageInventoryActivity & AddInventoryItemActivity)."""

from __future__ import annotations

from typing import Any

from fastapi import APIRouter, Depends, HTTPException, Query, status

from app.dependencies import StaffContext, get_current_staff, require_administrator
from app.firebase_client import get_db
from app.schemas.inventory import (
    InventoryItemCreate,
    InventoryItemResponse,
    InventoryItemUpdate,
    InventoryListResponse,
    InventorySummary,
)
from app.services import inventory_service

router = APIRouter(prefix="/inventory", tags=["Inventory"])


@router.get("", response_model=InventoryListResponse)
def list_inventory(
    search: str | None = Query(default=None),
    low_stock_only: bool = Query(default=False),
    db: Any = Depends(get_db),
    _: StaffContext = Depends(get_current_staff),
) -> InventoryListResponse:
    return inventory_service.list_inventory_items(
        db=db, search=search, low_stock_only=low_stock_only
    )


@router.get("/summary", response_model=InventorySummary)
def get_inventory_summary(
    db: Any = Depends(get_db),
    _: StaffContext = Depends(get_current_staff),
) -> InventorySummary:
    return inventory_service.get_inventory_summary(db=db)


@router.post("", response_model=InventoryItemResponse, status_code=status.HTTP_201_CREATED)
def create_inventory_item(
    payload: InventoryItemCreate,
    db: Any = Depends(get_db),
    _: StaffContext = Depends(require_administrator),
) -> InventoryItemResponse:
    return inventory_service.create_inventory_item(db=db, payload=payload)


@router.put("/{item_id}", response_model=InventoryItemResponse)
def update_inventory_item(
    item_id: str,
    payload: InventoryItemUpdate,
    db: Any = Depends(get_db),
    staff: StaffContext = Depends(get_current_staff),
) -> InventoryItemResponse:
    if (
        payload.minimumStock is not None
        and staff.role.strip().lower() != "administrator"
    ):
        raise HTTPException(
            status_code=status.HTTP_403_FORBIDDEN,
            detail="Only Administrators can change minimum stock levels.",
        )
    return inventory_service.update_inventory_item(
        db=db, item_id=item_id, payload=payload
    )


@router.delete("/{item_id}")
def delete_inventory_item(
    item_id: str,
    db: Any = Depends(get_db),
    _: StaffContext = Depends(require_administrator),
) -> dict[str, Any]:
    return inventory_service.delete_inventory_item(db=db, item_id=item_id)
