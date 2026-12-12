
from fastapi import FastAPI

from app.api.user_routes import router as user_router
from app.api.menu_routes import router as menu_router
from app.api.table_routes import router as table_router
from app.api.reservation_routes import router as reservation_router
from app.api.order_routes import router as order_router
from app.api.dashboard_routes import router as dashboard_router

app = FastAPI(
    title="AI-Powered Cafe Management System",
    description="Backend API for managing cafe operations",
    version="1.0.0"
)


# Register API routers
app.include_router(user_router)
app.include_router(menu_router)
app.include_router(table_router)
app.include_router(reservation_router)
app.include_router(order_router)
app.include_router(dashboard_router)


@app.get("/")
def home():
    return {
        "message": "Welcome to AI-Powered Cafe Management System",
        "status": "Backend is running"
    }


@app.get("/health")
def health_check():
    return {
        "status": "healthy"
    }
