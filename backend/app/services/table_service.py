"""Firestore service for ManageTablesActivity & AddTableActivity."""

from __future__ import annotations

from typing import Any

from fastapi import HTTPException, status

from app.schemas.table import (
    TableCreate,
    TableListResponse,
    TableResponse,
    TableStatistics,
    TableStatusUpdate,
    TableUpdate,
)
from app.services.time_utils import (
    is_slot_in_past,
    now_ms,
    parse_date_strict,
    parse_time_to_minutes,
    time_ranges_overlap,
)

TABLES_COLLECTION = "tables"
RESERVATIONS_COLLECTION = "reservations"
VALID_LOCATIONS = {"Indoor", "Outdoor", "Terrace", "Private"}


def _to_response(doc_id: str, data: dict[str, Any]) -> TableResponse:
    ts = int(data.get("createdAt") or now_ms())
    return TableResponse(
        id=doc_id,
        name=str(data.get("name", "")),
        seats=int(data.get("seats", 4)),
        status=str(data.get("status", "Available")),
        location=str(data.get("location", "Indoor")),
        createdAt=ts,
        updatedAt=int(data.get("updatedAt") or ts),
    )


def _all_tables(db: Any) -> list[TableResponse]:
    tables = [
        _to_response(doc.id, doc.to_dict() or {})
        for doc in db.collection(TABLES_COLLECTION).stream()
    ]
    tables.sort(key=lambda t: t.name.lower())
    return tables


def find_table_by_name(db: Any, table_name: str) -> TableResponse | None:
    target = table_name.strip().lower()
    for table in _all_tables(db):
        if table.name.strip().lower() == target:
            return table
    return None


def has_active_reservation(db: Any, table_name: str) -> bool:
    target = table_name.strip().lower()
    for doc in db.collection(RESERVATIONS_COLLECTION).stream():
        data = doc.to_dict() or {}
        if (
            str(data.get("tableName", "")).strip().lower() == target
            and str(data.get("status", "")).lower() != "cancelled"
        ):
            return True
    return False


def has_reservation_conflict(
    db: Any,
    table_name: str,
    date_str: str,
    start_time: str,
    end_time: str,
    exclude_reservation_id: str | None = None,
) -> bool:
    new_start = parse_time_to_minutes(start_time)
    new_end = parse_time_to_minutes(end_time)
    target = table_name.strip().lower()

    for doc in db.collection(RESERVATIONS_COLLECTION).stream():
        if exclude_reservation_id and doc.id == exclude_reservation_id:
            continue
        data = doc.to_dict() or {}
        if str(data.get("status", "")).lower() == "cancelled":
            continue
        if str(data.get("tableName", "")).strip().lower() != target:
            continue
        if str(data.get("date", "")) != date_str:
            continue
        existing_start = parse_time_to_minutes(str(data.get("startTime", "00:00")))
        existing_end = parse_time_to_minutes(str(data.get("endTime", "00:00")))
        if time_ranges_overlap(new_start, new_end, existing_start, existing_end):
            return True
    return False


def ensure_default_tables(db: Any) -> list[TableResponse]:
    """Initialize 12 default tables (Table 01-08 Available, 09-12 Occupied) if empty."""
    existing = _all_tables(db)
    if existing:
        return existing

    ts = now_ms()
    created: list[TableResponse] = []
    for i in range(1, 13):
        name = f"Table {i:02d}"
        table_status = "Available" if i <= 8 else "Occupied"
        doc_id = f"table-{i:02d}"
        doc_data = {
            "name": name,
            "seats": 4,
            "status": table_status,
            "location": "Indoor",
            "createdAt": ts + i,
            "updatedAt": ts + i,
        }
        db.collection(TABLES_COLLECTION).document(doc_id).set(doc_data)
        created.append(_to_response(doc_id, doc_data))
    return created


def list_tables(
    db: Any,
    status_filter: str = "All",
    search: str | None = None,
) -> TableListResponse:
    tables = _all_tables(db)
    stats = TableStatistics(
        total=len(tables),
        available=sum(1 for t in tables if t.status == "Available"),
        occupied=sum(1 for t in tables if t.status == "Occupied"),
        reserved=sum(1 for t in tables if t.status == "Reserved"),
    )

    norm_filter = (status_filter or "All").strip()
    query = (search or "").strip().lower()

    visible: list[TableResponse] = []
    for table in tables:
        if norm_filter.lower() != "all" and table.status.lower() != norm_filter.lower():
            continue
        if query and query not in table.name.lower() and query not in table.location.lower():
            continue
        visible.append(table)

    return TableListResponse(tables=visible, statistics=stats)


def create_table(
    db: Any,
    payload: TableCreate,
    tz_offset_minutes: int = 0,
    allow_past_reservation: bool = False,
) -> TableResponse:
    table_name = payload.name.strip()
    if find_table_by_name(db, table_name) is not None:
        raise HTTPException(
            status_code=status.HTTP_409_CONFLICT,
            detail=f"A table with the name '{table_name}' already exists.",
        )

    ts = now_ms()
    final_status = payload.status

    if payload.initialReservation is not None:
        res = payload.initialReservation
        if res.guests > payload.seats:
            raise HTTPException(
                status_code=status.HTTP_400_BAD_REQUEST,
                detail=f"Guests ({res.guests}) cannot exceed table capacity ({payload.seats}).",
            )
        try:
            parse_date_strict(res.date)
            start_min = parse_time_to_minutes(res.startTime)
            end_min = parse_time_to_minutes(res.endTime)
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
        if not allow_past_reservation and is_slot_in_past(
            res.date, res.startTime, tz_offset_minutes
        ):
            raise HTTPException(
                status_code=status.HTTP_400_BAD_REQUEST,
                detail="Reservation cannot be in the past.",
            )
        if has_reservation_conflict(db, table_name, res.date, res.startTime, res.endTime):
            raise HTTPException(
                status_code=status.HTTP_409_CONFLICT,
                detail="This table already has a reservation during the selected time slot.",
            )
        final_status = "Reserved"

    table_data = {
        "name": table_name,
        "seats": payload.seats,
        "status": final_status,
        "location": payload.location.strip(),
        "createdAt": ts,
        "updatedAt": ts,
    }
    _, table_ref = db.collection(TABLES_COLLECTION).add(table_data)

    if payload.initialReservation is not None:
        res = payload.initialReservation
        res_data = {
            "tableId": table_ref.id,
            "tableName": table_name,
            "customerName": res.customerName.strip(),
            "guests": res.guests,
            "date": res.date,
            "startTime": res.startTime,
            "endTime": res.endTime,
            "status": "Reserved",
            "createdAt": ts,
            "updatedAt": ts,
        }
        db.collection(RESERVATIONS_COLLECTION).add(res_data)

    return _to_response(table_ref.id, table_data)


def _validate_status_transition(
    db: Any, table_name: str, current_status: str, new_status: str
) -> None:
    active_res = has_active_reservation(db, table_name)
    if new_status == "Reserved" and not active_res:
        raise HTTPException(
            status_code=status.HTTP_400_BAD_REQUEST,
            detail="Create a reservation before setting status to Reserved.",
        )
    if new_status == "Available" and active_res:
        raise HTTPException(
            status_code=status.HTTP_400_BAD_REQUEST,
            detail="Cancel active reservations before making this table Available.",
        )
    if current_status == "Occupied" and new_status == "Reserved":
        raise HTTPException(
            status_code=status.HTTP_400_BAD_REQUEST,
            detail="Release the occupied table before reserving it.",
        )


def update_table(db: Any, table_id: str, payload: TableUpdate) -> TableResponse:
    doc_ref = db.collection(TABLES_COLLECTION).document(table_id)
    snap = doc_ref.get()
    if not snap.exists:
        raise HTTPException(
            status_code=status.HTTP_404_NOT_FOUND,
            detail=f"Table '{table_id}' not found.",
        )

    existing = snap.to_dict() or {}
    old_name = str(existing.get("name", ""))
    current_status = str(existing.get("status", "Available"))
    updates: dict[str, Any] = {"updatedAt": now_ms()}

    new_name = old_name
    if payload.name is not None:
        candidate = payload.name.strip()
        conflict = find_table_by_name(db, candidate)
        if conflict is not None and conflict.id != table_id:
            raise HTTPException(
                status_code=status.HTTP_409_CONFLICT,
                detail=f"A table with the name '{candidate}' already exists.",
            )
        new_name = candidate
        updates["name"] = candidate

    if payload.seats is not None:
        updates["seats"] = payload.seats
    if payload.location is not None:
        updates["location"] = payload.location.strip()
    if payload.status is not None and payload.status != current_status:
        _validate_status_transition(db, old_name, current_status, payload.status)
        updates["status"] = payload.status

    doc_ref.update(updates)
    existing.update(updates)

    # Keep reservation tableName references in sync if table was renamed
    if new_name != old_name:
        for res_doc in db.collection(RESERVATIONS_COLLECTION).stream():
            res_data = res_doc.to_dict() or {}
            if str(res_data.get("tableName", "")).strip().lower() == old_name.strip().lower():
                db.collection(RESERVATIONS_COLLECTION).document(res_doc.id).update(
                    {"tableName": new_name, "tableId": table_id, "updatedAt": now_ms()}
                )

    return _to_response(table_id, existing)


def update_table_status(
    db: Any, table_id: str, payload: TableStatusUpdate
) -> TableResponse:
    doc_ref = db.collection(TABLES_COLLECTION).document(table_id)
    snap = doc_ref.get()
    if not snap.exists:
        raise HTTPException(
            status_code=status.HTTP_404_NOT_FOUND,
            detail=f"Table '{table_id}' not found.",
        )
    existing = snap.to_dict() or {}
    current_status = str(existing.get("status", "Available"))
    table_name = str(existing.get("name", ""))

    if payload.status != current_status:
        _validate_status_transition(db, table_name, current_status, payload.status)

    updates = {"status": payload.status, "updatedAt": now_ms()}
    doc_ref.update(updates)
    existing.update(updates)
    return _to_response(table_id, existing)


def delete_table(db: Any, table_id: str) -> dict[str, Any]:
    doc_ref = db.collection(TABLES_COLLECTION).document(table_id)
    snap = doc_ref.get()
    if not snap.exists:
        raise HTTPException(
            status_code=status.HTTP_404_NOT_FOUND,
            detail=f"Table '{table_id}' not found.",
        )
    table_name = str((snap.to_dict() or {}).get("name", ""))
    doc_ref.delete()

    # Cascade delete reservations for this table (matches ManageTablesActivity.confirmDelete)
    removed_reservations = 0
    for res_doc in db.collection(RESERVATIONS_COLLECTION).stream():
        res_data = res_doc.to_dict() or {}
        if (
            res_data.get("tableId") == table_id
            or str(res_data.get("tableName", "")).strip().lower() == table_name.strip().lower()
        ):
            db.collection(RESERVATIONS_COLLECTION).document(res_doc.id).delete()
            removed_reservations += 1

    return {
        "deleted": True,
        "id": table_id,
        "removedReservations": removed_reservations,
    }


def sync_table_status_from_reservations(db: Any, table_name: str) -> None:
    """Recalculate table status after reservation creation/cancellation (skip if Occupied)."""
    table = find_table_by_name(db, table_name)
    if table is None or table.status.lower() == "occupied":
        return
    new_status = "Reserved" if has_active_reservation(db, table.name) else "Available"
    if new_status != table.status:
        db.collection(TABLES_COLLECTION).document(table.id).update(
            {"status": new_status, "updatedAt": now_ms()}
        )
