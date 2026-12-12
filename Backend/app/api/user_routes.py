from app.core.dependencies import require_role
from fastapi import Depends
from app.core.dependencies import get_current_user
from fastapi import APIRouter, HTTPException
from pydantic import BaseModel, EmailStr, Field

from app.services.firestore_service import (
    create_document,
    get_document
)

from app.core.security import (
    hash_password,
    verify_password,
    create_access_token
)

from app.schemas.auth import UserLogin, TokenResponse


router = APIRouter(
    prefix="/users",
    tags=["Users"]
)


class UserRegistration(BaseModel):
    full_name: str = Field(..., min_length=2)
    email: EmailStr
    password: str = Field(..., min_length=8)
    phone: str | None = None


# STAFF REGISTRATION
@router.post("/register")
def register_user(user: UserRegistration):

    email = str(user.email).lower()

    try:
        existing_user = get_document("users", email)

        if existing_user:
            raise HTTPException(
                status_code=409,
                detail="User with this email already exists."
            )

        hashed_password = hash_password(user.password)

        user_data = {
            "full_name": user.full_name,
            "email": email,
            "password_hash": hashed_password,
            "role": "staff",
            "phone": user.phone,
            "is_active": True
        }

        user_id = create_document(
            collection_name="users",
            data=user_data,
            document_id=email
        )

        return {
            "message": "Staff account registered successfully.",
            "user_id": user_id
        }

    except HTTPException:
        raise

    except Exception:
        raise HTTPException(
            status_code=500,
            detail="Unable to register user."
        )


# STAFF LOGIN
@router.post("/login", response_model=TokenResponse)
def login_user(user: UserLogin):

    email = str(user.email).lower()

    try:
        existing_user = get_document("users", email)

        if not existing_user:
            raise HTTPException(
                status_code=401,
                detail="Invalid email or password."
            )

        if not existing_user.get("is_active", False):
            raise HTTPException(
                status_code=403,
                detail="Your account is inactive."
            )

        if not verify_password(
            user.password,
            existing_user.get("password_hash", "")
        ):
            raise HTTPException(
                status_code=401,
                detail="Invalid email or password."
            )

        access_token = create_access_token({
            "sub": email,
            "role": existing_user["role"]
        })

        return {
            "access_token": access_token,
            "token_type": "bearer",
            "user_id": email,
            "full_name": existing_user["full_name"],
            "role": existing_user["role"]
        }

    except HTTPException:
        raise

    except Exception:
        raise HTTPException(
            status_code=500,
            detail="Unable to process login."
        )
    # PROTECTED USER PROFILE
@router.get("/me")
def get_my_profile(
    current_user: dict = Depends(get_current_user)
):
    return {
        "user_id": current_user["id"],
        "full_name": current_user["full_name"],
        "email": current_user["email"],
        "role": current_user["role"],
        "is_active": current_user["is_active"]
    }
# STAFF-ONLY TEST ENDPOINT
@router.get("/staff-dashboard")
def staff_dashboard(
    current_user: dict = Depends(require_role("staff"))
):
    return {
        "message": "Welcome to Staff Dashboard.",
        "user": current_user["full_name"],
        "role": current_user["role"]
    }


# ADMINISTRATOR-ONLY TEST ENDPOINT
@router.get("/admin-dashboard")
def admin_dashboard(
    current_user: dict = Depends(require_role("administrator"))
):
    return {
        "message": "Welcome to Administrator Dashboard.",
        "user": current_user["full_name"],
        "role": current_user["role"]
    }

