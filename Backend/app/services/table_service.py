
from app.models.table import CafeTable

from app.services.firestore_service import (
    create_document,
    get_document,
    get_all_documents,
    update_document,
    delete_document
)


COLLECTION_NAME = "tables"


def create_table(table: CafeTable):
    table_id = create_document(
        collection_name=COLLECTION_NAME,
        data=table
    )

    return table_id


def get_table(table_id: str):
    return get_document(
        COLLECTION_NAME,
        table_id
    )


def get_all_tables():
    return get_all_documents(
        COLLECTION_NAME
    )


def update_table(table_id: str, data: dict):
    return update_document(
        collection_name=COLLECTION_NAME,
        document_id=table_id,
        data=data
    )


def delete_table(table_id: str):
    return delete_document(
        COLLECTION_NAME,
        table_id
    )
