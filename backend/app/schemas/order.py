"""Order, payment, and invoice schemas."""

from __future__ import annotations

from typing import Literal

from pydantic import BaseModel, Field

OrderStatus = Literal["Pending", "Preparing", "Ready", "Completed", "Cancelled"]
PaymentStatus = Literal["Unpaid", "Paid", "Failed"]
PaymentMethod = Literal["Cash", "Card", "Mobile Wallet"]

VALID_ORDER_STATUSES = ("Pending", "Preparing", "Ready", "Completed", "Cancelled")
VALID_PAYMENT_METHODS = ("Cash", "Card", "Mobile Wallet")


class OrderCreate(BaseModel):
    tableName: str = Field(..., min_length=1, max_length=100)
    items: dict[str, int] = Field(..., min_length=1)
    itemPrices: dict[str, float] = Field(default_factory=dict)
    total: float | None = Field(default=None, ge=0)
    notes: str | None = Field(default="", max_length=500)


class OrderStatusUpdate(BaseModel):
    status: OrderStatus


class OrderPaymentRequest(BaseModel):
    paymentMethod: PaymentMethod


class OrderResponse(BaseModel):
    id: str
    orderNumber: int
    tableName: str
    items: dict[str, int]
    itemPrices: dict[str, float]
    total: float
    status: str
    createdAt: int
    paymentStatus: str
    paymentMethod: str
    paidAt: int
    notes: str = ""
    staffUid: str = ""


class OrderStatistics(BaseModel):
    total: int
    pending: int
    preparing: int
    ready: int
    completed: int
    revenue: float
    paidCount: int
    unpaidCount: int


class OrderListResponse(BaseModel):
    orders: list[OrderResponse]
    statistics: OrderStatistics


class InvoiceLineItem(BaseModel):
    itemName: str
    quantity: int
    unitPrice: float
    amount: float


class OrderBillResponse(BaseModel):
    orderId: str
    orderNumber: int
    tableName: str
    createdAt: int
    status: str
    paymentStatus: str
    paymentMethod: str
    paidAt: int
    lineItems: list[InvoiceLineItem]
    total: float
    currency: str = "Rs."
    note: str = "Thank you for visiting!"
