"""Firestore service for ManageMenuActivity & AddMenuItemActivity."""

from __future__ import annotations

from typing import Any

from fastapi import HTTPException, status

from app.schemas.menu import (
    MenuItemCreate,
    MenuItemResponse,
    MenuItemUpdate,
    MenuListResponse,
)
from app.services.time_utils import now_ms

COLLECTION = "menu_items"
VALID_CATEGORIES = {"coffee", "tea", "snacks", "meals"}

DEFAULT_MENU_ITEMS = [
    {
        "id": "menu-cappuccino",
        "name": "Cappuccino",
        "description": "Rich espresso topped with steamed milk and creamy foam.",
        "price": 450.0,
        "category": "coffee",
        "imageUrl": "drawable://item_cappuccino",
        "available": True,
    },
    {
        "id": "menu-cold-coffee",
        "name": "Cold Coffee",
        "description": "Chilled blended coffee with ice and silky milk froth.",
        "price": 550.0,
        "category": "coffee",
        "imageUrl": "drawable://item_cold_coffee",
        "available": True,
    },
    {
        "id": "menu-club-sandwich",
        "name": "Club Sandwich",
        "description": "Triple-decker toasted sandwich with grilled chicken and fresh veggies.",
        "price": 650.0,
        "category": "meals",
        "imageUrl": "drawable://item_club_sandwich",
        "available": True,
    },
]


def _normalize_category(category: str) -> str:
    normalized = category.strip().lower()
    if normalized not in VALID_CATEGORIES:
        raise HTTPException(
            status_code=status.HTTP_400_BAD_REQUEST,
            detail=f"Invalid category '{category}'. Allowed: {', '.join(sorted(VALID_CATEGORIES))}.",
        )
    return normalized


def _to_response(doc_id: str, data: dict[str, Any]) -> MenuItemResponse:
    ts = int(data.get("createdAt") or now_ms())
    return MenuItemResponse(
        id=doc_id,
        name=str(data.get("name", "")),
        description=str(data.get("description", "")),
        price=float(data.get("price", 0)),
        category=str(data.get("category", "coffee")).lower(),
        imageUrl=str(data.get("imageUrl", "")),
        available=bool(data.get("available", True)),
        createdAt=ts,
        updatedAt=int(data.get("updatedAt") or ts),
    )


def ensure_default_menu(db: Any) -> list[MenuItemResponse]:
    """Seed starter menu items matching the Android UI if collection is empty."""
    existing = list(db.collection(COLLECTION).stream())
    if existing:
        return [_to_response(doc.id, doc.to_dict() or {}) for doc in existing]

    ts = now_ms()
    created: list[MenuItemResponse] = []
    for idx, item in enumerate(DEFAULT_MENU_ITEMS):
        doc_id = item["id"]
        payload = {
            "name": item["name"],
            "description": item["description"],
            "price": item["price"],
            "category": item["category"],
            "imageUrl": item["imageUrl"],
            "available": item["available"],
            "createdAt": ts + idx,
            "updatedAt": ts + idx,
        }
        db.collection(COLLECTION).document(doc_id).set(payload)
        created.append(_to_response(doc_id, payload))
    return created


def list_menu_items(
    db: Any,
    category: str | None = None,
    search: str | None = None,
    available_only: bool = False,
) -> MenuListResponse:
    items = [
        _to_response(doc.id, doc.to_dict() or {})
        for doc in db.collection(COLLECTION).stream()
    ]
    items.sort(key=lambda item: item.createdAt)

    cat_filter = (category or "").strip().lower()
    query = (search or "").strip().lower()

    filtered: list[MenuItemResponse] = []
    for item in items:
        if available_only and not item.available:
            continue
        if cat_filter and cat_filter != "all" and item.category.lower() != cat_filter:
            continue
        if query:
            haystack = f"{item.name} {item.description} {item.category}".lower()
            if query not in haystack:
                continue
        filtered.append(item)

    return MenuListResponse(items=filtered, total=len(filtered))


def get_menu_item(db: Any, item_id: str) -> MenuItemResponse:
    snap = db.collection(COLLECTION).document(item_id).get()
    if not snap.exists:
        raise HTTPException(
            status_code=status.HTTP_404_NOT_FOUND,
            detail=f"Menu item '{item_id}' not found.",
        )
    return _to_response(snap.id, snap.to_dict() or {})


def create_menu_item(db: Any, payload: MenuItemCreate) -> MenuItemResponse:
    category = _normalize_category(payload.category)
    ts = now_ms()
    doc_data = {
        "name": payload.name.strip(),
        "description": payload.description.strip(),
        "price": round(float(payload.price), 2),
        "category": category,
        "imageUrl": payload.imageUrl.strip(),
        "available": payload.available,
        "createdAt": ts,
        "updatedAt": ts,
    }
    _, doc_ref = db.collection(COLLECTION).add(doc_data)
    return _to_response(doc_ref.id, doc_data)


def update_menu_item(db: Any, item_id: str, payload: MenuItemUpdate) -> MenuItemResponse:
    doc_ref = db.collection(COLLECTION).document(item_id)
    snap = doc_ref.get()
    if not snap.exists:
        raise HTTPException(
            status_code=status.HTTP_404_NOT_FOUND,
            detail=f"Menu item '{item_id}' not found.",
        )

    existing = snap.to_dict() or {}
    updates: dict[str, Any] = {"updatedAt": now_ms()}

    if payload.name is not None:
        updates["name"] = payload.name.strip()
    if payload.description is not None:
        updates["description"] = payload.description.strip()
    if payload.price is not None:
        updates["price"] = round(float(payload.price), 2)
    if payload.category is not None:
        updates["category"] = _normalize_category(payload.category)
    if payload.imageUrl is not None:
        updates["imageUrl"] = payload.imageUrl.strip()
    if payload.available is not None:
        updates["available"] = payload.available

    doc_ref.update(updates)
    existing.update(updates)
    return _to_response(item_id, existing)


def delete_menu_item(db: Any, item_id: str) -> dict[str, Any]:
    doc_ref = db.collection(COLLECTION).document(item_id)
    snap = doc_ref.get()
    if not snap.exists:
        raise HTTPException(
            status_code=status.HTTP_404_NOT_FOUND,
            detail=f"Menu item '{item_id}' not found.",
        )
    doc_ref.delete()
    return {"deleted": True, "id": item_id}
