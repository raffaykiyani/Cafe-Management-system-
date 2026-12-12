
from typing import Any, Dict, Optional, Union
from pydantic import BaseModel

from app.core.firebase import db


def prepare_data(data: Union[BaseModel, Dict[str, Any]]) -> Dict[str, Any]:
    """Convert a Pydantic model or dictionary into Firestore-compatible data."""

    if isinstance(data, BaseModel):
        return data.model_dump(exclude_none=True)

    return data


def create_document(
    collection_name: str,
    data: Union[BaseModel, Dict[str, Any]],
    document_id: Optional[str] = None
):
    """Create a new Firestore document."""

    collection = db.collection(collection_name)

    if document_id:
        document = collection.document(document_id)
    else:
        document = collection.document()

    document.set(prepare_data(data))

    return document.id


def get_document(collection_name: str, document_id: str):
    """Retrieve one document from Firestore."""

    document = (
        db.collection(collection_name)
        .document(document_id)
        .get()
    )

    if document.exists:
        return {"id": document.id, **document.to_dict()}

    return None


def get_all_documents(collection_name: str):
    """Retrieve all documents from a collection."""

    documents = db.collection(collection_name).stream()

    return [
        {"id": document.id, **document.to_dict()}
        for document in documents
    ]


def update_document(
    collection_name: str,
    document_id: str,
    data: Union[BaseModel, Dict[str, Any]]
):
    """Update an existing Firestore document."""

    document = (
        db.collection(collection_name)
        .document(document_id)
    )

    document.update(prepare_data(data))

    return True


def delete_document(collection_name: str, document_id: str):
    """Delete a Firestore document."""

    document = (
        db.collection(collection_name)
        .document(document_id)
    )

    document.delete()

    return True
