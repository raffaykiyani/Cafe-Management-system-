
from pydantic import BaseModel, Field
from typing import Optional
from datetime import datetime, timezone


class Reservation(BaseModel):
    reservation_id: Optional[str] = None

    customer_name: str = Field(..., min_length=2)
    customer_phone: str

    table_id: Optional[str] = None

    reservation_date: datetime
    number_of_guests: int = Field(..., gt=0)

    status: str = "Pending"
    special_request: Optional[str] = None

    created_at: datetime = Field(
        default_factory=lambda: datetime.now(timezone.utc)
    )
