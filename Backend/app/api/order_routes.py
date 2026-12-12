
from typing import Optional, Literal

from fastapi import APIRouter, Depends, HTTPException, status
from pydantic import BaseModel, Field

from app.models.order import Order, OrderItem

from app.services.order_service import (
    create_order,
    get_order,
    get_all_orders,
    update_order,
    delete_order
)

from app.services.firestore_service import get_document

from app.core.dependencies import require_role


router = APIRouter(
    prefix="/orders",
    tags=["Order Management"]
)


# Request format for creating an order.
# The client sends menu item IDs and quantities only.
class OrderRequestItem(BaseModel):
    menu_item_id: str
    quantity: int = Field(..., gt=0)


class OrderCreate(BaseModel):
    table_id: Optional[str] = None
    items: list[OrderRequestItem] = Field(..., min_length=1)


# Allowed order and payment statuses.
class OrderUpdate(BaseModel):
    status: Optional[
        Literal[
            "Pending",
            "Preparing",
            "Ready",
            "Completed",
            "Cancelled"
        ]
    ] = None

    payment_status: Optional[
        Literal["Unpaid", "Paid"]
    ] = None

    payment_method: Optional[
        Literal["Cash", "Card", "Online"]
    ] = None


# CREATE ORDER
@router.post("/", status_code=status.HTTP_201_CREATED)
def add_order(
    order_data: OrderCreate,
    current_user: dict = Depends(
        require_role("staff", "administrator")
    )
):
    validated_items = []
    total_amount = 0.0

    for requested_item in order_data.items:

        menu_item = get_document(
            "menu_items",
            requested_item.menu_item_id
        )

        if not menu_item:
            raise HTTPException(
                status_code=404,
                detail=f"Menu item {requested_item.menu_item_id} not found."
            )

        if not menu_item.get("is_available", False):
            raise HTTPException(
                status_code=400,
                detail=f"{menu_item.get('name')} is currently unavailable."
            )

        price = float(menu_item["price"])
        subtotal = round(price * requested_item.quantity, 2)

        validated_items.append(
            OrderItem(
                menu_item_id=requested_item.menu_item_id,
                name=menu_item["name"],
                quantity=requested_item.quantity,
                price=price,
                subtotal=subtotal
            )
        )

        total_amount += subtotal

    new_order = Order(
        table_id=order_data.table_id,
        items=validated_items,
        total_amount=round(total_amount, 2)
    )

    order_id = create_order(new_order)

    return {
        "message": "Order created successfully.",
        "order_id": order_id,
        "total_amount": round(total_amount, 2)
    }


# GET ALL ORDERS
@router.get("/")
def list_orders(
    current_user: dict = Depends(
        require_role("staff", "administrator")
    )
):
    return get_all_orders()


# GET INDIVIDUAL ORDER
@router.get("/{order_id}")
def read_order(
    order_id: str,
    current_user: dict = Depends(
        require_role("staff", "administrator")
    )
):
    order = get_order(order_id)

    if not order:
        raise HTTPException(
            status_code=404,
            detail="Order not found."
        )

    return order


# UPDATE ORDER STATUS OR PAYMENT
@router.put("/{order_id}")
def edit_order(
    order_id: str,
    order_data: OrderUpdate,
    current_user: dict = Depends(
        require_role("staff", "administrator")
    )
):
    existing_order = get_order(order_id)

    if not existing_order:
        raise HTTPException(
            status_code=404,
            detail="Order not found."
        )

    update_data = order_data.model_dump(
        exclude_unset=True
    )

    if not update_data:
        raise HTTPException(
            status_code=400,
            detail="No update data provided."
        )

    if update_data.get("status") == "Cancelled":
        if existing_order.get("payment_status") == "Paid":
            raise HTTPException(
                status_code=400,
                detail="A paid order cannot be cancelled through this endpoint."
            )

    new_payment_status = update_data.get(
        "payment_status",
        existing_order.get("payment_status", "Unpaid")
    )

    new_payment_method = update_data.get(
        "payment_method",
        existing_order.get("payment_method")
    )

    if new_payment_status == "Paid" and not new_payment_method:
        raise HTTPException(
            status_code=400,
            detail="A payment method is required for paid orders."
        )

    if new_payment_status == "Unpaid":
        update_data["payment_method"] = None

    update_order(order_id, update_data)

    return {
        "message": "Order updated successfully."
    }


# DELETE ORDER (ADMINISTRATOR ONLY)
@router.delete("/{order_id}")
def remove_order(
    order_id: str,
    current_user: dict = Depends(
        require_role("administrator")
    )
):
    existing_order = get_order(order_id)

    if not existing_order:
        raise HTTPException(
            status_code=404,
            detail="Order not found."
        )

    delete_order(order_id)

    return {
        "message": "Order deleted successfully."
    }