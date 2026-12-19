"""Main FastAPI application for Cafe House Staff Management backend."""

from __future__ import annotations

import logging
from contextlib import asynccontextmanager

from fastapi import FastAPI
from fastapi.middleware.cors import CORSMiddleware

from app.api import assistant_routes
from app.config import get_settings
from app.firebase_client import firebase_manager
from app.routers import (
    auth,
    dashboard,
    inventory,
    menu,
    orders,
    reports,
    reservations,
    staff,
    tables,
)

logging.basicConfig(
    level=logging.INFO,
    format="%(asctime)s [%(levelname)s] %(name)s: %(message)s",
)


@asynccontextmanager
async def lifespan(_app: FastAPI):
    firebase_manager.initialize()
    yield


def create_app() -> FastAPI:
    settings = get_settings()

    application = FastAPI(
        title=settings.app_name,
        version=settings.app_version,
        description=(
            "Python (FastAPI) + Firebase (Cloud Firestore & Auth) backend "
            "powering the CafeManagement Android staff dashboard and management screens."
        ),
        lifespan=lifespan,
    )

    application.add_middleware(
        CORSMiddleware,
        allow_origins=settings.cors_origins,
        allow_credentials=True,
        allow_methods=["*"],
        allow_headers=["*"],
    )

    api_prefix = "/api/v1"
    application.include_router(auth.router, prefix=api_prefix)
    application.include_router(dashboard.router, prefix=api_prefix)
    application.include_router(orders.router, prefix=api_prefix)
    application.include_router(menu.router, prefix=api_prefix)
    application.include_router(inventory.router, prefix=api_prefix)
    application.include_router(tables.router, prefix=api_prefix)
    application.include_router(reservations.router, prefix=api_prefix)
    application.include_router(reports.router, prefix=api_prefix)
    application.include_router(staff.router, prefix=api_prefix)
    application.include_router(assistant_routes.router, prefix=api_prefix)

    @application.get("/health", tags=["Health"])
    def health_check() -> dict[str, str | bool]:
        return {
            "status": "ok",
            "service": settings.app_name,
            "version": settings.app_version,
            "firebaseProjectId": settings.firebase_project_id,
            "storageMode": firebase_manager.mode,
            "requireAuth": settings.require_auth,
        }

    return application


app = create_app()


if __name__ == "__main__":
    import uvicorn

    cfg = get_settings()
    uvicorn.run("app.main:app", host=cfg.host, port=cfg.port, reload=True)
