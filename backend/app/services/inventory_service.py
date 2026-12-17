"""Firestore service for ManageInventoryActivity & AddInventoryItemActivity."""

from __future__ import annotations

from typing import Any

from fastapi import HTTPException, status

from app.schemas.inventory import (
    InventoryItemCreate,
    InventoryItemResponse,
    InventoryItemUpdate,
    InventoryListResponse,
    InventorySummary,
    StockStatus,
)
from app.services.time_utils import now_ms

COLLECTION = "inventory_items"
VALID_UNITS = {"kg", "grams", "litres", "ml", "pieces", "bottles", "packs"}


def _compute_stock_status(quantity: float, minimum_stock: float) -> StockStatus:
    if minimum_stock > 0 and quantity <= minimum_stock * 0.5:
        return "CRITICAL"
    if quantity <= minimum_stock:
        return "LOW STOCK"
    return "IN STOCK"


def _normalize_unit(unit: str) -> str:
    cleaned = unit.strip().lower()
    if cleaned not in VALID_UNITS:
        raise HTTPException(
            status_code=status.HTTP_400_BAD_REQUEST,
            detail=f"Invalid unit '{unit}'. Allowed: {', '.join(sorted(VALID_UNITS))}.",
        )
    return cleaned


def _to_response(doc_id: str, data: dict[str, Any]) -> InventoryItemResponse:
    qty = float(data.get("quantity", 0))
    price = float(data.get("price", 0))
    min_stock = float(data.get("minimumStock", 0))
    ts = int(data.get("createdAt") or now_ms())
    return InventoryItemResponse(
        id=doc_id,
        name=str(data.get("name", "")),
        description=str(data.get("description", "")),
        quantity=qty,
        unit=str(data.get("unit", "pieces")),
        price=price,
        minimumStock=min_stock,
        imageUrl=str(data.get("imageUrl", "")),
        stockValue=round(qty * price, 2),
        stockStatus=_compute_stock_status(qty, min_stock),
        createdAt=ts,
        updatedAt=int(data.get("updatedAt") or ts),
    )


def _build_summary(items: list[InventoryItemResponse]) -> InventorySummary:
    low_count = sum(1 for item in items if item.quantity <= item.minimumStock)
    critical_count = sum(1 for item in items if item.stockStatus == "CRITICAL")
    total_value = round(sum(item.quantity * item.price for item in items), 2)
    return InventorySummary(
        totalItems=len(items),
        lowStockCount=low_count,
        criticalStockCount=critical_count,
        totalInventoryValue=total_value,
    )


def list_inventory_items(
    db: Any,
    search: str | None = None,
    low_stock_only: bool = False,
) -> InventoryListResponse:
    all_items = [
        _to_response(doc.id, doc.to_dict() or {})
        for doc in db.collection(COLLECTION).stream()
    ]
    all_items.sort(key=lambda item: item.createdAt)
    summary = _build_summary(all_items)

    query = (search or "").strip().lower()
    filtered: list[InventoryItemResponse] = []
    for item in all_items:
        if low_stock_only and item.quantity > item.minimumStock:
            continue
        if query and query not in item.name.lower() and query not in item.description.lower():
            continue
        filtered.append(item)

    return InventoryListResponse(items=filtered, summary=summary)


def get_inventory_summary(db: Any) -> InventorySummary:
    all_items = [
        _to_response(doc.id, doc.to_dict() or {})
        for doc in db.collection(COLLECTION).stream()
    ]
    return _build_summary(all_items)


def create_inventory_item(db: Any, payload: InventoryItemCreate) -> InventoryItemResponse:
    unit = _normalize_unit(payload.unit)
    ts = now_ms()
    doc_data = {
        "name": payload.name.strip(),
        "description": payload.description.strip(),
        "quantity": float(payload.quantity),
        "unit": unit,
        "price": round(float(payload.price), 2),
        "minimumStock": float(payload.minimumStock),
        "imageUrl": payload.imageUrl.strip(),
        "createdAt": ts,
        "updatedAt": ts,
    }
    _, doc_ref = db.collection(COLLECTION).add(doc_data)
    return _to_response(doc_ref.id, doc_data)


def update_inventory_item(
    db: Any, item_id: str, payload: InventoryItemUpdate
) -> InventoryItemResponse:
    doc_ref = db.collection(COLLECTION).document(item_id)
    snap = doc_ref.get()
    if not snap.exists:
        raise HTTPException(
            status_code=status.HTTP_404_NOT_FOUND,
            detail=f"Inventory item '{item_id}' not found.",
        )

    existing = snap.to_dict() or {}
    updates: dict[str, Any] = {"updatedAt": now_ms()}

    if payload.name is not None:
        updates["name"] = payload.name.strip()
    if payload.description is not None:
        updates["description"] = payload.description.strip()
    if payload.quantity is not None:
        updates["quantity"] = float(payload.quantity)
    if payload.unit is not None:
        updates["unit"] = _normalize_unit(payload.unit)
    if payload.price is not None:
        updates["price"] = round(float(payload.price), 2)
    if payload.minimumStock is not None:
        updates["minimumStock"] = float(payload.minimumStock)
    if payload.imageUrl is not None:
        updates["imageUrl"] = payload.imageUrl.strip()

    doc_ref.update(updates)
    existing.update(updates)
    return _to_response(item_id, existing)


def delete_inventory_item(db: Any, item_id: str) -> dict[str, Any]:
    doc_ref = db.collection(COLLECTION).document(item_id)
    snap = doc_ref.get()
    if not snap.exists:
        raise HTTPException(
            status_code=status.HTTP_404_NOT_FOUND,
            detail=f"Inventory item '{item_id}' not found.",
        )
    doc_ref.delete()
    return {"deleted": True, "id": item_id}
