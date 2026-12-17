"""Menu item schemas for ManageMenuActivity & AddMenuItemActivity."""

from __future__ import annotations

from typing import Literal

from pydantic import BaseModel, Field

MenuCategory = Literal["coffee", "tea", "snacks", "meals"]


class MenuItemCreate(BaseModel):
    name: str = Field(..., min_length=1, max_length=120)
    description: str = Field(..., min_length=1, max_length=500)
    price: float = Field(..., gt=0)
    category: str = Field(..., min_length=1, max_length=40)
    imageUrl: str = Field(default="", max_length=1000)
    available: bool = True


class MenuItemUpdate(BaseModel):
    name: str | None = Field(default=None, min_length=1, max_length=120)
    description: str | None = Field(default=None, min_length=1, max_length=500)
    price: float | None = Field(default=None, gt=0)
    category: str | None = Field(default=None, min_length=1, max_length=40)
    imageUrl: str | None = Field(default=None, max_length=1000)
    available: bool | None = None


class MenuItemResponse(BaseModel):
    id: str
    name: str
    description: str
    price: float
    category: str
    imageUrl: str = ""
    available: bool = True
    createdAt: int
    updatedAt: int


class MenuListResponse(BaseModel):
    items: list[MenuItemResponse]
    total: int
