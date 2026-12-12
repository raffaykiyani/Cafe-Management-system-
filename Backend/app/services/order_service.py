
from app.models.order import Order

from app.services.firestore_service import (
    create_document,
    get_document,
    get_all_documents,
    update_document,
    delete_document
)


COLLECTION_NAME = "orders"


def create_order(order: Order):
    order_id = create_document(
        collection_name=COLLECTION_NAME,
        data=order
    )

    return order_id


def get_order(order_id: str):
    return get_document(
        COLLECTION_NAME,
        order_id
    )


def get_all_orders():
    return get_all_documents(
        COLLECTION_NAME
    )


def update_order(order_id: str, data: dict):
    return update_document(
        collection_name=COLLECTION_NAME,
        document_id=order_id,
        data=data
    )


def delete_order(order_id: str):
    return delete_document(
        COLLECTION_NAME,
        order_id
    )
