
from fastapi import APIRouter, Depends, HTTPException, status
from pydantic import BaseModel, Field
from typing import Optional

from app.models.table import CafeTable

from app.services.table_service import (
    create_table,
    get_table,
    get_all_tables,
    update_table,
    delete_table
)

from app.core.dependencies import (
    get_current_user,
    require_role
)


router = APIRouter(
    prefix="/tables",
    tags=["Table Management"]
)


class TableUpdate(BaseModel):
    table_name: Optional[str] = Field(None, min_length=1)
    capacity: Optional[int] = Field(None, gt=0)
    status: Optional[str] = None
    location: Optional[str] = None


@router.post("/", status_code=status.HTTP_201_CREATED)
def add_table(
    table: CafeTable,
    current_user: dict = Depends(require_role("administrator"))
):
    table_id = create_table(table)

    return {
        "message": "Table created successfully.",
        "table_id": table_id
    }


@router.get("/")
def list_tables(
    current_user: dict = Depends(get_current_user)
):
    return get_all_tables()


@router.get("/{table_id}")
def read_table(
    table_id: str,
    current_user: dict = Depends(get_current_user)
):
    table = get_table(table_id)

    if not table:
        raise HTTPException(
            status_code=404,
            detail="Table not found."
        )

    return table


@router.put("/{table_id}")
def edit_table(
    table_id: str,
    table: TableUpdate,
    current_user: dict = Depends(require_role("administrator"))
):
    existing_table = get_table(table_id)

    if not existing_table:
        raise HTTPException(
            status_code=404,
            detail="Table not found."
        )

    update_data = table.model_dump(exclude_unset=True)

    if not update_data:
        raise HTTPException(
            status_code=400,
            detail="No update data provided."
        )

    update_table(table_id, update_data)

    return {
        "message": "Table updated successfully."
    }


@router.delete("/{table_id}")
def remove_table(
    table_id: str,
    current_user: dict = Depends(require_role("administrator"))
):
    existing_table = get_table(table_id)

    if not existing_table:
        raise HTTPException(
            status_code=404,
            detail="Table not found."
        )

    delete_table(table_id)

    return {
        "message": "Table deleted successfully."
    }
