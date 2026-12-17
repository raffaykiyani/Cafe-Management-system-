"""Reports and AI analytics schemas for StaffReportsActivity."""

from __future__ import annotations

from typing import Literal

from pydantic import BaseModel, Field

ReportPeriod = Literal["today", "yesterday", "last_7_days"]


class ChartSeries(BaseModel):
    labels: list[str]
    values: list[float]


class BestSellingItem(BaseModel):
    name: str
    quantity: int
    revenue: float


class ReportSummaryCards(BaseModel):
    totalOrders: int
    completedOrders: int
    pendingOrders: int
    preparingOrders: int
    readyOrders: int
    totalRevenue: float
    paidOrders: int
    unpaidOrders: int


class StaffReportResponse(BaseModel):
    period: ReportPeriod
    periodLabel: str
    summary: ReportSummaryCards
    dailySalesChart: ChartSeries
    orderActivityChart: ChartSeries
    bestSellingItems: list[BestSellingItem]
    orderStatusChart: ChartSeries


class AIReportRequest(BaseModel):
    period: ReportPeriod = "today"
    tzOffsetMinutes: int = Field(default=0, ge=-720, le=840)


class AIReportResponse(BaseModel):
    period: ReportPeriod
    summary: str
    highlights: list[str]
    recommendations: list[str]
    provider: str
    generatedAt: int
