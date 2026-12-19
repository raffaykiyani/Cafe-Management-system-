"""Rule-based response generator from real Firestore analytics."""

from __future__ import annotations

from typing import Any


def generate_response(intent: str, data: dict[str, Any]) -> str:
    if intent == "empty":
        return "Please enter a business question (e.g. 'What are today's sales?')."

    if intent == "today_sales":
        return (
            f"Today's Sales ({data['today_date']}, Asia/Karachi):\n"
            f"• Paid Revenue: Rs. {data['today_revenue']:,.0f} (excluding cancelled & unpaid orders)\n"
            f"• Orders Placed Today: {data['today_orders']}"
        )

    if intent == "month_revenue":
        return (
            f"Last 30 Days Revenue (Asia/Karachi):\n"
            f"• Paid Revenue: Rs. {data['month_revenue']:,.0f}"
        )

    if intent == "compare_weeks":
        this_w = data["this_week_revenue"]
        last_w = data["last_week_revenue"]
        diff = this_w - last_w
        trend = "up" if diff >= 0 else "down"
        return (
            f"Weekly Comparison (Asia/Karachi):\n"
            f"• Last 7 Days: Rs. {this_w:,.0f}\n"
            f"• Previous 7 Days: Rs. {last_w:,.0f}\n"
            f"• Change: {trend} by Rs. {abs(diff):,.0f}"
        )

    if intent == "highest_sales_day":
        daily = data["daily_revenue"]
        if not daily:
            return "No paid sales records are available yet to determine the highest sales day."
        best_day, best_rev = max(daily.items(), key=lambda x: x[1])
        return f"Highest Sales Day: {best_day} with Rs. {best_rev:,.0f} in paid revenue."

    if intent == "pending_orders":
        return f"There are currently {data['pending_orders']} pending order(s)."

    if intent == "completed_orders":
        return f"There are {data['completed_orders']} completed order(s) recorded."

    if intent == "avg_order_value":
        if data["paid_orders_count"] == 0:
            return "No paid orders recorded yet to calculate average order value."
        return (
            f"Average Paid Order Value: Rs. {data['avg_order_value']:,.0f} "
            f"(across {data['paid_orders_count']} paid order(s))."
        )

    if intent == "top_selling_menu":
        items = sorted(data["item_qty"].items(), key=lambda x: x[1], reverse=True)
        if not items or items[0][1] == 0:
            return "No menu item sales have been recorded yet."
        lines = ["Top-Selling Menu Items (by quantity):"]
        for idx, (name, qty) in enumerate(items[:5], 1):
            lines.append(f"{idx}. {name} — {qty} sold (Rs. {data['item_rev'].get(name, 0):,.0f})")
        return "\n".join(lines)

    if intent == "low_selling_menu":
        items = sorted(data["item_qty"].items(), key=lambda x: x[1])
        if not items:
            return "No menu items found."
        lines = ["Lowest-Selling Menu Items:"]
        for idx, (name, qty) in enumerate(items[:5], 1):
            lines.append(f"{idx}. {name} — {qty} sold")
        return "\n".join(lines)

    if intent == "top_revenue_menu":
        items = sorted(data["item_rev"].items(), key=lambda x: x[1], reverse=True)
        if not items or items[0][1] == 0:
            return "No menu revenue has been recorded yet."
        lines = ["Highest-Revenue Menu Items:"]
        for idx, (name, rev) in enumerate(items[:5], 1):
            lines.append(f"{idx}. {name} — Rs. {rev:,.0f} ({data['item_qty'].get(name, 0)} sold)")
        return "\n".join(lines)

    if intent == "inventory_restock":
        low = data["low_stock"]
        if not low:
            return "All inventory items are currently above minimum stock levels."
        lines = [f"Inventory Items Needing Restock ({len(low)}):"]
        for item in low:
            lines.append(
                f"• {item.name}: {item.quantity} {item.unit} left (min {item.minimumStock} {item.unit})"
            )
        return "\n".join(lines)

    if intent == "reservations_today":
        return f"There are {data['reservations_today']} active reservation(s) scheduled for today ({data['today_date']})."

    if intent == "reservations_confirmed":
        dist = data["reservations_status"]
        confirmed = dist.get("Confirmed", 0) + dist.get("Reserved", 0)
        return f"Active confirmed/reserved bookings: {confirmed}."

    if intent == "reservations_distribution":
        dist = data["reservations_status"]
        if not dist:
            return "No reservations recorded yet."
        parts = [f"{k}: {v}" for k, v in dist.items()]
        return "Reservation Status Distribution: " + " • ".join(parts)

    if intent in ("business_problems", "improve_sales", "business_summary"):
        problems = []
        recs = []
        if data["pending_orders"] > 0:
            problems.append(f"{data['pending_orders']} pending order(s) waiting in queue")
            recs.append("Prioritize pending orders to speed up fulfillment.")
        if data["low_stock"]:
            problems.append(f"{len(data['low_stock'])} inventory item(s) at or below minimum stock")
            recs.append("Restock low-inventory items before peak hours.")
        if not problems:
            problems.append("No critical operational bottlenecks detected")
            recs.append("Promote top-selling items to increase average ticket size.")
        return (
            f"Business Summary ({data['today_date']}):\n"
            f"• Today's Paid Revenue: Rs. {data['today_revenue']:,.0f} ({data['today_orders']} orders)\n"
            f"• 30-Day Paid Revenue: Rs. {data['month_revenue']:,.0f}\n"
            f"Observations: {'; '.join(problems)}.\n"
            f"Recommendations: {' '.join(recs)}"
        )

    return (
        "I can answer questions about today's sales, monthly revenue, weekly comparisons, "
        "pending/completed orders, best/low-selling menu items, low-stock inventory, "
        "and reservations. Please try asking one of those!"
    )
