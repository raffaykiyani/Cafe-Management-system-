"""Firestore + Firebase Auth service for StaffProfileActivity."""

from __future__ import annotations

from typing import Any

from fastapi import HTTPException, status

from app.dependencies import StaffContext
from app.firebase_client import firebase_manager
from app.schemas.staff import LogoutResponse, StaffProfileResponse, StaffProfileUpdate
from app.services.time_utils import now_ms

COLLECTION = "staff"


def _initial_for(name: str) -> str:
    cleaned = name.strip()
    return cleaned[0].upper() if cleaned else "S"


def get_or_create_profile(db: Any, staff: StaffContext) -> StaffProfileResponse:
    doc_ref = db.collection(COLLECTION).document(staff.uid)
    snap = doc_ref.get()

    if not snap.exists:
        ts = now_ms()
        doc_data = {
            "uid": staff.uid,
            "name": staff.name,
            "email": staff.email,
            "role": staff.role,
            "phone": "",
            "shift": "Morning",
            "createdAt": ts,
            "updatedAt": ts,
        }
        doc_ref.set(doc_data)
    else:
        doc_data = snap.to_dict() or {}

    name = str(doc_data.get("name") or staff.name)
    email = str(doc_data.get("email") or staff.email)
    role = str(doc_data.get("role") or staff.role)

    return StaffProfileResponse(
        uid=staff.uid,
        name=name,
        email=email,
        role=role,
        phone=str(doc_data.get("phone", "")),
        shift=str(doc_data.get("shift", "Morning")),
        initial=_initial_for(name),
        authenticated=staff.authenticated,
        updatedAt=int(doc_data.get("updatedAt") or now_ms()),
    )


def update_profile(
    db: Any, staff: StaffContext, payload: StaffProfileUpdate
) -> StaffProfileResponse:
    current = get_or_create_profile(db, staff)
    updates: dict[str, Any] = {"updatedAt": now_ms()}

    if payload.name is not None:
        updates["name"] = payload.name.strip()
    if payload.role is not None:
        requested_role = payload.role.strip()
        if (
            requested_role.lower() != current.role.strip().lower()
            and staff.role.strip().lower() != "administrator"
        ):
            raise HTTPException(
                status_code=status.HTTP_403_FORBIDDEN,
                detail="Staff members cannot change their own role.",
            )
        updates["role"] = requested_role
    if payload.phone is not None:
        updates["phone"] = payload.phone.strip()
    if payload.shift is not None:
        updates["shift"] = payload.shift.strip()

    db.collection(COLLECTION).document(staff.uid).set(updates, merge=True)

    name = str(updates.get("name", current.name))
    return StaffProfileResponse(
        uid=staff.uid,
        name=name,
        email=current.email,
        role=str(updates.get("role", current.role)),
        phone=str(updates.get("phone", current.phone)),
        shift=str(updates.get("shift", current.shift)),
        initial=_initial_for(name),
        authenticated=staff.authenticated,
        updatedAt=int(updates["updatedAt"]),
    )


def logout_staff(staff: StaffContext) -> LogoutResponse:
    revoked = False
    if staff.authenticated and firebase_manager.is_firebase_active:
        revoked = firebase_manager.revoke_refresh_tokens(staff.uid)
    return LogoutResponse(
        success=True,
        tokensRevoked=revoked,
        message=(
            "Firebase session revoked successfully."
            if revoked
            else "Signed out locally."
        ),
    )
