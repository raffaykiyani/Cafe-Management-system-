"""Firestore service for NewOrderActivity & ManageOrdersActivity."""

from __future__ import annotations

from typing import Any

from fastapi import HTTPException, status

from app.schemas.order import (
    VALID_ORDER_STATUSES,
    VALID_PAYMENT_METHODS,
    InvoiceLineItem,
    OrderBillResponse,
    OrderCreate,
    OrderListResponse,
    OrderPaymentRequest,
    OrderResponse,
    OrderStatistics,
    OrderStatusUpdate,
)
from app.services.time_utils import is_same_local_day, now_ms

COLLECTION = "orders"
MENU_COLLECTION = "menu_items"
COUNTERS_COLLECTION = "counters"


def _to_response(doc_id: str, data: dict[str, Any]) -> OrderResponse:
    raw_items = data.get("items") or {}
    items = {str(k): int(v) for k, v in raw_items.items()}
    raw_prices = data.get("itemPrices") or {}
    item_prices = {str(k): float(v) for k, v in raw_prices.items()}

    return OrderResponse(
        id=doc_id,
        orderNumber=int(data.get("orderNumber", 1001)),
        tableName=str(data.get("tableName", "")),
        items=items,
        itemPrices=item_prices,
        total=round(float(data.get("total", 0)), 2),
        status=str(data.get("status", "Pending")),
        createdAt=int(data.get("createdAt", 0)),
        paymentStatus=str(data.get("paymentStatus", "Unpaid")),
        paymentMethod=str(data.get("paymentMethod", "")),
        paidAt=int(data.get("paidAt", 0)),
        notes=str(data.get("notes", "")),
        staffUid=str(data.get("staffUid", "")),
    )


def _next_order_number(db: Any) -> int:
    counter_ref = db.collection(COUNTERS_COLLECTION).document("orders")
    snap = counter_ref.get()
    if snap.exists:
        current = int((snap.to_dict() or {}).get("lastNumber", 1000))
        nxt = current + 1
        counter_ref.set({"lastNumber": nxt})
        return nxt

    # Derive from existing orders if counter doc doesn't exist yet
    max_num = 1000
    for doc in db.collection(COLLECTION).stream():
        num = int((doc.to_dict() or {}).get("orderNumber", 1000))
        if num > max_num:
            max_num = num
    nxt = max_num + 1
    counter_ref.set({"lastNumber": nxt})
    return nxt


def _lookup_menu_prices(db: Any) -> dict[str, float]:
    prices: dict[str, float] = {}
    for doc in db.collection(MENU_COLLECTION).stream():
        data = doc.to_dict() or {}
        name = str(data.get("name", "")).strip()
        if name:
            prices[name.lower()] = float(data.get("price", 0))
    return prices


def create_order(db: Any, payload: OrderCreate, staff_uid: str = "") -> OrderResponse:
    table_name = payload.tableName.strip()
    if not table_name or table_name.lower() == "select a table":
        raise HTTPException(
            status_code=status.HTTP_400_BAD_REQUEST,
            detail="Please select a valid table.",
        )

    cleaned_items: dict[str, int] = {}
    for item_name, qty in payload.items.items():
        if qty <= 0:
            raise HTTPException(
                status_code=status.HTTP_400_BAD_REQUEST,
                detail=f"Quantity for '{item_name}' must be greater than zero.",
            )
        cleaned_items[item_name.strip()] = int(qty)

    if not cleaned_items:
        raise HTTPException(
            status_code=status.HTTP_400_BAD_REQUEST,
            detail="Order must contain at least one item.",
        )

    # Snapshot item prices: use provided prices first, fall back to menu catalog
    menu_prices = _lookup_menu_prices(db)
    resolved_prices: dict[str, float] = {}
    computed_total = 0.0
    for item_name, qty in cleaned_items.items():
        if item_name in payload.itemPrices:
            unit_price = float(payload.itemPrices[item_name])
        elif item_name.lower() in menu_prices:
            unit_price = menu_prices[item_name.lower()]
        else:
            unit_price = 0.0
        resolved_prices[item_name] = round(unit_price, 2)
        computed_total += unit_price * qty

    total = round(
        float(payload.total)
        if (payload.total is not None and payload.total > 0 and computed_total == 0)
        else (computed_total if computed_total > 0 else float(payload.total or 0)),
        2,
    )

    order_number = _next_order_number(db)
    ts = now_ms()
    doc_data = {
        "orderNumber": order_number,
        "tableName": table_name,
        "items": cleaned_items,
        "itemPrices": resolved_prices,
        "total": total,
        "status": "Pending",
        "createdAt": ts,
        "paymentStatus": "Unpaid",
        "paymentMethod": "",
        "paidAt": 0,
        "notes": (payload.notes or "").strip(),
        "staffUid": staff_uid,
    }

    _, doc_ref = db.collection(COLLECTION).add(doc_data)
    return _to_response(doc_ref.id, doc_data)


def list_all_orders_raw(db: Any) -> list[OrderResponse]:
    orders = [
        _to_response(doc.id, doc.to_dict() or {})
        for doc in db.collection(COLLECTION).stream()
    ]
    orders.sort(key=lambda o: (o.createdAt, o.orderNumber), reverse=True)
    return orders


def list_orders(
    db: Any,
    status_filter: str = "All",
    scope: str = "today",
    search: str | None = None,
    include_cancelled: bool = False,
    tz_offset_minutes: int = 0,
) -> OrderListResponse:
    all_orders = list_all_orders_raw(db)
    show_all = scope.strip().lower() == "all"

    # Compute statistics across the selected scope (matching ManageOrdersActivity.updateStatistics)
    total = pending = preparing = ready = completed = paid_count = unpaid_count = 0
    revenue = 0.0
    scoped_orders: list[OrderResponse] = []

    for order in all_orders:
        is_cancelled = order.status.lower() == "cancelled"
        if is_cancelled and not include_cancelled:
            continue
        if not show_all and not is_same_local_day(order.createdAt, tz_offset_minutes):
            continue

        scoped_orders.append(order)
        if is_cancelled:
            continue

        total += 1
        st = order.status.lower()
        if st == "pending":
            pending += 1
        elif st == "preparing":
            preparing += 1
        elif st == "ready":
            ready += 1
        elif st == "completed":
            completed += 1

        if order.paymentStatus == "Paid":
            if show_all or is_same_local_day(order.paidAt, tz_offset_minutes):
                revenue += order.total
                paid_count += 1
        else:
            unpaid_count += 1

    # Apply status filter & text search for returned list
    norm_status = (status_filter or "All").strip()
    query = (search or "").strip().lower()

    visible_orders: list[OrderResponse] = []
    for order in scoped_orders:
        if norm_status.lower() != "all" and order.status.lower() != norm_status.lower():
            continue
        if query:
            items_summary = ", ".join(f"{k} x{v}" for k, v in order.items.items())
            searchable = (
                f"order #{order.orderNumber} {order.tableName} "
                f"{order.status} {order.paymentStatus} {items_summary}"
            ).lower()
            if query not in searchable:
                continue
        visible_orders.append(order)

    stats = OrderStatistics(
        total=total,
        pending=pending,
        preparing=preparing,
        ready=ready,
        completed=completed,
        revenue=round(revenue, 2),
        paidCount=paid_count,
        unpaidCount=unpaid_count,
    )
    return OrderListResponse(orders=visible_orders, statistics=stats)


def get_order(db: Any, order_id: str) -> OrderResponse:
    snap = db.collection(COLLECTION).document(order_id).get()
    if not snap.exists:
        raise HTTPException(
            status_code=status.HTTP_404_NOT_FOUND,
            detail=f"Order '{order_id}' not found.",
        )
    return _to_response(snap.id, snap.to_dict() or {})


def update_order_status(
    db: Any, order_id: str, payload: OrderStatusUpdate
) -> OrderResponse:
    if payload.status not in VALID_ORDER_STATUSES:
        raise HTTPException(
            status_code=status.HTTP_400_BAD_REQUEST,
            detail=f"Invalid order status '{payload.status}'.",
        )
    doc_ref = db.collection(COLLECTION).document(order_id)
    snap = doc_ref.get()
    if not snap.exists:
        raise HTTPException(
            status_code=status.HTTP_404_NOT_FOUND,
            detail=f"Order '{order_id}' not found.",
        )
    existing = snap.to_dict() or {}
    doc_ref.update({"status": payload.status})
    existing["status"] = payload.status
    return _to_response(order_id, existing)


def record_payment(
    db: Any, order_id: str, payload: OrderPaymentRequest
) -> OrderResponse:
    if payload.paymentMethod not in VALID_PAYMENT_METHODS:
        raise HTTPException(
            status_code=status.HTTP_400_BAD_REQUEST,
            detail=f"Invalid payment method '{payload.paymentMethod}'.",
        )

    doc_ref = db.collection(COLLECTION).document(order_id)
    snap = doc_ref.get()
    if not snap.exists:
        raise HTTPException(
            status_code=status.HTTP_404_NOT_FOUND,
            detail=f"Order '{order_id}' not found.",
        )

    existing = snap.to_dict() or {}
    if existing.get("status") == "Cancelled":
        raise HTTPException(
            status_code=status.HTTP_400_BAD_REQUEST,
            detail="Cancelled orders cannot be paid.",
        )
    if existing.get("paymentStatus") == "Paid":
        raise HTTPException(
            status_code=status.HTTP_409_CONFLICT,
            detail="Payment has already been recorded for this order.",
        )

    paid_at = now_ms()
    updates = {
        "paymentStatus": "Paid",
        "paymentMethod": payload.paymentMethod,
        "paidAt": paid_at,
    }
    doc_ref.update(updates)
    existing.update(updates)
    return _to_response(order_id, existing)


def generate_bill(db: Any, order_id: str) -> OrderBillResponse:
    order = get_order(db, order_id)
    line_items: list[InvoiceLineItem] = []
    for item_name, qty in order.items.items():
        unit_price = float(order.itemPrices.get(item_name, 0))
        line_items.append(
            InvoiceLineItem(
                itemName=item_name,
                quantity=qty,
                unitPrice=round(unit_price, 2),
                amount=round(unit_price * qty, 2),
            )
        )

    return OrderBillResponse(
        orderId=order.id,
        orderNumber=order.orderNumber,
        tableName=order.tableName,
        createdAt=order.createdAt,
        status=order.status,
        paymentStatus=order.paymentStatus,
        paymentMethod=order.paymentMethod,
        paidAt=order.paidAt,
        lineItems=line_items,
        total=order.total,
    )
