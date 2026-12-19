"""Coordinator service for the local AI Business Assistant."""

from __future__ import annotations

from typing import Any

from app.services.ai_assistant.business_analytics import gather_snapshot
from app.services.ai_assistant.intent_classifier import classify_intent
from app.services.ai_assistant.response_generator import generate_response


def ask_business_assistant(db: Any, question: str) -> dict[str, Any]:
    classified = classify_intent(question)
    snapshot = gather_snapshot(db)
    answer = generate_response(classified.intent, snapshot)
    return {
        "question": question,
        "intent": classified.intent,
        "confidence": classified.confidence,
        "answer": answer,
        "timezone": "Asia/Karachi",
    }
