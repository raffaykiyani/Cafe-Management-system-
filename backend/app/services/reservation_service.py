"""Firestore service for ManageReservationsActivity & table bookings."""

from __future__ import annotations

from typing import Any

from fastapi import HTTPException, status

from app.schemas.reservation import (
    ReservationCreate,
    ReservationListResponse,
    ReservationResponse,
    ReservationStatistics,
    ReservationUpdate,
)
from app.services.table_service import (
    RESERVATIONS_COLLECTION,
    TABLES_COLLECTION,
    find_table_by_name,
    has_reservation_conflict,
    sync_table_status_from_reservations,
)
from app.services.time_utils import (
    is_slot_in_past,
    now_ms,
    parse_date_strict,
    parse_time_to_minutes,
)


def _to_response(doc_id: str, data: dict[str, Any]) -> ReservationResponse:
    ts = int(data.get("createdAt") or now_ms())
    return ReservationResponse(
        id=doc_id,
        tableId=str(data.get("tableId", "")),
        tableName=str(data.get("tableName", "")),
        customerName=str(data.get("customerName", "")),
        guests=int(data.get("guests", 1)),
        date=str(data.get("date", "")),
        startTime=str(data.get("startTime", "")),
        endTime=str(data.get("endTime", "")),
        status=str(data.get("status", "Reserved")),
        createdAt=ts,
        updatedAt=int(data.get("updatedAt") or ts),
    )


def list_reservations(
    db: Any,
    status_filter: str = "All",
    table_name: str | None = None,
    search: str | None = None,
) -> ReservationListResponse:
    all_reservations = [
        _to_response(doc.id, doc.to_dict() or {})
        for doc in db.collection(RESERVATIONS_COLLECTION).stream()
    ]
    all_reservations.sort(key=lambda r: r.createdAt, reverse=True)

    cancelled_count = sum(1 for r in all_reservations if r.status.lower() == "cancelled")
    active_count = len(all_reservations) - cancelled_count
    stats = ReservationStatistics(
        total=len(all_reservations),
        active=active_count,
        cancelled=cancelled_count,
    )

    norm_filter = (status_filter or "All").strip()
    table_filter = (table_name or "").strip().lower()
    query = (search or "").strip().lower()

    visible: list[ReservationResponse] = []
    for res in all_reservations:
        if norm_filter.lower() != "all" and res.status.lower() != norm_filter.lower():
            continue
        if table_filter and res.tableName.strip().lower() != table_filter:
            continue
        if query:
            if (
                query not in res.customerName.lower()
                and query not in res.tableName.lower()
                and query not in res.date.lower()
            ):
                continue
        visible.append(res)

    return ReservationListResponse(reservations=visible, statistics=stats)


def create_reservation(
    db: Any,
    payload: ReservationCreate,
    tz_offset_minutes: int = 0,
) -> ReservationResponse:
    table = find_table_by_name(db, payload.tableName)
    if table is None:
        raise HTTPException(
            status_code=status.HTTP_404_NOT_FOUND,
            detail=f"Table '{payload.tableName}' not found.",
        )

    if table.status.lower() == "occupied":
        raise HTTPException(
            status_code=status.HTTP_400_BAD_REQUEST,
            detail="This table is currently occupied. Release it before accepting a reservation.",
        )

    if payload.guests < 1 or payload.guests > table.seats:
        raise HTTPException(
            status_code=status.HTTP_400_BAD_REQUEST,
            detail=f"Guest count must be between 1 and {table.seats}.",
        )

    try:
        parse_date_strict(payload.date)
        start_min = parse_time_to_minutes(payload.startTime)
        end_min = parse_time_to_minutes(payload.endTime)
    except ValueError as exc:
        raise HTTPException(
            status_code=status.HTTP_400_BAD_REQUEST,
            detail=str(exc),
        ) from exc

    if start_min >= end_min:
        raise HTTPException(
            status_code=status.HTTP_400_BAD_REQUEST,
            detail="End time must be later than start time.",
        )

    if not payload.allowPast and is_slot_in_past(
        payload.date, payload.startTime, tz_offset_minutes
    ):
        raise HTTPException(
            status_code=status.HTTP_400_BAD_REQUEST,
            detail="Reservation cannot be in the past.",
        )

    if has_reservation_conflict(
        db, table.name, payload.date, payload.startTime, payload.endTime
    ):
        raise HTTPException(
            status_code=status.HTTP_409_CONFLICT,
            detail="This table already has a reservation during the selected time slot.",
        )

    ts = now_ms()
    doc_data = {
        "tableId": table.id,
        "tableName": table.name,
        "customerName": payload.customerName.strip(),
        "guests": payload.guests,
        "date": payload.date,
        "startTime": payload.startTime,
        "endTime": payload.endTime,
        "status": "Reserved",
        "createdAt": ts,
        "updatedAt": ts,
    }
    _, doc_ref = db.collection(RESERVATIONS_COLLECTION).add(doc_data)

    # Mark table Reserved
    db.collection(TABLES_COLLECTION).document(table.id).update(
        {"status": "Reserved", "updatedAt": ts}
    )

    return _to_response(doc_ref.id, doc_data)


def update_reservation(
    db: Any, reservation_id: str, payload: ReservationUpdate
) -> ReservationResponse:
    doc_ref = db.collection(RESERVATIONS_COLLECTION).document(reservation_id)
    snap = doc_ref.get()
    if not snap.exists:
        raise HTTPException(
            status_code=status.HTTP_404_NOT_FOUND,
            detail=f"Reservation '{reservation_id}' not found.",
        )

    existing = snap.to_dict() or {}
    if str(existing.get("status", "")).lower() == "cancelled":
        raise HTTPException(
            status_code=status.HTTP_400_BAD_REQUEST,
            detail="Cancelled reservations cannot be edited.",
        )

    table_name = str(existing.get("tableName", ""))
    table = find_table_by_name(db, table_name)
    if table is None:
        raise HTTPException(
            status_code=status.HTTP_404_NOT_FOUND,
            detail="The associated table was not found.",
        )

    customer = (
        payload.customerName.strip()
        if payload.customerName is not None
        else str(existing.get("customerName", ""))
    )
    guests = payload.guests if payload.guests is not None else int(existing.get("guests", 1))
    date_str = payload.date if payload.date is not None else str(existing.get("date", ""))
    start_time = (
        payload.startTime if payload.startTime is not None else str(existing.get("startTime", ""))
    )
    end_time = (
        payload.endTime if payload.endTime is not None else str(existing.get("endTime", ""))
    )

    if guests < 1 or guests > table.seats:
        raise HTTPException(
            status_code=status.HTTP_400_BAD_REQUEST,
            detail=f"Guests must be between 1 and {table.seats}.",
        )

    try:
        parse_date_strict(date_str)
        start_min = parse_time_to_minutes(start_time)
        end_min = parse_time_to_minutes(end_time)
    except ValueError as exc:
        raise HTTPException(
            status_code=status.HTTP_400_BAD_REQUEST,
            detail=str(exc),
        ) from exc

    if end_min <= start_min:
        raise HTTPException(
            status_code=status.HTTP_400_BAD_REQUEST,
            detail="End time must be after start time.",
        )

    if has_reservation_conflict(
        db,
        table.name,
        date_str,
        start_time,
        end_time,
        exclude_reservation_id=reservation_id,
    ):
        raise HTTPException(
            status_code=status.HTTP_409_CONFLICT,
            detail="This table already has a reservation during that time.",
        )

    updates = {
        "customerName": customer,
        "guests": guests,
        "date": date_str,
        "startTime": start_time,
        "endTime": end_time,
        "updatedAt": now_ms(),
    }
    doc_ref.update(updates)
    existing.update(updates)
    return _to_response(reservation_id, existing)


def cancel_reservation(db: Any, reservation_id: str) -> ReservationResponse:
    doc_ref = db.collection(RESERVATIONS_COLLECTION).document(reservation_id)
    snap = doc_ref.get()
    if not snap.exists:
        raise HTTPException(
            status_code=status.HTTP_404_NOT_FOUND,
            detail=f"Reservation '{reservation_id}' not found.",
        )

    existing = snap.to_dict() or {}
    updates = {"status": "Cancelled", "updatedAt": now_ms()}
    doc_ref.update(updates)
    existing.update(updates)

    sync_table_status_from_reservations(db, str(existing.get("tableName", "")))
    return _to_response(reservation_id, existing)
