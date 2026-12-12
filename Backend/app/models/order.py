
from pydantic import BaseModel, Field
from typing import Optional, List
from datetime import datetime, timezone


class OrderItem(BaseModel):
    menu_item_id: str
    name: str
    quantity: int = Field(..., gt=0)
    price: float = Field(..., gt=0)
    subtotal: float = Field(..., gt=0)


class Order(BaseModel):
    order_id: Optional[str] = None
    table_id: Optional[str] = None
    items: List[OrderItem]

    total_amount: float = Field(..., ge=0)
    status: str = "Pending"
    payment_status: str = "Unpaid"
    payment_method: Optional[str] = None

    created_at: datetime = Field(
        default_factory=lambda: datetime.now(timezone.utc)
    )
