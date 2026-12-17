"""Authentication and JWT session schemas."""

from __future__ import annotations

from pydantic import BaseModel, Field


class RegisterRequest(BaseModel):
    name: str = Field(..., min_length=2, max_length=120)
    email: str = Field(..., min_length=5, max_length=180)
    password: str = Field(..., min_length=6, max_length=128)
    role: str = Field(default="Café Staff", min_length=2, max_length=80)


class LoginRequest(BaseModel):
    email: str = Field(..., min_length=3, max_length=180)
    password: str = Field(..., min_length=1, max_length=128)


class RefreshTokenRequest(BaseModel):
    refreshToken: str = Field(..., min_length=10)


class AuthUserResponse(BaseModel):
    uid: str
    name: str
    email: str
    role: str
    initial: str


class TokenResponse(BaseModel):
    accessToken: str
    refreshToken: str
    tokenType: str = "Bearer"
    expiresIn: int
    expiresAt: int
    user: AuthUserResponse


class AuthLogoutResponse(BaseModel):
    success: bool
    tokensRevoked: bool
    message: str
