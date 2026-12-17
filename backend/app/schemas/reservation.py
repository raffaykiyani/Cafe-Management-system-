"""Reservation schemas for ManageReservationsActivity & ManageTablesActivity."""

from __future__ import annotations

from pydantic import BaseModel, Field


class ReservationCreate(BaseModel):
    tableName: str = Field(..., min_length=1, max_length=80)
    customerName: str = Field(..., min_length=1, max_length=120)
    guests: int = Field(..., ge=1, le=100)
    date: str = Field(..., pattern=r"^\d{4}-\d{2}-\d{2}$")
    startTime: str = Field(..., pattern=r"^\d{2}:\d{2}$")
    endTime: str = Field(..., pattern=r"^\d{2}:\d{2}$")
    allowPast: bool = Field(
        default=False,
        description="Internal/testing flag; production bookings disallow past slots.",
    )


class ReservationUpdate(BaseModel):
    customerName: str | None = Field(default=None, min_length=1, max_length=120)
    guests: int | None = Field(default=None, ge=1, le=100)
    date: str | None = Field(default=None, pattern=r"^\d{4}-\d{2}-\d{2}$")
    startTime: str | None = Field(default=None, pattern=r"^\d{2}:\d{2}$")
    endTime: str | None = Field(default=None, pattern=r"^\d{2}:\d{2}$")


class ReservationResponse(BaseModel):
    id: str
    tableId: str = ""
    tableName: str
    customerName: str
    guests: int
    date: str
    startTime: str
    endTime: str
    status: str
    createdAt: int
    updatedAt: int


class ReservationStatistics(BaseModel):
    total: int
    active: int
    cancelled: int


class ReservationListResponse(BaseModel):
    reservations: list[ReservationResponse]
    statistics: ReservationStatistics
