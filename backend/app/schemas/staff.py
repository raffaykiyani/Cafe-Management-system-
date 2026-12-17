"""Staff profile & authentication schemas for StaffProfileActivity."""

from __future__ import annotations

from pydantic import BaseModel, Field


class StaffProfileUpdate(BaseModel):
    name: str | None = Field(default=None, min_length=1, max_length=120)
    role: str | None = Field(default=None, min_length=1, max_length=80)
    phone: str | None = Field(default=None, max_length=30)
    shift: str | None = Field(default=None, max_length=60)


class StaffProfileResponse(BaseModel):
    uid: str
    name: str
    email: str
    role: str
    phone: str = ""
    shift: str = "Morning"
    initial: str
    authenticated: bool = False
    updatedAt: int


class LogoutResponse(BaseModel):
    success: bool
    tokensRevoked: bool
    message: str
