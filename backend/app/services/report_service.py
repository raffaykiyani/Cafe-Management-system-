"""Analytics & AI insights service for StaffReportsActivity."""

from __future__ import annotations

import json
import logging
from datetime import datetime, timedelta
from typing import Any

import httpx

from app.config import get_settings
from app.schemas.report import (
    AIReportResponse,
    BestSellingItem,
    ChartSeries,
    ReportPeriod,
    ReportSummaryCards,
    StaffReportResponse,
)
from app.services import inventory_service, order_service, table_service
from app.services.time_utils import (
    end_of_day_ms,
    now_ms,
    start_of_day_ms,
    tz_from_offset,
)

logger = logging.getLogger(__name__)


def _period_bounds(
    period: ReportPeriod, tz_offset_minutes: int
) -> tuple[int, int, str, bool, datetime]:
    tz = tz_from_offset(tz_offset_minutes)
    local_now = datetime.now(tz)

    if period == "yesterday":
        start_ms = start_of_day_ms(tz_offset_minutes, days_ago=1)
        end_ms = end_of_day_ms(tz_offset_minutes, days_ago=1)
        start_dt = (local_now - timedelta(days=1)).replace(
            hour=0, minute=0, second=0, microsecond=0
        )
        return start_ms, end_ms, "Yesterday's Report", False, start_dt

    if period == "last_7_days":
        start_ms = start_of_day_ms(tz_offset_minutes, days_ago=6)
        end_ms = end_of_day_ms(tz_offset_minutes, days_ago=0)
        start_dt = (local_now - timedelta(days=6)).replace(
            hour=0, minute=0, second=0, microsecond=0
        )
        return start_ms, end_ms, "Last 7 Days", True, start_dt

    start_ms = start_of_day_ms(tz_offset_minutes, days_ago=0)
    end_ms = end_of_day_ms(tz_offset_minutes, days_ago=0)
    start_dt = local_now.replace(hour=0, minute=0, second=0, microsecond=0)
    return start_ms, end_ms, "Today's Report", False, start_dt


def build_staff_report(
    db: Any,
    period: ReportPeriod = "today",
    tz_offset_minutes: int = 0,
) -> StaffReportResponse:
    tz = tz_from_offset(tz_offset_minutes)
    start_ms, end_ms, period_label, seven_day, start_dt = _period_bounds(
        period, tz_offset_minutes
    )
    all_orders = order_service.list_all_orders_raw(db)

    # Buckets matching StaffReportsActivity (7 weekday buckets or 8 x 3-hour buckets)
    if seven_day:
        labels = [(start_dt + timedelta(days=i)).strftime("%a") for i in range(7)]
        sales_values = [0.0] * 7
        activity_values = [0.0] * 7
    else:
        labels = [f"{i * 3:02d}:00" for i in range(8)]
        sales_values = [0.0] * 8
        activity_values = [0.0] * 8

    total_orders = completed = pending = preparing = ready = 0
    paid_orders = unpaid_orders = 0
    total_revenue = 0.0
    item_quantities: dict[str, int] = {}
    item_revenues: dict[str, float] = {}

    for order in all_orders:
        if order.status.lower() == "cancelled":
            continue

        # Order creation-time metrics
        if start_ms <= order.createdAt <= end_ms:
            total_orders += 1
            st = order.status.lower()
            if st == "completed":
                completed += 1
            elif st == "pending":
                pending += 1
            elif st == "preparing":
                preparing += 1
            elif st == "ready":
                ready += 1

            if order.paymentStatus == "Paid":
                paid_orders += 1
            else:
                unpaid_orders += 1

            created_dt = datetime.fromtimestamp(order.createdAt / 1000.0, tz=tz)
            if seven_day:
                bucket = (created_dt.date() - start_dt.date()).days
            else:
                bucket = created_dt.hour // 3
            if 0 <= bucket < len(activity_values):
                activity_values[bucket] += 1.0

            for item_name, qty in order.items.items():
                if not item_name or qty <= 0:
                    continue
                unit_price = float(order.itemPrices.get(item_name, 0))
                item_quantities[item_name] = item_quantities.get(item_name, 0) + qty
                item_revenues[item_name] = (
                    item_revenues.get(item_name, 0.0) + unit_price * qty
                )

        # Paid-time revenue metrics (matches StaffReportsActivity.updateDailySalesChart)
        if order.paymentStatus == "Paid" and start_ms <= order.paidAt <= end_ms:
            total_revenue += order.total
            paid_dt = datetime.fromtimestamp(order.paidAt / 1000.0, tz=tz)
            if seven_day:
                bucket = (paid_dt.date() - start_dt.date()).days
            else:
                bucket = paid_dt.hour // 3
            if 0 <= bucket < len(sales_values):
                sales_values[bucket] = round(sales_values[bucket] + order.total, 2)

    sorted_items = sorted(
        item_quantities.items(), key=lambda pair: pair[1], reverse=True
    )[:5]
    best_selling = [
        BestSellingItem(
            name=name,
            quantity=qty,
            revenue=round(item_revenues.get(name, 0.0), 2),
        )
        for name, qty in sorted_items
    ]

    status_chart = ChartSeries(
        labels=["Pending", "Preparing", "Ready", "Completed"],
        values=[float(pending), float(preparing), float(ready), float(completed)],
    )

    summary = ReportSummaryCards(
        totalOrders=total_orders,
        completedOrders=completed,
        pendingOrders=pending,
        preparingOrders=preparing,
        readyOrders=ready,
        totalRevenue=round(total_revenue, 2),
        paidOrders=paid_orders,
        unpaidOrders=unpaid_orders,
    )

    return StaffReportResponse(
        period=period,
        periodLabel=period_label,
        summary=summary,
        dailySalesChart=ChartSeries(labels=labels, values=sales_values),
        orderActivityChart=ChartSeries(labels=labels, values=activity_values),
        bestSellingItems=best_selling,
        orderStatusChart=status_chart,
    )


def _rule_based_ai_summary(
    report: StaffReportResponse,
    low_stock_count: int,
    critical_stock_count: int,
    occupied_tables: int,
    total_tables: int,
) -> tuple[str, list[str], list[str]]:
    s = report.summary
    highlights: list[str] = []
    recommendations: list[str] = []

    if s.totalOrders == 0:
        summary = (
            f"No active orders were recorded for {report.periodLabel.lower()}. "
            f"Currently {occupied_tables}/{total_tables} tables are occupied and "
            f"{low_stock_count} inventory item(s) need restocking."
        )
        highlights.append("Zero active orders in the selected window.")
        if low_stock_count > 0:
            recommendations.append(
                f"Restock {low_stock_count} low-stock supply item(s) before peak hours."
            )
        else:
            recommendations.append("Inventory levels look healthy and ready for service.")
        return summary, highlights, recommendations

    completion_rate = round((s.completedOrders / s.totalOrders) * 100.0, 1)
    avg_order = round(s.totalRevenue / s.paidOrders, 0) if s.paidOrders > 0 else 0

    # Peak bucket
    peak_idx = max(
        range(len(report.orderActivityChart.values)),
        key=lambda i: report.orderActivityChart.values[i],
    )
    peak_label = report.orderActivityChart.labels[peak_idx]
    peak_count = int(report.orderActivityChart.values[peak_idx])

    top_item = report.bestSellingItems[0] if report.bestSellingItems else None

    highlights.append(
        f"Processed {s.totalOrders} order(s) with Rs. {s.totalRevenue:,.0f} collected revenue "
        f"({completion_rate}% completion rate)."
    )
    if top_item:
        highlights.append(
            f"Top seller: {top_item.name} ({top_item.quantity} sold, Rs. {top_item.revenue:,.0f})."
        )
    if peak_count > 0:
        highlights.append(f"Peak activity window: {peak_label} ({peak_count} order(s)).")

    if s.unpaidOrders > 0:
        recommendations.append(
            f"Follow up on {s.unpaidOrders} unpaid order(s) to close daily cashflow."
        )
    if s.pendingOrders + s.preparingOrders > 3:
        recommendations.append(
            f"Kitchen queue has {s.pendingOrders} pending and {s.preparingOrders} preparing orders — consider extra prep support."
        )
    if critical_stock_count > 0:
        recommendations.append(
            f"Urgent: {critical_stock_count} inventory item(s) are at CRITICAL stock level."
        )
    elif low_stock_count > 0:
        recommendations.append(
            f"Schedule replenishment for {low_stock_count} low-stock item(s)."
        )
    if not recommendations:
        recommendations.append(
            "Operations are running smoothly — keep monitoring best-selling item ingredients."
        )

    top_phrase = (
        f" {top_item.name} led sales with {top_item.quantity} unit(s)."
        if top_item
        else ""
    )
    avg_phrase = f" Average paid ticket: Rs. {avg_order:,.0f}." if avg_order > 0 else ""

    summary = (
        f"{report.periodLabel}: {s.totalOrders} total order(s), "
        f"Rs. {s.totalRevenue:,.0f} paid revenue ({completion_rate}% completed).{avg_phrase}"
        f"{top_phrase} Peak traffic occurred around {peak_label}. "
        f"Tables occupied: {occupied_tables}/{total_tables}; low-stock alerts: {low_stock_count}."
    )
    return summary, highlights, recommendations


def _try_gemini_summary(
    api_key: str,
    report: StaffReportResponse,
    low_stock_count: int,
    occupied_tables: int,
    total_tables: int,
) -> str | None:
    if not api_key:
        return None
    prompt = (
        "You are a concise café operations analyst. Summarize the following café report "
        "in 3-4 clear sentences with actionable advice in PKR (Rs.):\n"
        + json.dumps(
            {
                "period": report.periodLabel,
                "summary": report.summary.model_dump(),
                "bestSellingItems": [b.model_dump() for b in report.bestSellingItems],
                "lowStockItems": low_stock_count,
                "tables": f"{occupied_tables}/{total_tables}",
            }
        )
    )
    url = (
        "https://generativelanguage.googleapis.com/v1beta/models/"
        f"gemini-2.0-flash:generateContent?key={api_key}"
    )
    try:
        resp = httpx.post(
            url,
            json={"contents": [{"parts": [{"text": prompt}]}]},
            timeout=10.0,
        )
        resp.raise_for_status()
        data = resp.json()
        text = (
            data.get("candidates", [{}])[0]
            .get("content", {})
            .get("parts", [{}])[0]
            .get("text", "")
            .strip()
        )
        return text or None
    except Exception as exc:
        logger.warning("Gemini summary fallback triggered: %s", exc)
        return None


def generate_ai_report_summary(
    db: Any,
    period: ReportPeriod = "today",
    tz_offset_minutes: int = 0,
) -> AIReportResponse:
    report = build_staff_report(db, period=period, tz_offset_minutes=tz_offset_minutes)
    inv_summary = inventory_service.get_inventory_summary(db)
    tables_res = table_service.list_tables(db)

    summary, highlights, recommendations = _rule_based_ai_summary(
        report=report,
        low_stock_count=inv_summary.lowStockCount,
        critical_stock_count=inv_summary.criticalStockCount,
        occupied_tables=tables_res.statistics.occupied,
        total_tables=tables_res.statistics.total,
    )

    provider = "cafe-analytics-engine"
    settings = get_settings()
    if settings.gemini_api_key:
        gemini_text = _try_gemini_summary(
            api_key=settings.gemini_api_key,
            report=report,
            low_stock_count=inv_summary.lowStockCount,
            occupied_tables=tables_res.statistics.occupied,
            total_tables=tables_res.statistics.total,
        )
        if gemini_text:
            summary = gemini_text
            provider = "gemini-2.0-flash"

    return AIReportResponse(
        period=period,
        summary=summary,
        highlights=highlights,
        recommendations=recommendations,
        provider=provider,
        generatedAt=now_ms(),
    )
