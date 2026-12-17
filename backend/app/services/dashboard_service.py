"""Aggregation service for Staff Dashboard (MainActivity)."""

from __future__ import annotations

from typing import Any

from app.schemas.dashboard import DashboardResponse
from app.services import (
    inventory_service,
    order_service,
    reservation_service,
    table_service,
)
from app.services.time_utils import start_of_day_ms


def get_staff_dashboard(
    db: Any,
    tz_offset_minutes: int = 0,
    recent_limit: int = 5,
) -> DashboardResponse:
    # Ensure default tables exist on fresh database (matches MainActivity -> TableData.initialize)
    table_service.ensure_default_tables(db)

    tables_result = table_service.list_tables(db)
    inv_summary = inventory_service.get_inventory_summary(db)
    res_result = reservation_service.list_reservations(db)
    all_orders = order_service.list_all_orders_raw(db)

    today_start = start_of_day_ms(tz_offset_minutes, days_ago=0)

    today_orders = 0
    pending_orders = 0
    preparing_orders = 0
    ready_orders = 0
    completed_orders = 0
    today_revenue = 0.0
    recent_orders = []

    for order in all_orders:
        st = order.status.strip().lower()
        if st == "cancelled":
            continue

        if order.paymentStatus == "Paid" and order.paidAt >= today_start:
            today_revenue += order.total

        if order.createdAt < today_start:
            continue

        today_orders += 1
        if st == "pending":
            pending_orders += 1
        elif st == "preparing":
            preparing_orders += 1
        elif st == "ready":
            ready_orders += 1
        elif st == "completed":
            completed_orders += 1

        if len(recent_orders) < recent_limit:
            recent_orders.append(order)

    return DashboardResponse(
        todayOrders=today_orders,
        pendingOrders=pending_orders,
        preparingOrders=preparing_orders,
        readyOrders=ready_orders,
        completedOrders=completed_orders,
        todayRevenue=round(today_revenue, 2),
        occupiedTables=tables_result.statistics.occupied,
        totalTables=tables_result.statistics.total,
        availableTables=tables_result.statistics.available,
        reservedTables=tables_result.statistics.reserved,
        lowStockCount=inv_summary.lowStockCount,
        criticalStockCount=inv_summary.criticalStockCount,
        activeReservations=res_result.statistics.active,
        recentOrders=recent_orders,
    )
