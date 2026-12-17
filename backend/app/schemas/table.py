"""Table schemas for ManageTablesActivity & AddTableActivity."""

from __future__ import annotations

from typing import Literal

from pydantic import BaseModel, Field

TableStatus = Literal["Available", "Occupied", "Reserved"]
TableLocation = Literal["Indoor", "Outdoor", "Terrace", "Private"]


class InitialReservationInput(BaseModel):
    customerName: str = Field(..., min_length=1, max_length=120)
    guests: int = Field(..., ge=1, le=100)
    date: str = Field(..., pattern=r"^\d{4}-\d{2}-\d{2}$")
    startTime: str = Field(..., pattern=r"^\d{2}:\d{2}$")
    endTime: str = Field(..., pattern=r"^\d{2}:\d{2}$")


class TableCreate(BaseModel):
    name: str = Field(..., min_length=1, max_length=80)
    seats: int = Field(..., ge=1, le=100)
    location: str = Field(default="Indoor", min_length=1, max_length=40)
    status: TableStatus = "Available"
    initialReservation: InitialReservationInput | None = None


class TableUpdate(BaseModel):
    name: str | None = Field(default=None, min_length=1, max_length=80)
    seats: int | None = Field(default=None, ge=1, le=100)
    location: str | None = Field(default=None, min_length=1, max_length=40)
    status: TableStatus | None = None


class TableStatusUpdate(BaseModel):
    status: TableStatus


class TableResponse(BaseModel):
    id: str
    name: str
    seats: int
    status: str
    location: str
    createdAt: int
    updatedAt: int


class TableStatistics(BaseModel):
    total: int
    available: int
    occupied: int
    reserved: int


class TableListResponse(BaseModel):
    tables: list[TableResponse]
    statistics: TableStatistics
