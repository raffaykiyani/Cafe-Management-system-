"""Rule-based natural-language intent classifier for the Café Business Assistant."""

from __future__ import annotations

from dataclasses import dataclass


@dataclass(frozen=True)
class ClassifiedIntent:
    intent: str
    confidence: float


_INTENT_RULES: list[tuple[str, tuple[str, ...]]] = [
    ("compare_weeks", ("compare", "last week", "this week vs", "week over week")),
    ("highest_sales_day", ("highest sales", "best day", "peak day", "busiest day")),
    ("month_revenue", ("this month", "monthly revenue", "monthly sales")),
    ("today_sales", ("today's sales", "today sales", "today revenue", "sales today")),
    ("pending_orders", ("pending", "orders pending")),
    ("completed_orders", ("completed", "orders completed")),
    ("avg_order_value", ("average order", "avg order", "aov", "average ticket")),
    ("top_revenue_menu", ("most revenue", "highest revenue", "revenue by item")),
    ("low_selling_menu", ("low sales", "least selling", "slowest", "worst selling")),
    ("top_selling_menu", ("sells the most", "best selling", "most popular", "top selling")),
    ("inventory_restock", ("restock", "low in stock", "low stock", "below minimum", "shortage")),
    ("reservations_today", ("reservations do we have today", "reservations today", "today's reservations")),
    ("reservations_confirmed", ("confirmed", "reserved")),
    ("reservations_distribution", ("reservation status", "status distribution")),
    ("business_problems", ("problem", "issue", "bottleneck", "risk")),
    ("improve_sales", ("improve sales", "increase sales", "boost", "grow revenue")),
    ("business_summary", ("summary", "summarize", "performing", "performance", "overview")),
]


def classify_intent(question: str) -> ClassifiedIntent:
    q = (question or "").strip().lower()
    if not q:
        return ClassifiedIntent(intent="empty", confidence=0.0)

    for intent, phrases in _INTENT_RULES:
        for phrase in phrases:
            if phrase in q:
                return ClassifiedIntent(intent=intent, confidence=0.9)

    if any(w in q for w in ("sales", "revenue")):
        return ClassifiedIntent(intent="today_sales", confidence=0.6)
    if "order" in q:
        return ClassifiedIntent(intent="pending_orders", confidence=0.6)
    if any(w in q for w in ("menu", "item", "product")):
        return ClassifiedIntent(intent="top_selling_menu", confidence=0.6)
    if any(w in q for w in ("inventory", "stock")):
        return ClassifiedIntent(intent="inventory_restock", confidence=0.6)
    if "reservation" in q or "booking" in q:
        return ClassifiedIntent(intent="reservations_distribution", confidence=0.6)

    return ClassifiedIntent(intent="unsupported", confidence=0.0)
