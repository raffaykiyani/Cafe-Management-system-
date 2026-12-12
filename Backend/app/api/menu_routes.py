
from fastapi import APIRouter, Depends, HTTPException, status
from pydantic import BaseModel, Field
from typing import Optional

from app.models.menu_item import MenuItem

from app.services.menu_service import (
    create_menu_item,
    get_menu_item,
    get_all_menu_items,
    update_menu_item,
    delete_menu_item
)

from app.core.dependencies import (
    get_current_user,
    require_role
)


router = APIRouter(
    prefix="/menu",
    tags=["Menu Management"]
)


# UPDATE REQUEST SCHEMA
class MenuItemUpdate(BaseModel):
    name: Optional[str] = Field(None, min_length=2)
    description: Optional[str] = None
    price: Optional[float] = Field(None, gt=0)
    category: Optional[str] = None
    image_url: Optional[str] = None
    is_available: Optional[bool] = None


# CREATE MENU ITEM - ADMIN ONLY
@router.post("/", status_code=status.HTTP_201_CREATED)
def add_menu_item(
    menu_item: MenuItem,
    current_user: dict = Depends(
        require_role("administrator")
    )
):
    item_id = create_menu_item(menu_item)

    return {
        "message": "Menu item created successfully.",
        "item_id": item_id
    }


# GET ALL MENU ITEMS - STAFF AND ADMIN
@router.get("/")
def list_menu_items(
    current_user: dict = Depends(get_current_user)
):
    return get_all_menu_items()


# GET SINGLE MENU ITEM - STAFF AND ADMIN
@router.get("/{item_id}")
def read_menu_item(
    item_id: str,
    current_user: dict = Depends(get_current_user)
):
    item = get_menu_item(item_id)

    if not item:
        raise HTTPException(
            status_code=404,
            detail="Menu item not found."
        )

    return item


# UPDATE MENU ITEM - ADMIN ONLY
@router.put("/{item_id}")
def edit_menu_item(
    item_id: str,
    menu_item: MenuItemUpdate,
    current_user: dict = Depends(
        require_role("administrator")
    )
):
    existing_item = get_menu_item(item_id)

    if not existing_item:
        raise HTTPException(
            status_code=404,
            detail="Menu item not found."
        )

    update_data = menu_item.model_dump(exclude_unset=True)

    if not update_data:
        raise HTTPException(
            status_code=400,
            detail="No update data provided."
        )

    update_menu_item(item_id, update_data)

    return {
        "message": "Menu item updated successfully."
    }


# DELETE MENU ITEM - ADMIN ONLY
@router.delete("/{item_id}")
def remove_menu_item(
    item_id: str,
    current_user: dict = Depends(
        require_role("administrator")
    )
):
    existing_item = get_menu_item(item_id)

    if not existing_item:
        raise HTTPException(
            status_code=404,
            detail="Menu item not found."
        )

    delete_menu_item(item_id)

    return {
        "message": "Menu item deleted successfully."
    }
