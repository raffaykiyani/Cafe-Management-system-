package com.example.cafemanagement.ai;

/**
 * Role scope for Cafe House AI Assistant RBAC enforcement.
 */
public enum UserRole {
    ADMIN,
    STAFF;

    public static UserRole fromRoleString(String role) {
        if (role != null && "Administrator".equalsIgnoreCase(role.trim())) {
            return ADMIN;
        }
        return STAFF;
    }
}
