"""Firestore-backed business analytics for the AI Assistant (Asia/Karachi)."""

from __future__ import annotations

from datetime import datetime, timedelta, timezone
from typing import Any

from app.services import inventory_service, menu_service, order_service, reservation_service

PK_TZ = timezone(timedelta(hours=5))


def _day_bounds_ms(days_ago_start: int, days_ago_end: int = 0) -> tuple[int, int]:
    now_pk = datetime.now(PK_TZ)
    start_dt = (now_pk - timedelta(days=days_ago_start)).replace(
        hour=0, minute=0, second=0, microsecond=0
    )
    end_dt = (now_pk - timedelta(days=days_ago_end)).replace(
        hour=23, minute=59, second=59, microsecond=999000
    )
    return int(start_dt.timestamp() * 1000), int(end_dt.timestamp() * 1000)


def gather_snapshot(db: Any) -> dict[str, Any]:
    orders = order_service.list_all_orders_raw(db)
    inv_list = inventory_service.list_inventory_items(db)
    menu_list = menu_service.list_menu_items(db)
    res_list = reservation_service.list_reservations(db)

    today_start, today_end = _day_bounds_ms(0, 0)
    this_wk_start, _ = _day_bounds_ms(6, 0)
    last_wk_start, last_wk_end = _day_bounds_ms(13, 7)
    month_start, _ = _day_bounds_ms(29, 0)
    today_date_str = datetime.now(PK_TZ).strftime("%Y-%m-%d")

    today_orders = pending_orders = completed_orders = paid_orders_count = 0
    today_revenue = this_week_revenue = last_week_revenue = month_revenue = total_paid_revenue = 0.0
    daily_revenue: dict[str, float] = {}
    item_qty: dict[str, int] = {}
    item_rev: dict[str, float] = {}

    for o in orders:
        st = o.status.strip().lower()
        if st == "cancelled":
            continue
        if st == "pending":
            pending_orders += 1
        elif st == "completed":
            completed_orders += 1
        if today_start <= o.createdAt <= today_end:
            today_orders += 1

        for name, qty in o.items.items():
            if qty > 0:
                item_qty[name] = item_qty.get(name, 0) + qty
                unit_price = float(o.itemPrices.get(name, 0))
                item_rev[name] = item_rev.get(name, 0.0) + unit_price * qty

        if o.paymentStatus == "Paid" and o.paidAt > 0:
            paid_orders_count += 1
            total_paid_revenue += o.total
            if today_start <= o.paidAt <= today_end:
                today_revenue += o.total
            if this_wk_start <= o.paidAt <= today_end:
                this_week_revenue += o.total
            if last_wk_start <= o.paidAt <= last_wk_end:
                last_week_revenue += o.total
            if month_start <= o.paidAt <= today_end:
                month_revenue += o.total
            day_key = datetime.fromtimestamp(o.paidAt / 1000.0, tz=PK_TZ).strftime("%Y-%m-%d")
            daily_revenue[day_key] = daily_revenue.get(day_key, 0.0) + o.total

    for m in menu_list.items:
        item_qty.setdefault(m.name, 0)
        item_rev.setdefault(m.name, 0.0)

    low_stock = [i for i in inv_list.items if i.quantity <= i.minimumStock]
    res_today = [r for r in res_list.reservations if r.date == today_date_str and r.status.lower() != "cancelled"]
    res_status_counts: dict[str, int] = {}
    for r in res_list.reservations:
        res_status_counts[r.status] = res_status_counts.get(r.status, 0) + 1

    return {
        "today_date": today_date_str,
        "today_orders": today_orders,
        "today_revenue": round(today_revenue, 2),
        "this_week_revenue": round(this_week_revenue, 2),
        "last_week_revenue": round(last_week_revenue, 2),
        "month_revenue": round(month_revenue, 2),
        "total_paid_revenue": round(total_paid_revenue, 2),
        "paid_orders_count": paid_orders_count,
        "avg_order_value": round(total_paid_revenue / paid_orders_count, 2) if paid_orders_count else 0.0,
        "pending_orders": pending_orders,
        "completed_orders": completed_orders,
        "daily_revenue": daily_revenue,
        "item_qty": item_qty,
        "item_rev": item_rev,
        "low_stock": low_stock,
        "reservations_today": len(res_today),
        "reservations_status": res_status_counts,
    }
