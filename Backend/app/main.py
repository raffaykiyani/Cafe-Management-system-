
from fastapi import FastAPI

# Create the FastAPI application
app = FastAPI(
    title="AI-Powered Cafe Management System",
    description="Backend API for managing cafe operations",
    version="1.0.0"
)

# Home route
@app.get("/")
def home():
    return {
        "message": "Welcome to AI-Powered Cafe Management System",
        "status": "Backend is running"
    }

# Health check route
@app.get("/health")
def health_check():
    return {
        "status": "healthy"
    }
