"""Inventory supply schemas for ManageInventoryActivity & AddInventoryItemActivity."""

from __future__ import annotations

from typing import Literal

from pydantic import BaseModel, Field

InventoryUnit = Literal["kg", "grams", "litres", "ml", "pieces", "bottles", "packs"]
StockStatus = Literal["IN STOCK", "LOW STOCK", "CRITICAL"]


class InventoryItemCreate(BaseModel):
    name: str = Field(..., min_length=1, max_length=120)
    description: str = Field(default="", max_length=500)
    quantity: float = Field(..., ge=0)
    unit: str = Field(..., min_length=1, max_length=30)
    price: float = Field(..., gt=0)
    minimumStock: float = Field(..., ge=0)
    imageUrl: str = Field(default="", max_length=1000)


class InventoryItemUpdate(BaseModel):
    name: str | None = Field(default=None, min_length=1, max_length=120)
    description: str | None = Field(default=None, max_length=500)
    quantity: float | None = Field(default=None, ge=0)
    unit: str | None = Field(default=None, min_length=1, max_length=30)
    price: float | None = Field(default=None, gt=0)
    minimumStock: float | None = Field(default=None, ge=0)
    imageUrl: str | None = Field(default=None, max_length=1000)


class InventoryItemResponse(BaseModel):
    id: str
    name: str
    description: str = ""
    quantity: float
    unit: str
    price: float
    minimumStock: float
    imageUrl: str = ""
    stockValue: float
    stockStatus: StockStatus
    createdAt: int
    updatedAt: int


class InventorySummary(BaseModel):
    totalItems: int
    lowStockCount: int
    criticalStockCount: int
    totalInventoryValue: float


class InventoryListResponse(BaseModel):
    items: list[InventoryItemResponse]
    summary: InventorySummary
