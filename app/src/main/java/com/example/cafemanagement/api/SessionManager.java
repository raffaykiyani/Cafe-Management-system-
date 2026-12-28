package com.example.cafemanagement.api;

import android.content.Context;
import android.content.SharedPreferences;
import android.util.Base64;

import com.google.firebase.auth.FirebaseAuth;

import org.json.JSONObject;

import java.nio.charset.StandardCharsets;

/**
 * Thread-safe JWT session store for Cafe House staff authentication.
 *
 * Manages access & refresh JWTs, decodes JWT {@code exp} claims locally,
 * supports persistent ("Keep me signed in") and ephemeral in-memory sessions,
 * and caches the active staff profile.
 */
public final class SessionManager {

    private static final String PREFS_NAME = "cafe_house_jwt_session";
    private static final String KEY_ACCESS_TOKEN = "access_token";
    private static final String KEY_REFRESH_TOKEN = "refresh_token";
    private static final String KEY_EXPIRES_AT = "expires_at_ms";
    private static final String KEY_UID = "staff_uid";
    private static final String KEY_NAME = "staff_name";
    private static final String KEY_EMAIL = "staff_email";
    private static final String KEY_ROLE = "staff_role";
    private static final String KEY_REMEMBER = "remember_me";

    // Refresh token proactively 60 seconds before expiry
    private static final long EXPIRY_BUFFER_MS = 60_000L;

    private static volatile SessionManager instance;

    private final SharedPreferences prefs;

    // Volatile in-memory mirror so ephemeral (non-remembered) sessions also work cleanly
    private volatile String accessToken;
    private volatile String refreshToken;
    private volatile long expiresAtMs;
    private volatile String uid;
    private volatile String name;
    private volatile String email;
    private volatile String role;
    private volatile boolean rememberMe;

    private SessionManager(Context context) {
        this.prefs = context.getApplicationContext()
                .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE);
        loadFromPrefs();
    }

    public static SessionManager getInstance(Context context) {
        if (instance == null) {
            synchronized (SessionManager.class) {
                if (instance == null) {
                    instance = new SessionManager(context);
                }
            }
        }
        return instance;
    }

    public static SessionManager getIfInitialized() {
        return instance;
    }

    private synchronized void loadFromPrefs() {
        this.rememberMe = prefs.getBoolean(KEY_REMEMBER, true);
        this.accessToken = prefs.getString(KEY_ACCESS_TOKEN, null);
        this.refreshToken = prefs.getString(KEY_REFRESH_TOKEN, null);
        this.expiresAtMs = prefs.getLong(KEY_EXPIRES_AT, 0L);
        this.uid = prefs.getString(KEY_UID, "");
        this.name = prefs.getString(KEY_NAME, "");
        this.email = prefs.getString(KEY_EMAIL, "");
        this.role = prefs.getString(KEY_ROLE, "");
    }

    public synchronized void saveSession(
            String accessToken,
            String refreshToken,
            long expiresAtMs,
            String uid,
            String name,
            String email,
            String role,
            boolean remember
    ) {
        long resolvedExpiry = expiresAtMs > 0 ? expiresAtMs : decodeJwtExpiryMs(accessToken);

        this.accessToken = accessToken;
        this.refreshToken = refreshToken;
        this.expiresAtMs = resolvedExpiry;
        this.uid = uid == null ? "" : uid;
        this.name = name == null ? "" : name;
        this.email = email == null ? "" : email;
        this.role = role == null ? "" : role;
        this.rememberMe = remember;

        if (remember) {
            prefs.edit()
                    .putString(KEY_ACCESS_TOKEN, this.accessToken)
                    .putString(KEY_REFRESH_TOKEN, this.refreshToken)
                    .putLong(KEY_EXPIRES_AT, this.expiresAtMs)
                    .putString(KEY_UID, this.uid)
                    .putString(KEY_NAME, this.name)
                    .putString(KEY_EMAIL, this.email)
                    .putString(KEY_ROLE, this.role)
                    .putBoolean(KEY_REMEMBER, true)
                    .apply();
        } else {
            prefs.edit().clear().apply();
        }
    }

    public synchronized void saveSessionFromResponse(JSONObject authJson, boolean remember) {
        if (authJson == null) return;
        String access = authJson.optString("accessToken", null);
        String refresh = authJson.optString("refreshToken", null);
        long expAt = authJson.optLong("expiresAt", 0L);
        JSONObject user = authJson.optJSONObject("user");

        String uId = user != null ? user.optString("uid", this.uid) : this.uid;
        String uName = user != null ? user.optString("name", this.name) : this.name;
        String uEmail = user != null ? user.optString("email", this.email) : this.email;
        String uRole = user != null ? user.optString("role", this.role) : this.role;

        saveSession(access, refresh, expAt, uId, uName, uEmail, uRole, remember);
    }

    public synchronized void updateTokensFromRefresh(JSONObject authJson) {
        saveSessionFromResponse(authJson, this.rememberMe);
    }

    public synchronized void updateProfileCache(String newName, String newRole) {
        if (newName != null && !newName.trim().isEmpty()) {
            this.name = newName.trim();
        }
        if (newRole != null && !newRole.trim().isEmpty()) {
            this.role = newRole.trim();
        }
        if (this.rememberMe) {
            prefs.edit()
                    .putString(KEY_NAME, this.name)
                    .putString(KEY_ROLE, this.role)
                    .apply();
        }
    }

    public synchronized void clearSession() {
        this.accessToken = null;
        this.refreshToken = null;
        this.expiresAtMs = 0L;
        this.uid = "";
        this.name = "";
        this.email = "";
        this.role = "";
        prefs.edit().clear().apply();
    }

    public String getAccessToken() {
        return accessToken;
    }

    public String getRefreshToken() {
        return refreshToken;
    }

    public String getUid() {
        return uid == null ? "" : uid;
    }

    public String getName() {
        return name == null ? "" : name;
    }

    public String getEmail() {
        return email == null ? "" : email;
    }

    public String getRole() {
        return role == null ? "" : role;
    }

    public boolean isAdmin() {
        return "Administrator".equalsIgnoreCase(getRole().trim());
    }

    public boolean canViewAllShiftLogs() {
        return hasValidOrRefreshableSession() && isAdmin();
    }

    public boolean canManageAnyShift() {
        return hasValidOrRefreshableSession() && isAdmin();
    }

    public boolean canManageLoyaltyCustomers() {
        return hasValidOrRefreshableSession();
    }

    public boolean canDeleteLoyaltyCustomer() {
        return hasValidOrRefreshableSession() && isAdmin();
    }

    public boolean isRememberMe() {
        return rememberMe;
    }

    public boolean hasSession() {
        return accessToken != null && !accessToken.trim().isEmpty();
    }

    public boolean hasRefreshToken() {
        return refreshToken != null && !refreshToken.trim().isEmpty();
    }

    public boolean isAccessTokenExpired() {
        if (!hasSession()) return true;
        if (!"firebase_session".equals(accessToken)) {
            return true;
        }
        return FirebaseAuth.getInstance().getCurrentUser() == null;
    }

    public boolean hasValidOrRefreshableSession() {
        if (!hasSession()) return false;
        return "firebase_session".equals(accessToken)
                && FirebaseAuth.getInstance().getCurrentUser() != null;
    }

    /**
     * Decode standard JWT payload {@code exp} claim (Unix seconds -> millis).
     */
    public static long decodeJwtExpiryMs(String jwt) {
        if (jwt == null) return 0L;
        try {
            String[] parts = jwt.split("\\.");
            if (parts.length < 2) return 0L;
            byte[] decoded = Base64.decode(
                    parts[1],
                    Base64.URL_SAFE | Base64.NO_WRAP | Base64.NO_PADDING
            );
            JSONObject payload = new JSONObject(new String(decoded, StandardCharsets.UTF_8));
            long expSec = payload.optLong("exp", 0L);
            return expSec > 0 ? expSec * 1000L : 0L;
        } catch (Exception ignored) {
            return 0L;
        }
    }
}
