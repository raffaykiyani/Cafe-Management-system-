"""Administrator-only AI Business Assistant router."""

from __future__ import annotations

from typing import Any

from fastapi import APIRouter, Depends
from pydantic import BaseModel, Field

from app.dependencies import StaffContext, require_administrator
from app.firebase_client import get_db
from app.services.ai_assistant.assistant_service import ask_business_assistant

router = APIRouter(prefix="/assistant", tags=["AI Business Assistant"])


class AssistantQuestionRequest(BaseModel):
    question: str = Field(..., min_length=1, max_length=500)


@router.post("/ask")
def ask_assistant(
    payload: AssistantQuestionRequest,
    db: Any = Depends(get_db),
    _: StaffContext = Depends(require_administrator),
) -> dict[str, Any]:
    return ask_business_assistant(db=db, question=payload.question)
