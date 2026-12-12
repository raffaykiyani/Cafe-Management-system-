
from app.models.menu_item import MenuItem

from app.services.firestore_service import (
    create_document,
    get_document,
    get_all_documents,
    update_document,
    delete_document
)


COLLECTION_NAME = "menu_items"


def create_menu_item(menu_item: MenuItem):
    """Create a new menu item in Firestore."""

    item_id = create_document(
        collection_name=COLLECTION_NAME,
        data=menu_item
    )

    return item_id


def get_menu_item(item_id: str):
    """Retrieve one menu item."""

    return get_document(COLLECTION_NAME, item_id)


def get_all_menu_items():
    """Retrieve all menu items."""

    return get_all_documents(COLLECTION_NAME)


def update_menu_item(item_id: str, data: dict):
    """Update an existing menu item."""

    return update_document(
        collection_name=COLLECTION_NAME,
        document_id=item_id,
        data=data
    )


def delete_menu_item(item_id: str):
    """Delete a menu item."""

    return delete_document(
        collection_name=COLLECTION_NAME,
        document_id=item_id
    )
