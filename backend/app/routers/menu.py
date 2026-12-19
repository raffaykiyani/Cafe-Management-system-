"""Menu router (ManageMenuActivity & AddMenuItemActivity)."""

from __future__ import annotations

from typing import Any

from fastapi import APIRouter, Depends, Query, status

from app.dependencies import StaffContext, get_current_staff, require_administrator
from app.firebase_client import get_db
from app.schemas.menu import (
    MenuItemCreate,
    MenuItemResponse,
    MenuItemUpdate,
    MenuListResponse,
)
from app.services import menu_service

router = APIRouter(prefix="/menu", tags=["Menu"])


@router.get("", response_model=MenuListResponse)
def list_menu(
    category: str | None = Query(default=None),
    search: str | None = Query(default=None),
    available_only: bool = Query(default=False),
    db: Any = Depends(get_db),
    _: StaffContext = Depends(get_current_staff),
) -> MenuListResponse:
    return menu_service.list_menu_items(
        db=db, category=category, search=search, available_only=available_only
    )


@router.post("/initialize", response_model=MenuListResponse)
def initialize_default_menu(
    db: Any = Depends(get_db),
    _: StaffContext = Depends(get_current_staff),
) -> MenuListResponse:
    items = menu_service.ensure_default_menu(db)
    return MenuListResponse(items=items, total=len(items))


@router.get("/{item_id}", response_model=MenuItemResponse)
def get_menu_item(
    item_id: str,
    db: Any = Depends(get_db),
    _: StaffContext = Depends(get_current_staff),
) -> MenuItemResponse:
    return menu_service.get_menu_item(db=db, item_id=item_id)


@router.post("", response_model=MenuItemResponse, status_code=status.HTTP_201_CREATED)
def create_menu_item(
    payload: MenuItemCreate,
    db: Any = Depends(get_db),
    _: StaffContext = Depends(require_administrator),
) -> MenuItemResponse:
    return menu_service.create_menu_item(db=db, payload=payload)


@router.put("/{item_id}", response_model=MenuItemResponse)
def update_menu_item(
    item_id: str,
    payload: MenuItemUpdate,
    db: Any = Depends(get_db),
    _: StaffContext = Depends(require_administrator),
) -> MenuItemResponse:
    return menu_service.update_menu_item(db=db, item_id=item_id, payload=payload)


@router.delete("/{item_id}")
def delete_menu_item(
    item_id: str,
    db: Any = Depends(get_db),
    _: StaffContext = Depends(require_administrator),
) -> dict[str, Any]:
    return menu_service.delete_menu_item(db=db, item_id=item_id)
