
from pydantic import BaseModel, Field
from typing import Optional
from datetime import datetime, timezone


class CafeTable(BaseModel):
    table_id: Optional[str] = None
    table_name: str = Field(..., min_length=1)
    capacity: int = Field(..., gt=0)

    status: str = "Available"
    location: Optional[str] = None

    created_at: datetime = Field(
        default_factory=lambda: datetime.now(timezone.utc)
    )
