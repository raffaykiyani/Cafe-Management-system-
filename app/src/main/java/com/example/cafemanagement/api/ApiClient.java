package com.example.cafemanagement.api;

import android.content.Context;
import android.os.Build;
import android.os.Handler;
import android.os.Looper;

import com.example.cafemanagement.InventoryData;
import com.example.cafemanagement.OrderData;
import com.example.cafemanagement.TableData;
import com.google.android.gms.tasks.Tasks;
import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.auth.FirebaseUser;
import com.google.firebase.auth.GetTokenResult;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.io.BufferedReader;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.TimeZone;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;

/**
 * Lightweight HTTP + JSON client connecting all CafeManagement Android screens
 * to the Python (FastAPI) + Firebase backend.
 */
public final class ApiClient {

    /**
     * Emulator uses 10.0.2.2; physical device tries USB adb-reverse (127.0.0.1)
     * and automatically falls back to the PC's hotspot/LAN IP (192.168.137.1).
     */
    private static final String EMULATOR_BASE_URL = "http://10.0.2.2:8000/api/v1";
    private static final String USB_LOCALHOST_BASE_URL = "http://127.0.0.1:8000/api/v1";
    private static final String DEVICE_LAN_BASE_URL = "http://192.168.137.1:8000/api/v1";

    public static volatile String BASE_URL = isEmulator()
            ? EMULATOR_BASE_URL
            : USB_LOCALHOST_BASE_URL;

    private static boolean isEmulator() {
        String fingerprint = Build.FINGERPRINT != null ? Build.FINGERPRINT : "";
        String model = Build.MODEL != null ? Build.MODEL : "";
        String product = Build.PRODUCT != null ? Build.PRODUCT : "";
        String manufacturer = Build.MANUFACTURER != null ? Build.MANUFACTURER : "";
        return fingerprint.startsWith("generic")
                || fingerprint.startsWith("unknown")
                || model.contains("google_sdk")
                || model.contains("Emulator")
                || model.contains("Android SDK built for x86")
                || manufacturer.contains("Genymotion")
                || product.contains("sdk")
                || product.contains("emulator");
    }

    private static final int CONNECT_TIMEOUT_MS = 10000;
    private static final int READ_TIMEOUT_MS = 30000;

    private static final ExecutorService EXECUTOR = Executors.newFixedThreadPool(4);
    private static final Handler MAIN_HANDLER = new Handler(Looper.getMainLooper());

    public interface Callback<T> {
        void onSuccess(T result);

        void onError(String message);
    }

    private ApiClient() {}

    public static void init(Context context) {
        if (context != null) {
            SessionManager.getInstance(context);
        }
    }

    public static int getTzOffsetMinutes() {
        return TimeZone.getDefault().getOffset(System.currentTimeMillis()) / 60000;
    }

    // -------------------------------------------------------------------------
    // Core HTTP helper with JWT Bearer injection + automatic 401 refresh retry
    // -------------------------------------------------------------------------

    private static String resolveBearerToken() {
        SessionManager session = SessionManager.getIfInitialized();
        if (session != null && session.hasSession()) {
            if (session.isAccessTokenExpired() && session.hasRefreshToken()) {
                refreshTokenBlocking(session);
            }
            String jwt = session.getAccessToken();
            if (jwt != null && !jwt.isEmpty()) {
                return jwt;
            }
        }
        return fetchFirebaseIdToken();
    }

    private static synchronized boolean refreshTokenBlocking(SessionManager session) {
        if (session == null || !session.hasRefreshToken()) return false;
        HttpURLConnection conn = null;
        try {
            URL url = new URL(BASE_URL + "/auth/refresh");
            conn = (HttpURLConnection) url.openConnection();
            conn.setConnectTimeout(CONNECT_TIMEOUT_MS);
            conn.setReadTimeout(READ_TIMEOUT_MS);
            conn.setRequestMethod("POST");
            conn.setDoOutput(true);
            conn.setRequestProperty("Accept", "application/json");
            conn.setRequestProperty("Content-Type", "application/json; charset=UTF-8");

            JSONObject body = new JSONObject();
            body.put("refreshToken", session.getRefreshToken());
            byte[] payloadBytes = body.toString().getBytes(StandardCharsets.UTF_8);
            try (OutputStream os = conn.getOutputStream()) {
                os.write(payloadBytes);
                os.flush();
            }

            int code = conn.getResponseCode();
            if (code >= 200 && code < 300) {
                String raw = readAll(conn.getInputStream());
                JSONObject json = new JSONObject(raw);
                session.updateTokensFromRefresh(json);
                return true;
            }
        } catch (Exception ignored) {
        } finally {
            if (conn != null) conn.disconnect();
        }
        return false;
    }

    private static String fetchFirebaseIdToken() {
        try {
            FirebaseUser user = FirebaseAuth.getInstance().getCurrentUser();
            if (user == null) {
                return null;
            }
            GetTokenResult tokenResult = Tasks.await(
                    user.getIdToken(false), 3, TimeUnit.SECONDS
            );
            return tokenResult != null ? tokenResult.getToken() : null;
        } catch (Exception ignored) {
            return null;
        }
    }

    private static void requestJson(
            String method,
            String path,
            JSONObject body,
            Callback<JSONObject> callback
    ) {
        requestJsonInternal(method, path, body, true, callback);
    }

    private static void requestJsonInternal(
            String method,
            String path,
            JSONObject body,
            boolean attachAuth,
            Callback<JSONObject> callback
    ) {
        EXECUTOR.execute(() -> {
            HttpResult res = executeHttp(method, path, body, attachAuth);

            // On a physical device, if USB adb-reverse (127.0.0.1) is unavailable,
            // seamlessly fall back to the PC's LAN/hotspot IP (and vice versa).
            if (!res.success && res.code == -1 && !isEmulator()) {
                String alternate = USB_LOCALHOST_BASE_URL.equals(BASE_URL)
                        ? DEVICE_LAN_BASE_URL
                        : USB_LOCALHOST_BASE_URL;
                BASE_URL = alternate;
                res = executeHttp(method, path, body, attachAuth);
            }

            // Transparent JWT refresh + single retry on 401 Unauthorized
            if (attachAuth && res.code == 401) {
                SessionManager session = SessionManager.getIfInitialized();
                if (session != null && session.hasRefreshToken()
                        && refreshTokenBlocking(session)) {
                    res = executeHttp(method, path, body, true);
                }
            }

            final HttpResult finalRes = res;
            if (finalRes.success) {
                MAIN_HANDLER.post(() -> {
                    if (callback != null) callback.onSuccess(finalRes.json);
                });
            } else {
                MAIN_HANDLER.post(() -> {
                    if (callback != null) callback.onError(finalRes.errorMessage);
                });
            }
        });
    }

    private static final class HttpResult {
        final boolean success;
        final int code;
        final JSONObject json;
        final String errorMessage;

        HttpResult(boolean success, int code, JSONObject json, String errorMessage) {
            this.success = success;
            this.code = code;
            this.json = json;
            this.errorMessage = errorMessage;
        }
    }

    private static HttpResult executeHttp(
            String method,
            String path,
            JSONObject body,
            boolean attachAuth
    ) {
        HttpURLConnection conn = null;
        try {
            URL url = new URL(BASE_URL + path);
            conn = (HttpURLConnection) url.openConnection();
            conn.setConnectTimeout(CONNECT_TIMEOUT_MS);
            conn.setReadTimeout(READ_TIMEOUT_MS);
            conn.setRequestProperty("Accept", "application/json");

            if (attachAuth) {
                String token = resolveBearerToken();
                if (token != null && !token.isEmpty()) {
                    conn.setRequestProperty("Authorization", "Bearer " + token);
                }
            }

            if ("PATCH".equalsIgnoreCase(method)) {
                conn.setRequestMethod("PATCH");
            } else {
                conn.setRequestMethod(method);
            }

            if (body != null) {
                conn.setDoOutput(true);
                conn.setRequestProperty("Content-Type", "application/json; charset=UTF-8");
                byte[] payloadBytes = body.toString().getBytes(StandardCharsets.UTF_8);
                try (OutputStream os = conn.getOutputStream()) {
                    os.write(payloadBytes);
                    os.flush();
                }
            }

            int code = conn.getResponseCode();
            InputStream stream = (code >= 200 && code < 300)
                    ? conn.getInputStream()
                    : conn.getErrorStream();

            String raw = readAll(stream);
            if (code >= 200 && code < 300) {
                JSONObject json = raw.isEmpty() ? new JSONObject() : new JSONObject(raw);
                return new HttpResult(true, code, json, null);
            } else {
                String errMsg = extractErrorMessage(raw, "Request failed (HTTP " + code + ")");
                return new HttpResult(false, code, null, errMsg);
            }
        } catch (Exception e) {
            String msg = e.getMessage() != null ? e.getMessage() : "Unable to reach backend";
            return new HttpResult(false, -1, null, msg);
        } finally {
            if (conn != null) {
                conn.disconnect();
            }
        }
    }

    private static String readAll(InputStream stream) throws Exception {
        if (stream == null) return "";
        StringBuilder sb = new StringBuilder();
        try (BufferedReader reader = new BufferedReader(
                new InputStreamReader(stream, StandardCharsets.UTF_8))) {
            String line;
            while ((line = reader.readLine()) != null) {
                sb.append(line);
            }
        }
        return sb.toString();
    }

    private static String extractErrorMessage(String raw, String fallback) {
        if (raw == null || raw.trim().isEmpty()) return fallback;
        try {
            JSONObject obj = new JSONObject(raw);
            if (obj.has("detail")) {
                return obj.optString("detail", fallback);
            }
            if (obj.has("message")) {
                return obj.optString("message", fallback);
            }
        } catch (Exception ignored) {
        }
        return fallback;
    }

    private static String encode(String value) {
        try {
            return URLEncoder.encode(value == null ? "" : value, "UTF-8");
        } catch (Exception e) {
            return "";
        }
    }

    // -------------------------------------------------------------------------
    // Parsers that keep local OrderData / TableData / InventoryData in sync
    // -------------------------------------------------------------------------

    public static OrderData.CafeOrder parseOrder(JSONObject obj) {
        String tableName = obj.optString("tableName", "");
        Map<String, Integer> items = new LinkedHashMap<>();
        JSONObject itemsJson = obj.optJSONObject("items");
        if (itemsJson != null) {
            Iterator<String> keys = itemsJson.keys();
            while (keys.hasNext()) {
                String k = keys.next();
                items.put(k, itemsJson.optInt(k, 0));
            }
        }

        Map<String, Integer> itemPrices = new LinkedHashMap<>();
        JSONObject pricesJson = obj.optJSONObject("itemPrices");
        if (pricesJson != null) {
            Iterator<String> keys = pricesJson.keys();
            while (keys.hasNext()) {
                String k = keys.next();
                itemPrices.put(k, (int) Math.round(pricesJson.optDouble(k, 0)));
            }
        }

        double total = obj.optDouble("total", 0);
        OrderData.CafeOrder order = new OrderData.CafeOrder(tableName, items, total, itemPrices);
        order.id = obj.optString("id", null);
        order.orderNumber = obj.optInt("orderNumber", 0);
        order.status = obj.optString("status", OrderData.PENDING);
        order.createdAt = obj.optLong("createdAt", System.currentTimeMillis());
        order.paymentStatus = obj.optString("paymentStatus", OrderData.UNPAID);
        order.paymentMethod = obj.optString("paymentMethod", "");
        order.paidAt = obj.optLong("paidAt", 0);
        return order;
    }

    public static TableData.CafeTable parseTable(JSONObject obj) {
        TableData.CafeTable table = new TableData.CafeTable(
                obj.optString("name", ""),
                obj.optInt("seats", 4),
                obj.optString("status", "Available"),
                obj.optString("location", "Indoor")
        );
        table.id = obj.optString("id", null);
        return table;
    }

    public static TableData.Reservation parseReservation(JSONObject obj) {
        TableData.Reservation res = new TableData.Reservation(
                obj.optString("tableName", ""),
                obj.optString("customerName", ""),
                obj.optInt("guests", 1),
                obj.optString("date", ""),
                obj.optString("startTime", ""),
                obj.optString("endTime", "")
        );
        res.id = obj.optString("id", null);
        res.tableId = obj.optString("tableId", null);
        res.status = obj.optString("status", "Reserved");
        return res;
    }

    public static InventoryData.InventoryItem parseInventoryItem(JSONObject obj) {
        InventoryData.InventoryItem item = new InventoryData.InventoryItem(
                obj.optString("name", ""),
                obj.optDouble("quantity", 0),
                obj.optString("unit", "pieces"),
                obj.optDouble("price", 0),
                obj.optDouble("minimumStock", 0)
        );
        item.id = obj.optString("id", null);
        item.description = obj.optString("description", "");
        item.imageUrl = obj.optString("imageUrl", "");
        return item;
    }

    // -------------------------------------------------------------------------
    // Staff Dashboard
    // -------------------------------------------------------------------------

    public static void fetchDashboard(Callback<JSONObject> callback) {
        requestJson("GET", "/dashboard?tz_offset_minutes=" + getTzOffsetMinutes(), null, callback);
    }

    // -------------------------------------------------------------------------
    // Orders
    // -------------------------------------------------------------------------

    public static void syncAllOrders(Callback<List<OrderData.CafeOrder>> callback) {
        String path = "/orders?scope=all&include_cancelled=true&tz_offset_minutes="
                + getTzOffsetMinutes();
        requestJson("GET", path, null, new Callback<JSONObject>() {
            @Override
            public void onSuccess(JSONObject result) {
                JSONArray arr = result.optJSONArray("orders");
                List<OrderData.CafeOrder> parsed = new ArrayList<>();
                if (arr != null) {
                    // API returns newest-first; store oldest-first to match OrderData.orders ordering
                    for (int i = arr.length() - 1; i >= 0; i--) {
                        JSONObject o = arr.optJSONObject(i);
                        if (o != null) parsed.add(parseOrder(o));
                    }
                }
                OrderData.orders.clear();
                OrderData.orders.addAll(parsed);
                if (callback != null) callback.onSuccess(parsed);
            }

            @Override
            public void onError(String message) {
                if (callback != null) callback.onError(message);
            }
        });
    }

    public static void createOrder(
            String tableName,
            Map<String, Integer> items,
            Map<String, Integer> itemPrices,
            double total,
            Callback<OrderData.CafeOrder> callback
    ) {
        try {
            JSONObject body = new JSONObject();
            body.put("tableName", tableName);

            JSONObject itemsObj = new JSONObject();
            for (Map.Entry<String, Integer> entry : items.entrySet()) {
                itemsObj.put(entry.getKey(), entry.getValue());
            }
            body.put("items", itemsObj);

            JSONObject pricesObj = new JSONObject();
            for (Map.Entry<String, Integer> entry : itemPrices.entrySet()) {
                pricesObj.put(entry.getKey(), entry.getValue());
            }
            body.put("itemPrices", pricesObj);
            body.put("total", total);

            requestJson("POST", "/orders", body, new Callback<JSONObject>() {
                @Override
                public void onSuccess(JSONObject result) {
                    OrderData.CafeOrder order = parseOrder(result);
                    OrderData.orders.add(order);
                    if (callback != null) callback.onSuccess(order);
                }

                @Override
                public void onError(String message) {
                    if (callback != null) callback.onError(message);
                }
            });
        } catch (JSONException e) {
            if (callback != null) callback.onError(e.getMessage());
        }
    }

    public static void updateOrderStatus(
            String orderId,
            String newStatus,
            Callback<JSONObject> callback
    ) {
        if (orderId == null || orderId.isEmpty()) {
            if (callback != null) callback.onError("Missing order id");
            return;
        }
        try {
            JSONObject body = new JSONObject();
            body.put("status", newStatus);
            requestJson("PATCH", "/orders/" + encode(orderId) + "/status", body, callback);
        } catch (JSONException e) {
            if (callback != null) callback.onError(e.getMessage());
        }
    }

    public static void recordOrderPayment(
            String orderId,
            String paymentMethod,
            Callback<JSONObject> callback
    ) {
        if (orderId == null || orderId.isEmpty()) {
            if (callback != null) callback.onError("Missing order id");
            return;
        }
        try {
            JSONObject body = new JSONObject();
            body.put("paymentMethod", paymentMethod);
            requestJson("POST", "/orders/" + encode(orderId) + "/payment", body, callback);
        } catch (JSONException e) {
            if (callback != null) callback.onError(e.getMessage());
        }
    }

    // -------------------------------------------------------------------------
    // Menu
    // -------------------------------------------------------------------------

    public static void fetchMenu(Callback<JSONArray> callback) {
        requestJson("GET", "/menu", null, new Callback<JSONObject>() {
            @Override
            public void onSuccess(JSONObject result) {
                JSONArray items = result.optJSONArray("items");
                if (callback != null) callback.onSuccess(items != null ? items : new JSONArray());
            }

            @Override
            public void onError(String message) {
                if (callback != null) callback.onError(message);
            }
        });
    }

    public static void initializeMenu(Callback<JSONArray> callback) {
        requestJson("POST", "/menu/initialize", new JSONObject(), new Callback<JSONObject>() {
            @Override
            public void onSuccess(JSONObject result) {
                JSONArray items = result.optJSONArray("items");
                if (callback != null) callback.onSuccess(items != null ? items : new JSONArray());
            }

            @Override
            public void onError(String message) {
                if (callback != null) callback.onError(message);
            }
        });
    }

    public static void createMenuItem(
            String name,
            String description,
            double price,
            String category,
            String imageUrl,
            Callback<JSONObject> callback
    ) {
        try {
            JSONObject body = new JSONObject();
            body.put("name", name);
            body.put("description", description);
            body.put("price", price);
            body.put("category", category);
            body.put("imageUrl", imageUrl == null ? "" : imageUrl);
            requestJson("POST", "/menu", body, callback);
        } catch (JSONException e) {
            if (callback != null) callback.onError(e.getMessage());
        }
    }

    public static void updateMenuItem(
            String itemId,
            String name,
            String description,
            double price,
            Callback<JSONObject> callback
    ) {
        if (itemId == null || itemId.isEmpty()) return;
        try {
            JSONObject body = new JSONObject();
            body.put("name", name);
            body.put("description", description);
            body.put("price", price);
            requestJson("PUT", "/menu/" + encode(itemId), body, callback);
        } catch (JSONException e) {
            if (callback != null) callback.onError(e.getMessage());
        }
    }

    public static void deleteMenuItem(String itemId, Callback<JSONObject> callback) {
        if (itemId == null || itemId.isEmpty()) return;
        requestJson("DELETE", "/menu/" + encode(itemId), null, callback);
    }

    // -------------------------------------------------------------------------
    // Inventory
    // -------------------------------------------------------------------------

    public static void syncInventory(Callback<List<InventoryData.InventoryItem>> callback) {
        requestJson("GET", "/inventory", null, new Callback<JSONObject>() {
            @Override
            public void onSuccess(JSONObject result) {
                JSONArray arr = result.optJSONArray("items");
                List<InventoryData.InventoryItem> parsed = new ArrayList<>();
                if (arr != null) {
                    for (int i = 0; i < arr.length(); i++) {
                        JSONObject o = arr.optJSONObject(i);
                        if (o != null) parsed.add(parseInventoryItem(o));
                    }
                }
                InventoryData.items.clear();
                InventoryData.items.addAll(parsed);
                if (callback != null) callback.onSuccess(parsed);
            }

            @Override
            public void onError(String message) {
                if (callback != null) callback.onError(message);
            }
        });
    }

    public static void createInventoryItem(
            String name,
            String description,
            double quantity,
            String unit,
            double price,
            double minimumStock,
            String imageUrl,
            Callback<InventoryData.InventoryItem> callback
    ) {
        try {
            JSONObject body = new JSONObject();
            body.put("name", name);
            body.put("description", description == null ? "" : description);
            body.put("quantity", quantity);
            body.put("unit", unit);
            body.put("price", price);
            body.put("minimumStock", minimumStock);
            body.put("imageUrl", imageUrl == null ? "" : imageUrl);
            requestJson("POST", "/inventory", body, new Callback<JSONObject>() {
                @Override
                public void onSuccess(JSONObject result) {
                    InventoryData.InventoryItem item = parseInventoryItem(result);
                    if (callback != null) callback.onSuccess(item);
                }

                @Override
                public void onError(String message) {
                    if (callback != null) callback.onError(message);
                }
            });
        } catch (JSONException e) {
            if (callback != null) callback.onError(e.getMessage());
        }
    }

    public static void updateInventoryItem(
            InventoryData.InventoryItem item,
            Callback<JSONObject> callback
    ) {
        if (item == null || item.id == null || item.id.isEmpty()) return;
        try {
            JSONObject body = new JSONObject();
            body.put("name", item.name);
            body.put("quantity", item.quantity);
            body.put("unit", item.unit);
            body.put("price", item.price);
            body.put("minimumStock", item.minimumStock);
            requestJson("PUT", "/inventory/" + encode(item.id), body, callback);
        } catch (JSONException e) {
            if (callback != null) callback.onError(e.getMessage());
        }
    }

    public static void deleteInventoryItem(String itemId, Callback<JSONObject> callback) {
        if (itemId == null || itemId.isEmpty()) return;
        requestJson("DELETE", "/inventory/" + encode(itemId), null, callback);
    }

    // -------------------------------------------------------------------------
    // Tables & Reservations
    // -------------------------------------------------------------------------

    public static void syncTables(Callback<List<TableData.CafeTable>> callback) {
        requestJson("GET", "/tables", null, new Callback<JSONObject>() {
            @Override
            public void onSuccess(JSONObject result) {
                JSONArray arr = result.optJSONArray("tables");
                List<TableData.CafeTable> parsed = new ArrayList<>();
                if (arr != null) {
                    for (int i = 0; i < arr.length(); i++) {
                        JSONObject o = arr.optJSONObject(i);
                        if (o != null) parsed.add(parseTable(o));
                    }
                }
                TableData.tables.clear();
                TableData.tables.addAll(parsed);
                if (callback != null) callback.onSuccess(parsed);
            }

            @Override
            public void onError(String message) {
                if (callback != null) callback.onError(message);
            }
        });
    }

    public static void syncReservations(Callback<List<TableData.Reservation>> callback) {
        requestJson("GET", "/reservations", null, new Callback<JSONObject>() {
            @Override
            public void onSuccess(JSONObject result) {
                JSONArray arr = result.optJSONArray("reservations");
                List<TableData.Reservation> parsed = new ArrayList<>();
                if (arr != null) {
                    for (int i = arr.length() - 1; i >= 0; i--) {
                        JSONObject o = arr.optJSONObject(i);
                        if (o != null) parsed.add(parseReservation(o));
                    }
                }
                TableData.reservations.clear();
                TableData.reservations.addAll(parsed);
                if (callback != null) callback.onSuccess(parsed);
            }

            @Override
            public void onError(String message) {
                if (callback != null) callback.onError(message);
            }
        });
    }

    public static void createTable(
            String name,
            int seats,
            String location,
            TableData.Reservation initialReservation,
            Callback<TableData.CafeTable> callback
    ) {
        try {
            JSONObject body = new JSONObject();
            body.put("name", name);
            body.put("seats", seats);
            body.put("location", location);
            if (initialReservation != null) {
                JSONObject resObj = new JSONObject();
                resObj.put("customerName", initialReservation.customerName);
                resObj.put("guests", initialReservation.guests);
                resObj.put("date", initialReservation.date);
                resObj.put("startTime", initialReservation.startTime);
                resObj.put("endTime", initialReservation.endTime);
                body.put("initialReservation", resObj);
            }
            requestJson(
                    "POST",
                    "/tables?tz_offset_minutes=" + getTzOffsetMinutes(),
                    body,
                    new Callback<JSONObject>() {
                        @Override
                        public void onSuccess(JSONObject result) {
                            if (callback != null) callback.onSuccess(parseTable(result));
                        }

                        @Override
                        public void onError(String message) {
                            if (callback != null) callback.onError(message);
                        }
                    }
            );
        } catch (JSONException e) {
            if (callback != null) callback.onError(e.getMessage());
        }
    }

    public static void updateTable(TableData.CafeTable table, Callback<JSONObject> callback) {
        if (table == null || table.id == null || table.id.isEmpty()) return;
        try {
            JSONObject body = new JSONObject();
            body.put("name", table.name);
            body.put("seats", table.seats);
            body.put("status", table.status);
            body.put("location", table.location);
            requestJson("PUT", "/tables/" + encode(table.id), body, callback);
        } catch (JSONException e) {
            if (callback != null) callback.onError(e.getMessage());
        }
    }

    public static void updateTableStatus(
            String tableId, String newStatus, Callback<JSONObject> callback
    ) {
        if (tableId == null || tableId.isEmpty()) return;
        try {
            JSONObject body = new JSONObject();
            body.put("status", newStatus);
            requestJson("PATCH", "/tables/" + encode(tableId) + "/status", body, callback);
        } catch (JSONException e) {
            if (callback != null) callback.onError(e.getMessage());
        }
    }

    public static void deleteTable(String tableId, Callback<JSONObject> callback) {
        if (tableId == null || tableId.isEmpty()) return;
        requestJson("DELETE", "/tables/" + encode(tableId), null, callback);
    }

    public static void createReservation(
            TableData.Reservation reservation,
            Callback<TableData.Reservation> callback
    ) {
        try {
            JSONObject body = new JSONObject();
            body.put("tableName", reservation.tableName);
            body.put("customerName", reservation.customerName);
            body.put("guests", reservation.guests);
            body.put("date", reservation.date);
            body.put("startTime", reservation.startTime);
            body.put("endTime", reservation.endTime);
            requestJson(
                    "POST",
                    "/reservations?tz_offset_minutes=" + getTzOffsetMinutes(),
                    body,
                    new Callback<JSONObject>() {
                        @Override
                        public void onSuccess(JSONObject result) {
                            if (callback != null) callback.onSuccess(parseReservation(result));
                        }

                        @Override
                        public void onError(String message) {
                            if (callback != null) callback.onError(message);
                        }
                    }
            );
        } catch (JSONException e) {
            if (callback != null) callback.onError(e.getMessage());
        }
    }

    public static void updateReservation(
            TableData.Reservation reservation,
            Callback<JSONObject> callback
    ) {
        if (reservation == null || reservation.id == null || reservation.id.isEmpty()) return;
        try {
            JSONObject body = new JSONObject();
            body.put("customerName", reservation.customerName);
            body.put("guests", reservation.guests);
            body.put("date", reservation.date);
            body.put("startTime", reservation.startTime);
            body.put("endTime", reservation.endTime);
            requestJson("PUT", "/reservations/" + encode(reservation.id), body, callback);
        } catch (JSONException e) {
            if (callback != null) callback.onError(e.getMessage());
        }
    }

    public static void cancelReservation(String reservationId, Callback<JSONObject> callback) {
        if (reservationId == null || reservationId.isEmpty()) return;
        requestJson("POST", "/reservations/" + encode(reservationId) + "/cancel",
                new JSONObject(), callback);
    }

    // -------------------------------------------------------------------------
    // Reports & AI Summary
    // -------------------------------------------------------------------------

    public static void fetchReport(String period, Callback<JSONObject> callback) {
        String path = "/reports?period=" + encode(period)
                + "&tz_offset_minutes=" + getTzOffsetMinutes();
        requestJson("GET", path, null, callback);
    }

    public static void generateAiReportSummary(String period, Callback<JSONObject> callback) {
        try {
            JSONObject body = new JSONObject();
            body.put("period", period);
            body.put("tzOffsetMinutes", getTzOffsetMinutes());
            requestJson("POST", "/reports/ai-summary", body, callback);
        } catch (JSONException e) {
            if (callback != null) callback.onError(e.getMessage());
        }
    }

    // -------------------------------------------------------------------------
    // Authentication & JWT Sessions
    // -------------------------------------------------------------------------

    public static void login(
            String email,
            String password,
            Callback<JSONObject> callback
    ) {
        try {
            JSONObject body = new JSONObject();
            body.put("email", email);
            body.put("password", password);
            requestJsonInternal("POST", "/auth/login", body, false, callback);
        } catch (JSONException e) {
            if (callback != null) callback.onError(e.getMessage());
        }
    }

    public static void register(
            String name,
            String email,
            String password,
            String role,
            Callback<JSONObject> callback
    ) {
        try {
            JSONObject body = new JSONObject();
            body.put("name", name);
            body.put("email", email);
            body.put("password", password);
            body.put("role", role);
            requestJsonInternal("POST", "/auth/register", body, false, callback);
        } catch (JSONException e) {
            if (callback != null) callback.onError(e.getMessage());
        }
    }

    public static void refreshSession(
            String refreshToken,
            Callback<JSONObject> callback
    ) {
        try {
            JSONObject body = new JSONObject();
            body.put("refreshToken", refreshToken);
            requestJsonInternal("POST", "/auth/refresh", body, false, callback);
        } catch (JSONException e) {
            if (callback != null) callback.onError(e.getMessage());
        }
    }

    public static void verifySession(Callback<JSONObject> callback) {
        requestJson("GET", "/auth/me", null, callback);
    }

    // -------------------------------------------------------------------------
    // Staff Profile & Auth
    // -------------------------------------------------------------------------

    public static void fetchStaffProfile(Callback<JSONObject> callback) {
        requestJson("GET", "/staff/profile", null, callback);
    }

    public static void updateStaffProfile(
            String name, String role, Callback<JSONObject> callback
    ) {
        try {
            JSONObject body = new JSONObject();
            body.put("name", name);
            body.put("role", role);
            requestJson("PUT", "/staff/profile", body, callback);
        } catch (JSONException e) {
            if (callback != null) callback.onError(e.getMessage());
        }
    }

    public static void logoutStaff(Callback<JSONObject> callback) {
        requestJson("POST", "/auth/logout", new JSONObject(), callback);
    }
}
