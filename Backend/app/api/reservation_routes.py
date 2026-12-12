
from datetime import datetime, timezone
from typing import Optional

from fastapi import APIRouter, Depends, HTTPException, status
from pydantic import BaseModel, Field

from app.models.reservation import Reservation

from app.services.reservation_service import (
    create_reservation,
    get_reservation,
    get_all_reservations,
    update_reservation,
    delete_reservation
)

from app.services.table_service import get_table, get_all_tables

from app.core.dependencies import (
    get_current_user,
    require_role
)


router = APIRouter(
    prefix="/reservations",
    tags=["Reservation Management"]
)


class ReservationUpdate(BaseModel):
    customer_name: Optional[str] = Field(None, min_length=2)
    customer_phone: Optional[str] = None
    table_id: Optional[str] = None
    reservation_date: Optional[datetime] = None
    number_of_guests: Optional[int] = Field(None, gt=0)
    status: Optional[str] = None
    special_request: Optional[str] = None


def check_table_availability(
    table_id: Optional[str],
    reservation_date: datetime,
    guests: int,
    exclude_reservation_id: Optional[str] = None
):
    if table_id is None:
        return

    table = get_table(table_id)

    if not table:
        raise HTTPException(
            status_code=404,
            detail="Selected table not found."
        )

    if table.get("status") == "Occupied":
        raise HTTPException(
            status_code=409,
            detail="Selected table is currently occupied."
        )

    if table.get("capacity", 0) < guests:
        raise HTTPException(
            status_code=400,
            detail="Selected table does not have enough capacity."
        )

    for existing in get_all_reservations():
        if existing.get("reservation_id") == exclude_reservation_id:
            continue

        if existing.get("table_id") != table_id:
            continue

        if existing.get("status") in ["Cancelled", "Completed"]:
            continue

        existing_date = existing.get("reservation_date")

        if isinstance(existing_date, datetime):
            existing_date = existing_date.replace(
                tzinfo=timezone.utc
            )

            requested_date = reservation_date.replace(
                tzinfo=timezone.utc
            )

            if existing_date == requested_date:
                raise HTTPException(
                    status_code=409,
                    detail="This table already has a reservation at that date and time."
                )


@router.post("/", status_code=status.HTTP_201_CREATED)
def add_reservation(
    reservation: Reservation,
    current_user: dict = Depends(require_role("staff", "administrator"))
):
    check_table_availability(
        reservation.table_id,
        reservation.reservation_date,
        reservation.number_of_guests
    )

    reservation_id = create_reservation(reservation)

    return {
        "message": "Reservation created successfully.",
        "reservation_id": reservation_id
    }


@router.get("/")
def list_reservations(
    current_user: dict = Depends(
        require_role("staff", "administrator")
    )
):
    return get_all_reservations()


@router.get("/{reservation_id}")
def read_reservation(
    reservation_id: str,
    current_user: dict = Depends(
        require_role("staff", "administrator")
    )
):
    reservation = get_reservation(reservation_id)

    if not reservation:
        raise HTTPException(
            status_code=404,
            detail="Reservation not found."
        )

    return reservation


@router.put("/{reservation_id}")
def edit_reservation(
    reservation_id: str,
    reservation: ReservationUpdate,
    current_user: dict = Depends(
        require_role("staff", "administrator")
    )
):
    existing = get_reservation(reservation_id)

    if not existing:
        raise HTTPException(
            status_code=404,
            detail="Reservation not found."
        )

    update_data = reservation.model_dump(exclude_unset=True)

    if not update_data:
        raise HTTPException(
            status_code=400,
            detail="No update data provided."
        )

    new_table_id = update_data.get(
        "table_id",
        existing.get("table_id")
    )

    new_date = update_data.get(
        "reservation_date",
        existing.get("reservation_date")
    )

    new_guests = update_data.get(
        "number_of_guests",
        existing.get("number_of_guests")
    )

    if "reservation_date" not in update_data and isinstance(new_date, str):
        new_date = datetime.fromisoformat(new_date)

    if "reservation_date" in update_data and new_date.tzinfo is None:
        new_date = new_date.replace(tzinfo=timezone.utc)

    if update_data.get("status") not in ["Cancelled", "Completed"]:
        check_table_availability(
            new_table_id,
            new_date,
            new_guests,
            exclude_reservation_id=reservation_id
        )

    update_reservation(reservation_id, update_data)

    return {
        "message": "Reservation updated successfully."
    }


@router.delete("/{reservation_id}")
def remove_reservation(
    reservation_id: str,
    current_user: dict = Depends(
        require_role("administrator")
    )
):
    existing = get_reservation(reservation_id)

    if not existing:
        raise HTTPException(
            status_code=404,
            detail="Reservation not found."
        )

    delete_reservation(reservation_id)

    return {
        "message": "Reservation deleted successfully."
    }
