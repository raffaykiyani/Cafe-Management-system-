
from datetime import datetime, timezone
from zoneinfo import ZoneInfo

from app.services.firestore_service import get_all_documents


PAKISTAN_TZ = ZoneInfo("Asia/Karachi")


def get_staff_dashboard_stats():
    # Fetch orders and tables from Firestore.
    orders = get_all_documents("orders")
    tables = get_all_documents("tables")

    # Get today's date in Pakistan.
    today = datetime.now(PAKISTAN_TZ).date()

    # Initialize dashboard counters.
    today_orders = 0
    today_revenue = 0.0

    pending_orders = 0
    preparing_orders = 0
    ready_orders = 0
    completed_orders = 0

    for order in orders:
        status = order.get("status", "Pending")

        if status == "Cancelled":
            continue

        # Count order statuses.
        if status == "Pending":
            pending_orders += 1
        elif status == "Preparing":
            preparing_orders += 1
        elif status == "Ready":
            ready_orders += 1
        elif status == "Completed":
            completed_orders += 1

        # Read order creation date.
        created_at = order.get("created_at")

        if isinstance(created_at, datetime):
            if created_at.tzinfo is None:
                created_at = created_at.replace(
                    tzinfo=timezone.utc
                )

            local_date = created_at.astimezone(
                PAKISTAN_TZ
            ).date()

            if local_date == today:
                today_orders += 1

        # Count revenue only from paid orders.
        if (
            order.get("payment_status") == "Paid"
            and isinstance(created_at, datetime)
            and created_at.astimezone(PAKISTAN_TZ).date() == today
        ):
            today_revenue += float(
                order.get("total_amount", 0)
            )

    # Calculate table availability.
    available_tables = sum(
        1 for table in tables
        if table.get("status") == "Available"
    )

    occupied_tables = sum(
        1 for table in tables
        if table.get("status") == "Occupied"
    )

    reserved_tables = sum(
        1 for table in tables
        if table.get("status") == "Reserved"
    )

    return {
        "today_orders": today_orders,
        "today_revenue": round(today_revenue, 2),

        "pending_orders": pending_orders,
        "preparing_orders": preparing_orders,
        "ready_orders": ready_orders,
        "completed_orders": completed_orders,

        "total_tables": len(tables),
        "available_tables": available_tables,
        "occupied_tables": occupied_tables,
        "reserved_tables": reserved_tables
    }
