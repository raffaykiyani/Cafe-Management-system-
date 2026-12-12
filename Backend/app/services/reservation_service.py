
from app.models.reservation import Reservation

from app.services.firestore_service import (
    create_document,
    get_document,
    get_all_documents,
    update_document,
    delete_document
)


COLLECTION_NAME = "reservations"


def create_reservation(reservation: Reservation):
    reservation_id = create_document(
        collection_name=COLLECTION_NAME,
        data=reservation
    )

    return reservation_id


def get_reservation(reservation_id: str):
    return get_document(
        COLLECTION_NAME,
        reservation_id
    )


def get_all_reservations():
    return get_all_documents(
        COLLECTION_NAME
    )


def update_reservation(reservation_id: str, data: dict):
    return update_document(
        collection_name=COLLECTION_NAME,
        document_id=reservation_id,
        data=data
    )


def delete_reservation(reservation_id: str):
    return delete_document(
        COLLECTION_NAME,
        reservation_id
    )
