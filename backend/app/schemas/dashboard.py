"""Staff Dashboard (MainActivity) schemas."""

from __future__ import annotations

from pydantic import BaseModel

from app.schemas.order import OrderResponse


class DashboardResponse(BaseModel):
    todayOrders: int
    pendingOrders: int
    preparingOrders: int
    readyOrders: int
    completedOrders: int
    todayRevenue: float
    occupiedTables: int
    totalTables: int
    availableTables: int
    reservedTables: int
    lowStockCount: int
    criticalStockCount: int
    activeReservations: int
    recentOrders: list[OrderResponse]
