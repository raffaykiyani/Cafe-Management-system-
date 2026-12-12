
from pydantic import BaseModel, EmailStr, Field
from typing import Optional
from datetime import datetime, timezone


class User(BaseModel):
    full_name: str
    email: EmailStr
    password: str
    role: str  # administrator or staff
    phone: Optional[str] = None
    is_active: bool = True

    created_at: datetime = Field(
        default_factory=lambda: datetime.now(timezone.utc)
    )
