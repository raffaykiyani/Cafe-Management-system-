
from fastapi import APIRouter, Depends

from app.core.dependencies import require_role
from app.services.dashboard_service import get_staff_dashboard_stats


router = APIRouter(
    prefix="/dashboard",
    tags=["Dashboard Analytics"]
)


@router.get("/staff")
def staff_dashboard(
    current_user: dict = Depends(
        require_role("staff", "administrator")
    )
):
    return get_staff_dashboard_stats()
