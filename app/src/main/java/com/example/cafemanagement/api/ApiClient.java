package com.example.cafemanagement.api;

import android.content.Context;
import android.os.Handler;
import android.os.Looper;

import com.example.cafemanagement.FeatureModels;
import com.example.cafemanagement.InventoryData;
import com.example.cafemanagement.OrderData;
import com.example.cafemanagement.TableData;
import com.example.cafemanagement.admin.AdminModels;
import com.google.android.gms.tasks.Task;
import com.google.android.gms.tasks.Tasks;
import com.google.firebase.FirebaseApp;
import com.google.firebase.FirebaseNetworkException;
import com.google.firebase.FirebaseTooManyRequestsException;
import com.google.firebase.auth.AuthCredential;
import com.google.firebase.auth.EmailAuthProvider;
import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.auth.FirebaseAuthInvalidCredentialsException;
import com.google.firebase.auth.FirebaseAuthInvalidUserException;
import com.google.firebase.auth.FirebaseAuthUserCollisionException;
import com.google.firebase.auth.FirebaseUser;
import com.google.firebase.auth.UserProfileChangeRequest;
import com.google.firebase.firestore.DocumentReference;
import com.google.firebase.firestore.DocumentSnapshot;
import com.google.firebase.firestore.FirebaseFirestore;
import com.google.firebase.firestore.ListenerRegistration;
import com.google.firebase.firestore.QuerySnapshot;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.Calendar;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.TimeZone;

/**
 * Direct Firebase (Authentication + Cloud Firestore) client for all CafeManagement
 * Android screens. No external Python/HTTP backend is required.
 */
public final class ApiClient {

    private static final String COL_STAFF = "staff";
    private static final String COL_ORDERS = "orders";
    private static final String COL_COUNTERS = "counters";
    private static final String COL_MENU = "menu_items";
    private static final String COL_INVENTORY = "inventory_items";
    private static final String COL_TABLES = "tables";
    private static final String COL_RESERVATIONS = "reservations";
    private static final String COL_SHORTAGE_REPORTS = "shortage_reports";
    private static final String COL_DELETED_STAFF = "deleted_staff";
    private static final String COL_CUSTOMERS = "customers";
    private static final String COL_SHIFTS = "shift_logs";
    private static final String COL_VISION_CAMERAS = "vision_camera_status";
    private static final String COL_VISION_LOGS = "vision_detection_logs";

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

    private static FirebaseAuth auth() {
        return FirebaseAuth.getInstance();
    }

    private static FirebaseFirestore db() {
        return FirebaseFirestore.getInstance();
    }

    private static <T> void postSuccess(Callback<T> callback, T result) {
        if (callback == null) return;
        MAIN_HANDLER.post(() -> callback.onSuccess(result));
    }

    private static <T> void postError(Callback<T> callback, String message) {
        if (callback == null) return;
        String msg = (message == null || message.trim().isEmpty())
                ? "Firebase request failed."
                : message;
        MAIN_HANDLER.post(() -> callback.onError(msg));
    }

    private static String errorMessage(Exception e, String fallback) {
        if (e instanceof FirebaseTooManyRequestsException) {
            return "Too many login attempts from this device. Please wait 15-60 minutes before trying again.";
        }
        if (e instanceof FirebaseNetworkException) {
            return "Network error. Please check your internet connection.";
        }
        if (e instanceof FirebaseAuthInvalidUserException) {
            return "No account found with this email address.";
        }
        if (e instanceof FirebaseAuthInvalidCredentialsException) {
            return "Invalid email or password. Please try again.";
        }
        if (e instanceof FirebaseAuthUserCollisionException) {
            return "An account with this email already exists. Please sign in instead.";
        }
        if (e != null && e.getLocalizedMessage() != null && !e.getLocalizedMessage().trim().isEmpty()) {
            return e.getLocalizedMessage();
        }
        return fallback;
    }

    private static long toLong(Object val, long fallback) {
        if (val instanceof Number) return ((Number) val).longValue();
        if (val instanceof String) {
            try {
                return Long.parseLong((String) val);
            } catch (Exception ignored) {}
        }
        return fallback;
    }

    private static int toInt(Object val, int fallback) {
        if (val instanceof Number) return ((Number) val).intValue();
        if (val instanceof String) {
            try {
                return Integer.parseInt((String) val);
            } catch (Exception ignored) {}
        }
        return fallback;
    }

    private static double toDouble(Object val, double fallback) {
        if (val instanceof Number) return ((Number) val).doubleValue();
        if (val instanceof String) {
            try {
                return Double.parseDouble((String) val);
            } catch (Exception ignored) {}
        }
        return fallback;
    }

    private static String toStr(Object val, String fallback) {
        return val != null ? String.valueOf(val) : fallback;
    }

    private static boolean toBool(Object val, boolean fallback) {
        if (val instanceof Boolean) return (Boolean) val;
        return fallback;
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

    private static OrderData.CafeOrder orderFromDoc(DocumentSnapshot doc) {
        Map<String, Object> data = doc.getData();
        if (data == null) data = Collections.emptyMap();

        String tableName = toStr(data.get("tableName"), "");
        Map<String, Integer> items = new LinkedHashMap<>();
        Object rawItems = data.get("items");
        if (rawItems instanceof Map) {
            Map<?, ?> m = (Map<?, ?>) rawItems;
            for (Map.Entry<?, ?> e : m.entrySet()) {
                if (e.getKey() != null) {
                    items.put(String.valueOf(e.getKey()), toInt(e.getValue(), 0));
                }
            }
        }

        Map<String, Integer> itemPrices = new LinkedHashMap<>();
        Object rawPrices = data.get("itemPrices");
        if (rawPrices instanceof Map) {
            Map<?, ?> m = (Map<?, ?>) rawPrices;
            for (Map.Entry<?, ?> e : m.entrySet()) {
                if (e.getKey() != null) {
                    itemPrices.put(
                            String.valueOf(e.getKey()),
                            (int) Math.round(toDouble(e.getValue(), 0))
                    );
                }
            }
        }

        double total = toDouble(data.get("total"), 0);
        OrderData.CafeOrder order = new OrderData.CafeOrder(tableName, items, total, itemPrices);
        order.id = doc.getId();
        order.orderNumber = toInt(data.get("orderNumber"), 1001);
        order.status = toStr(data.get("status"), OrderData.PENDING);
        order.createdAt = toLong(data.get("createdAt"), System.currentTimeMillis());
        order.paymentStatus = toStr(data.get("paymentStatus"), OrderData.UNPAID);
        order.paymentMethod = toStr(data.get("paymentMethod"), "");
        order.paidAt = toLong(data.get("paidAt"), 0);
        return order;
    }

    private static JSONObject orderToJson(OrderData.CafeOrder order) throws JSONException {
        JSONObject obj = new JSONObject();
        obj.put("id", order.id != null ? order.id : "");
        obj.put("orderNumber", order.orderNumber);
        obj.put("tableName", order.tableName != null ? order.tableName : "");
        JSONObject itemsJson = new JSONObject();
        if (order.items != null) {
            for (Map.Entry<String, Integer> e : order.items.entrySet()) {
                itemsJson.put(e.getKey(), e.getValue());
            }
        }
        obj.put("items", itemsJson);

        JSONObject pricesJson = new JSONObject();
        if (order.itemPrices != null) {
            for (Map.Entry<String, Integer> e : order.itemPrices.entrySet()) {
                pricesJson.put(e.getKey(), e.getValue());
            }
        }
        obj.put("itemPrices", pricesJson);
        obj.put("total", order.total);
        obj.put("status", order.status != null ? order.status : OrderData.PENDING);
        obj.put("createdAt", order.createdAt);
        obj.put("paymentStatus", order.paymentStatus != null ? order.paymentStatus : OrderData.UNPAID);
        obj.put("paymentMethod", order.paymentMethod != null ? order.paymentMethod : "");
        obj.put("paidAt", order.paidAt);
        return obj;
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

    private static TableData.CafeTable tableFromDoc(DocumentSnapshot doc) {
        Map<String, Object> data = doc.getData();
        if (data == null) data = Collections.emptyMap();
        String rawName = toStr(data.get("name"), "");
        if (rawName.isEmpty()) {
            rawName = doc.getId();
        }
        TableData.CafeTable table = new TableData.CafeTable(
                rawName,
                toInt(data.get("seats"), 4),
                toStr(data.get("status"), "Available"),
                toStr(data.get("location"), "Indoor")
        );
        table.id = doc.getId();
        table.occupancySource = toStr(data.get("detection_source"), "manual");
        table.detectedPeopleCount = toInt(data.get("detected_people_count"), 0);
        table.occupancyStartedAt = toLong(data.get("occupancy_started_at"), 0L);
        Object lastOccObj = data.get("last_occupancy_update");
        if (lastOccObj instanceof com.google.firebase.Timestamp) {
            table.lastOccupancyUpdate = ((com.google.firebase.Timestamp) lastOccObj).toDate().getTime();
        } else {
            table.lastOccupancyUpdate = toLong(lastOccObj, toLong(data.get("updatedAt"), 0L));
        }
        table.cameraStatus = toStr(data.get("camera_status"), "Offline");
        table.cameraId = toStr(data.get("camera_id"), "");
        table.zoneId = toStr(data.get("zone_id"), "");
        table.detectionConfidence = toDouble(data.get("detection_confidence"), 0.0);
        table.manualOverride = toBool(data.get("manual_override"), false);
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

    private static TableData.Reservation reservationFromDoc(DocumentSnapshot doc) {
        Map<String, Object> data = doc.getData();
        if (data == null) data = Collections.emptyMap();
        TableData.Reservation res = new TableData.Reservation(
                toStr(data.get("tableName"), ""),
                toStr(data.get("customerName"), ""),
                toInt(data.get("guests"), 1),
                toStr(data.get("date"), ""),
                toStr(data.get("startTime"), ""),
                toStr(data.get("endTime"), "")
        );
        res.id = doc.getId();
        res.tableId = toStr(data.get("tableId"), "");
        res.status = toStr(data.get("status"), "Reserved");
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

    private static InventoryData.InventoryItem inventoryFromDoc(DocumentSnapshot doc) {
        Map<String, Object> data = doc.getData();
        if (data == null) data = Collections.emptyMap();
        InventoryData.InventoryItem item = new InventoryData.InventoryItem(
                toStr(data.get("name"), ""),
                toDouble(data.get("quantity"), 0),
                toStr(data.get("unit"), "pieces"),
                toDouble(data.get("price"), 0),
                toDouble(data.get("minimumStock"), 0)
        );
        item.id = doc.getId();
        item.description = toStr(data.get("description"), "");
        item.imageUrl = toStr(data.get("imageUrl"), "");
        return item;
    }

    // -------------------------------------------------------------------------
    // Staff Dashboard
    // -------------------------------------------------------------------------

    public static void fetchDashboard(Callback<JSONObject> callback) {
        Task<QuerySnapshot> tablesTask = db().collection(COL_TABLES).get();
        Task<QuerySnapshot> invTask = db().collection(COL_INVENTORY).get();
        Task<QuerySnapshot> resTask = db().collection(COL_RESERVATIONS).get();
        Task<QuerySnapshot> ordersTask = db().collection(COL_ORDERS).get();

        Tasks.whenAllComplete(tablesTask, invTask, resTask, ordersTask)
                .addOnSuccessListener(tasks -> {
                    try {
                        List<TableData.CafeTable> tables = new ArrayList<>();
                        if (tablesTask.isSuccessful() && tablesTask.getResult() != null) {
                            for (DocumentSnapshot d : tablesTask.getResult().getDocuments()) {
                                tables.add(tableFromDoc(d));
                            }
                        }
                        if (tables.isEmpty()) {
                            tables = seedDefaultTablesSync();
                        }

                        int totalTables = tables.size();
                        int occupiedTables = 0;
                        int availableTables = 0;
                        int reservedTables = 0;
                        for (TableData.CafeTable t : tables) {
                            String st = t.status != null ? t.status.trim().toLowerCase(Locale.ROOT) : "";
                            if ("occupied".equals(st)) occupiedTables++;
                            else if ("reserved".equals(st)) reservedTables++;
                            else availableTables++;
                        }

                        int lowStockCount = 0;
                        int criticalStockCount = 0;
                        if (invTask.isSuccessful() && invTask.getResult() != null) {
                            for (DocumentSnapshot d : invTask.getResult().getDocuments()) {
                                InventoryData.InventoryItem item = inventoryFromDoc(d);
                                if (item.quantity <= item.minimumStock) {
                                    lowStockCount++;
                                    if (item.minimumStock > 0 && item.quantity <= item.minimumStock * 0.5) {
                                        criticalStockCount++;
                                    }
                                }
                            }
                        }

                        int activeReservations = 0;
                        if (resTask.isSuccessful() && resTask.getResult() != null) {
                            for (DocumentSnapshot d : resTask.getResult().getDocuments()) {
                                TableData.Reservation r = reservationFromDoc(d);
                                if (!"cancelled".equalsIgnoreCase(r.status)) {
                                    activeReservations++;
                                }
                            }
                        }

                        List<OrderData.CafeOrder> allOrders = new ArrayList<>();
                        if (ordersTask.isSuccessful() && ordersTask.getResult() != null) {
                            for (DocumentSnapshot d : ordersTask.getResult().getDocuments()) {
                                allOrders.add(orderFromDoc(d));
                            }
                        }
                        Collections.sort(allOrders, (a, b) -> Long.compare(b.createdAt, a.createdAt));

                        long todayStart = startOfDayMs(0);
                        int todayOrders = 0;
                        int pendingOrders = 0;
                        int preparingOrders = 0;
                        int readyOrders = 0;
                        int completedOrders = 0;
                        double todayRevenue = 0.0;
                        JSONArray recentArr = new JSONArray();

                        for (OrderData.CafeOrder order : allOrders) {
                            String st = order.status != null ? order.status.trim().toLowerCase(Locale.ROOT) : "";
                            if ("cancelled".equals(st)) continue;

                            if (OrderData.PAID.equals(order.paymentStatus) && order.paidAt >= todayStart) {
                                todayRevenue += order.total;
                            }
                            if (order.createdAt < todayStart) continue;

                            todayOrders++;
                            if ("pending".equals(st)) pendingOrders++;
                            else if ("preparing".equals(st)) preparingOrders++;
                            else if ("ready".equals(st)) readyOrders++;
                            else if ("completed".equals(st)) completedOrders++;

                            if (recentArr.length() < 5) {
                                recentArr.put(orderToJson(order));
                            }
                        }

                        JSONObject resp = new JSONObject();
                        resp.put("todayOrders", todayOrders);
                        resp.put("pendingOrders", pendingOrders);
                        resp.put("preparingOrders", preparingOrders);
                        resp.put("readyOrders", readyOrders);
                        resp.put("completedOrders", completedOrders);
                        resp.put("todayRevenue", Math.round(todayRevenue * 100.0) / 100.0);
                        resp.put("occupiedTables", occupiedTables);
                        resp.put("totalTables", totalTables);
                        resp.put("availableTables", availableTables);
                        resp.put("reservedTables", reservedTables);
                        resp.put("lowStockCount", lowStockCount);
                        resp.put("criticalStockCount", criticalStockCount);
                        resp.put("activeReservations", activeReservations);
                        resp.put("recentOrders", recentArr);
                        postSuccess(callback, resp);
                    } catch (Exception e) {
                        postError(callback, errorMessage(e, "Failed to load dashboard."));
                    }
                })
                .addOnFailureListener(e -> postError(callback, errorMessage(e, "Failed to load dashboard.")));
    }

    private static TimeZone cafeTimeZone() {
        return TimeZone.getTimeZone("Asia/Karachi");
    }

    private static long startOfDayMs(int daysAgo) {
        Calendar cal = Calendar.getInstance(cafeTimeZone());
        cal.add(Calendar.DAY_OF_YEAR, -daysAgo);
        cal.set(Calendar.HOUR_OF_DAY, 0);
        cal.set(Calendar.MINUTE, 0);
        cal.set(Calendar.SECOND, 0);
        cal.set(Calendar.MILLISECOND, 0);
        return cal.getTimeInMillis();
    }

    private static long endOfDayMs(int daysAgo) {
        Calendar cal = Calendar.getInstance(cafeTimeZone());
        cal.add(Calendar.DAY_OF_YEAR, -daysAgo);
        cal.set(Calendar.HOUR_OF_DAY, 23);
        cal.set(Calendar.MINUTE, 59);
        cal.set(Calendar.SECOND, 59);
        cal.set(Calendar.MILLISECOND, 999);
        return cal.getTimeInMillis();
    }

    // -------------------------------------------------------------------------
    // Orders
    // -------------------------------------------------------------------------

    public static void syncAllOrders(Callback<List<OrderData.CafeOrder>> callback) {
        db().collection(COL_ORDERS).get()
                .addOnSuccessListener(snap -> {
                    List<OrderData.CafeOrder> parsed = new ArrayList<>();
                    for (DocumentSnapshot doc : snap.getDocuments()) {
                        parsed.add(orderFromDoc(doc));
                    }
                    Collections.sort(parsed, Comparator.comparingLong(o -> o.createdAt));
                    OrderData.orders.clear();
                    OrderData.orders.addAll(parsed);
                    postSuccess(callback, parsed);
                })
                .addOnFailureListener(e -> postError(callback, errorMessage(e, "Failed to load orders.")));
    }

    public static void createOrder(
            String tableName,
            Map<String, Integer> items,
            Map<String, Integer> itemPrices,
            double total,
            Callback<OrderData.CafeOrder> callback
    ) {
        String cleanedTable = tableName != null ? tableName.trim() : "";
        if (cleanedTable.isEmpty() || "select a table".equalsIgnoreCase(cleanedTable)) {
            postError(callback, "Please select a valid table.");
            return;
        }
        if (items == null || items.isEmpty()) {
            postError(callback, "Order must contain at least one item.");
            return;
        }

        DocumentReference counterRef = db().collection(COL_COUNTERS).document("orders");
        db().runTransaction(transaction -> {
            DocumentSnapshot counterSnap = transaction.get(counterRef);
            int nextNum = 1001;
            if (counterSnap.exists() && counterSnap.contains("lastNumber")) {
                nextNum = toInt(counterSnap.get("lastNumber"), 1000) + 1;
            }
            Map<String, Object> counterUpdate = new HashMap<>();
            counterUpdate.put("lastNumber", nextNum);
            transaction.set(counterRef, counterUpdate);
            return nextNum;
        }).addOnSuccessListener(orderNumber -> {
            long ts = System.currentTimeMillis();
            FirebaseUser user = auth().getCurrentUser();
            String staffUid = user != null ? user.getUid() : "";

            Map<String, Object> pricesMap = new LinkedHashMap<>();
            if (itemPrices != null) {
                for (Map.Entry<String, Integer> e : itemPrices.entrySet()) {
                    pricesMap.put(e.getKey(), e.getValue());
                }
            }

            Map<String, Object> docData = new HashMap<>();
            docData.put("orderNumber", orderNumber);
            docData.put("tableName", cleanedTable);
            docData.put("items", new LinkedHashMap<>(items));
            docData.put("itemPrices", pricesMap);
            docData.put("total", Math.round(total * 100.0) / 100.0);
            docData.put("status", OrderData.PENDING);
            docData.put("createdAt", ts);
            docData.put("paymentStatus", OrderData.UNPAID);
            docData.put("paymentMethod", "");
            docData.put("paidAt", 0L);
            docData.put("notes", "");
            docData.put("staffUid", staffUid);

            db().collection(COL_ORDERS).add(docData)
                    .addOnSuccessListener(docRef -> {
                        OrderData.CafeOrder order = new OrderData.CafeOrder(
                                cleanedTable, items, total, itemPrices
                        );
                        order.id = docRef.getId();
                        order.orderNumber = orderNumber;
                        order.status = OrderData.PENDING;
                        order.createdAt = ts;
                        order.paymentStatus = OrderData.UNPAID;
                        order.paymentMethod = "";
                        order.paidAt = 0L;
                        OrderData.orders.add(order);
                        postSuccess(callback, order);
                    })
                    .addOnFailureListener(e -> postError(callback, errorMessage(e, "Failed to save order.")));
        }).addOnFailureListener(e -> postError(callback, errorMessage(e, "Failed to generate order number.")));
    }

    public static void updateOrderStatus(
            String orderId,
            String newStatus,
            Callback<JSONObject> callback
    ) {
        if (orderId == null || orderId.isEmpty()) {
            postError(callback, "Missing order id");
            return;
        }
        Map<String, Object> updates = new HashMap<>();
        updates.put("status", newStatus);
        updates.put("updatedAt", System.currentTimeMillis());

        db().collection(COL_ORDERS).document(orderId).update(updates)
                .addOnSuccessListener(unused -> {
                    try {
                        JSONObject res = new JSONObject();
                        res.put("id", orderId);
                        res.put("status", newStatus);
                        postSuccess(callback, res);
                    } catch (JSONException e) {
                        postSuccess(callback, new JSONObject());
                    }
                })
                .addOnFailureListener(e -> postError(callback, errorMessage(e, "Failed to update order status.")));
    }

    public static void recordOrderPayment(
            String orderId,
            String paymentMethod,
            Callback<JSONObject> callback
    ) {
        if (orderId == null || orderId.isEmpty()) {
            postError(callback, "Missing order id");
            return;
        }
        long now = System.currentTimeMillis();
        Map<String, Object> updates = new HashMap<>();
        updates.put("paymentStatus", OrderData.PAID);
        updates.put("paymentMethod", paymentMethod);
        updates.put("paidAt", now);
        updates.put("updatedAt", now);

        db().collection(COL_ORDERS).document(orderId).update(updates)
                .addOnSuccessListener(unused -> {
                    try {
                        JSONObject res = new JSONObject();
                        res.put("id", orderId);
                        res.put("paymentStatus", OrderData.PAID);
                        res.put("paymentMethod", paymentMethod);
                        res.put("paidAt", now);
                        postSuccess(callback, res);
                    } catch (JSONException e) {
                        postSuccess(callback, new JSONObject());
                    }
                })
                .addOnFailureListener(e -> postError(callback, errorMessage(e, "Failed to record payment.")));
    }

    // -------------------------------------------------------------------------
    // Menu
    // -------------------------------------------------------------------------

    public static void fetchMenu(Callback<JSONArray> callback) {
        db().collection(COL_MENU).get()
                .addOnSuccessListener(snap -> {
                    List<DocumentSnapshot> docs = new ArrayList<>(snap.getDocuments());
                    if (docs.isEmpty()) {
                        initializeMenu(callback);
                        return;
                    }
                    Collections.sort(docs, Comparator.comparingLong(d -> toLong(d.get("createdAt"), 0)));
                    JSONArray arr = new JSONArray();
                    for (DocumentSnapshot d : docs) {
                        arr.put(menuDocToJson(d.getId(), d.getData()));
                    }
                    postSuccess(callback, arr);
                })
                .addOnFailureListener(e -> postError(callback, errorMessage(e, "Failed to load menu.")));
    }

    public static void initializeMenu(Callback<JSONArray> callback) {
        long ts = System.currentTimeMillis();
        List<Map<String, Object>> defaults = new ArrayList<>();
        defaults.add(buildMenuMap("menu-cappuccino", "Cappuccino",
                "Rich espresso topped with steamed milk and creamy foam.",
                450.0, "coffee", "drawable://item_cappuccino", ts));
        defaults.add(buildMenuMap("menu-cold-coffee", "Cold Coffee",
                "Chilled blended coffee with ice and silky milk froth.",
                550.0, "coffee", "drawable://item_cold_coffee", ts + 1));
        defaults.add(buildMenuMap("menu-club-sandwich", "Club Sandwich",
                "Triple-decker toasted sandwich with grilled chicken and fresh veggies.",
                650.0, "meals", "drawable://item_club_sandwich", ts + 2));

        List<Task<Void>> writes = new ArrayList<>();
        JSONArray arr = new JSONArray();
        for (Map<String, Object> item : defaults) {
            String docId = String.valueOf(item.remove("_id"));
            writes.add(db().collection(COL_MENU).document(docId).set(item));
            arr.put(menuDocToJson(docId, item));
        }

        Tasks.whenAllComplete(writes)
                .addOnSuccessListener(t -> postSuccess(callback, arr))
                .addOnFailureListener(e -> postError(callback, errorMessage(e, "Failed to initialize menu.")));
    }

    private static Map<String, Object> buildMenuMap(
            String id, String name, String desc, double price, String category, String imageUrl, long ts
    ) {
        Map<String, Object> map = new HashMap<>();
        map.put("_id", id);
        map.put("name", name);
        map.put("description", desc);
        map.put("price", price);
        map.put("category", category);
        map.put("imageUrl", imageUrl);
        map.put("available", true);
        map.put("createdAt", ts);
        map.put("updatedAt", ts);
        return map;
    }

    private static JSONObject menuDocToJson(String id, Map<String, Object> data) {
        JSONObject obj = new JSONObject();
        if (data == null) data = Collections.emptyMap();
        try {
            obj.put("id", id);
            obj.put("name", toStr(data.get("name"), ""));
            obj.put("description", toStr(data.get("description"), ""));
            obj.put("price", toDouble(data.get("price"), 0));
            obj.put("category", toStr(data.get("category"), "coffee").toLowerCase(Locale.ROOT));
            obj.put("imageUrl", toStr(data.get("imageUrl"), ""));
            obj.put("available", toBool(data.get("available"), true));
            obj.put("createdAt", toLong(data.get("createdAt"), 0));
        } catch (JSONException ignored) {}
        return obj;
    }

    public static void createMenuItem(
            String name,
            String description,
            double price,
            String category,
            String imageUrl,
            Callback<JSONObject> callback
    ) {
        long ts = System.currentTimeMillis();
        Map<String, Object> data = new HashMap<>();
        data.put("name", name != null ? name.trim() : "");
        data.put("description", description != null ? description.trim() : "");
        data.put("price", price);
        data.put("category", category != null ? category.trim().toLowerCase(Locale.ROOT) : "coffee");
        data.put("imageUrl", imageUrl != null ? imageUrl.trim() : "");
        data.put("available", true);
        data.put("createdAt", ts);
        data.put("updatedAt", ts);

        db().collection(COL_MENU).add(data)
                .addOnSuccessListener(ref -> postSuccess(callback, menuDocToJson(ref.getId(), data)))
                .addOnFailureListener(e -> postError(callback, errorMessage(e, "Failed to create menu item.")));
    }

    public static void updateMenuItem(
            String itemId,
            String name,
            String description,
            double price,
            Callback<JSONObject> callback
    ) {
        if (itemId == null || itemId.isEmpty()) return;
        Map<String, Object> updates = new HashMap<>();
        updates.put("name", name != null ? name.trim() : "");
        updates.put("description", description != null ? description.trim() : "");
        updates.put("price", price);
        updates.put("updatedAt", System.currentTimeMillis());

        db().collection(COL_MENU).document(itemId).update(updates)
                .addOnSuccessListener(unused -> {
                    JSONObject obj = new JSONObject();
                    try {
                        obj.put("id", itemId);
                        obj.put("name", updates.get("name"));
                        obj.put("description", updates.get("description"));
                        obj.put("price", price);
                    } catch (JSONException ignored) {}
                    postSuccess(callback, obj);
                })
                .addOnFailureListener(e -> postError(callback, errorMessage(e, "Failed to update menu item.")));
    }

    public static void deleteMenuItem(String itemId, Callback<JSONObject> callback) {
        if (itemId == null || itemId.isEmpty()) return;
        db().collection(COL_MENU).document(itemId).delete()
                .addOnSuccessListener(unused -> postSuccess(callback, new JSONObject()))
                .addOnFailureListener(e -> postError(callback, errorMessage(e, "Failed to delete menu item.")));
    }

    // -------------------------------------------------------------------------
    // Inventory
    // -------------------------------------------------------------------------

    public static void syncInventory(Callback<List<InventoryData.InventoryItem>> callback) {
        db().collection(COL_INVENTORY).get()
                .addOnSuccessListener(snap -> {
                    List<DocumentSnapshot> docs = new ArrayList<>(snap.getDocuments());
                    Collections.sort(docs, Comparator.comparingLong(d -> toLong(d.get("createdAt"), 0)));
                    List<InventoryData.InventoryItem> parsed = new ArrayList<>();
                    for (DocumentSnapshot doc : docs) {
                        parsed.add(inventoryFromDoc(doc));
                    }
                    InventoryData.items.clear();
                    InventoryData.items.addAll(parsed);
                    postSuccess(callback, parsed);
                })
                .addOnFailureListener(e -> postError(callback, errorMessage(e, "Failed to load inventory.")));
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
        long ts = System.currentTimeMillis();
        String cleanedUnit = unit != null ? unit.trim().toLowerCase(Locale.ROOT) : "pieces";
        Map<String, Object> data = new HashMap<>();
        data.put("name", name != null ? name.trim() : "");
        data.put("description", description != null ? description.trim() : "");
        data.put("quantity", quantity);
        data.put("unit", cleanedUnit);
        data.put("price", Math.round(price * 100.0) / 100.0);
        data.put("minimumStock", minimumStock);
        data.put("imageUrl", imageUrl != null ? imageUrl.trim() : "");
        data.put("createdAt", ts);
        data.put("updatedAt", ts);

        db().collection(COL_INVENTORY).add(data)
                .addOnSuccessListener(ref -> {
                    InventoryData.InventoryItem item = new InventoryData.InventoryItem(
                            toStr(data.get("name"), ""),
                            quantity,
                            cleanedUnit,
                            price,
                            minimumStock
                    );
                    item.id = ref.getId();
                    item.description = toStr(data.get("description"), "");
                    item.imageUrl = toStr(data.get("imageUrl"), "");
                    postSuccess(callback, item);
                })
                .addOnFailureListener(e -> postError(callback, errorMessage(e, "Failed to add inventory item.")));
    }

    public static void updateInventoryItem(
            InventoryData.InventoryItem item,
            Callback<JSONObject> callback
    ) {
        if (item == null || item.id == null || item.id.isEmpty()) return;
        Map<String, Object> updates = new HashMap<>();
        updates.put("name", item.name);
        updates.put("quantity", item.quantity);
        updates.put("unit", item.unit);
        updates.put("price", item.price);
        updates.put("minimumStock", item.minimumStock);
        updates.put("updatedAt", System.currentTimeMillis());

        db().collection(COL_INVENTORY).document(item.id).update(updates)
                .addOnSuccessListener(unused -> postSuccess(callback, new JSONObject()))
                .addOnFailureListener(e -> postError(callback, errorMessage(e, "Failed to update inventory item.")));
    }

    public static void deleteInventoryItem(String itemId, Callback<JSONObject> callback) {
        if (itemId == null || itemId.isEmpty()) return;
        db().collection(COL_INVENTORY).document(itemId).delete()
                .addOnSuccessListener(unused -> postSuccess(callback, new JSONObject()))
                .addOnFailureListener(e -> postError(callback, errorMessage(e, "Failed to delete inventory item.")));
    }

    // -------------------------------------------------------------------------
    // Tables & Reservations
    // -------------------------------------------------------------------------

    private static List<TableData.CafeTable> seedDefaultTablesSync() {
        long ts = System.currentTimeMillis();
        List<TableData.CafeTable> created = new ArrayList<>();
        for (int i = 1; i <= 12; i++) {
            String name = String.format(Locale.US, "Table %02d", i);
            String status = (i <= 8) ? "Available" : "Occupied";
            String docId = String.format(Locale.US, "table-%02d", i);
            Map<String, Object> docData = new HashMap<>();
            docData.put("name", name);
            docData.put("seats", 4);
            docData.put("status", status);
            docData.put("location", "Indoor");
            docData.put("createdAt", ts + i);
            docData.put("updatedAt", ts + i);
            db().collection(COL_TABLES).document(docId).set(docData);

            TableData.CafeTable t = new TableData.CafeTable(name, 4, status, "Indoor");
            t.id = docId;
            created.add(t);
        }
        return created;
    }

    public static void syncTables(Callback<List<TableData.CafeTable>> callback) {
        db().collection(COL_TABLES).get()
                .addOnSuccessListener(snap -> {
                    List<TableData.CafeTable> parsed = new ArrayList<>();
                    for (DocumentSnapshot doc : snap.getDocuments()) {
                        parsed.add(tableFromDoc(doc));
                    }
                    if (parsed.isEmpty()) {
                        parsed = seedDefaultTablesSync();
                    }
                    Collections.sort(parsed, (a, b) -> {
                        String n1 = a.name != null ? a.name.toLowerCase(Locale.ROOT) : "";
                        String n2 = b.name != null ? b.name.toLowerCase(Locale.ROOT) : "";
                        return n1.compareTo(n2);
                    });
                    TableData.tables.clear();
                    TableData.tables.addAll(parsed);
                    postSuccess(callback, parsed);
                })
                .addOnFailureListener(e -> postError(callback, errorMessage(e, "Failed to load tables.")));
    }

    public static void syncReservations(Callback<List<TableData.Reservation>> callback) {
        db().collection(COL_RESERVATIONS).get()
                .addOnSuccessListener(snap -> {
                    List<DocumentSnapshot> docs = new ArrayList<>(snap.getDocuments());
                    Collections.sort(docs, Comparator.comparingLong(d -> toLong(d.get("createdAt"), 0)));
                    List<TableData.Reservation> parsed = new ArrayList<>();
                    for (DocumentSnapshot doc : docs) {
                        parsed.add(reservationFromDoc(doc));
                    }
                    TableData.reservations.clear();
                    TableData.reservations.addAll(parsed);
                    postSuccess(callback, parsed);
                })
                .addOnFailureListener(e -> postError(callback, errorMessage(e, "Failed to load reservations.")));
    }

    public static void createTable(
            String name,
            int seats,
            String location,
            TableData.Reservation initialReservation,
            Callback<TableData.CafeTable> callback
    ) {
        long ts = System.currentTimeMillis();
        String initialStatus = initialReservation != null ? "Reserved" : "Available";
        Map<String, Object> data = new HashMap<>();
        data.put("name", name != null ? name.trim() : "");
        data.put("seats", seats);
        data.put("status", initialStatus);
        data.put("location", location != null ? location.trim() : "Indoor");
        data.put("createdAt", ts);
        data.put("updatedAt", ts);

        db().collection(COL_TABLES).add(data)
                .addOnSuccessListener(ref -> {
                    TableData.CafeTable table = new TableData.CafeTable(
                            toStr(data.get("name"), ""),
                            seats,
                            initialStatus,
                            toStr(data.get("location"), "Indoor")
                    );
                    table.id = ref.getId();

                    if (initialReservation != null) {
                        Map<String, Object> resData = new HashMap<>();
                        resData.put("tableId", ref.getId());
                        resData.put("tableName", table.name);
                        resData.put("customerName", initialReservation.customerName);
                        resData.put("guests", initialReservation.guests);
                        resData.put("date", initialReservation.date);
                        resData.put("startTime", initialReservation.startTime);
                        resData.put("endTime", initialReservation.endTime);
                        resData.put("status", "Reserved");
                        resData.put("createdAt", ts);
                        resData.put("updatedAt", ts);
                        db().collection(COL_RESERVATIONS).add(resData);
                    }
                    postSuccess(callback, table);
                })
                .addOnFailureListener(e -> postError(callback, errorMessage(e, "Failed to create table.")));
    }

    public static void updateTable(TableData.CafeTable table, Callback<JSONObject> callback) {
        if (table == null || table.id == null || table.id.isEmpty()) return;
        Map<String, Object> updates = new HashMap<>();
        updates.put("name", table.name);
        updates.put("seats", table.seats);
        updates.put("status", table.status);
        updates.put("location", table.location);
        updates.put("updatedAt", System.currentTimeMillis());

        db().collection(COL_TABLES).document(table.id).update(updates)
                .addOnSuccessListener(unused -> postSuccess(callback, new JSONObject()))
                .addOnFailureListener(e -> postError(callback, errorMessage(e, "Failed to update table.")));
    }

    public static void updateTableStatus(
            String tableId, String newStatus, Callback<JSONObject> callback
    ) {
        if (tableId == null || tableId.isEmpty()) return;
        Map<String, Object> updates = new HashMap<>();
        updates.put("status", newStatus);
        updates.put("updatedAt", System.currentTimeMillis());

        db().collection(COL_TABLES).document(tableId).update(updates)
                .addOnSuccessListener(unused -> postSuccess(callback, new JSONObject()))
                .addOnFailureListener(e -> postError(callback, errorMessage(e, "Failed to update table status.")));
    }

    public static void deleteTable(String tableId, Callback<JSONObject> callback) {
        if (tableId == null || tableId.isEmpty()) return;
        DocumentReference tableRef = db().collection(COL_TABLES).document(tableId);
        tableRef.get().addOnSuccessListener(tableSnap -> {
            if (!tableSnap.exists()) {
                postError(callback, "Table not found.");
                return;
            }
            String tableName = toStr(tableSnap.get("name"), "");
            Task<QuerySnapshot> resTask = db().collection(COL_RESERVATIONS).get();
            Task<QuerySnapshot> ordTask = db().collection(COL_ORDERS).get();

            Tasks.whenAllComplete(resTask, ordTask).addOnSuccessListener(tasks -> {
                if (resTask.isSuccessful() && resTask.getResult() != null) {
                    for (DocumentSnapshot d : resTask.getResult().getDocuments()) {
                        String st = toStr(d.get("status"), "");
                        if ("Cancelled".equalsIgnoreCase(st) || "Completed".equalsIgnoreCase(st)) continue;
                        String dTableId = toStr(d.get("tableId"), "");
                        String dTableName = toStr(d.get("tableName"), "");
                        if (tableId.equals(dTableId) || (!tableName.isEmpty() && tableName.equalsIgnoreCase(dTableName))) {
                            postError(callback, "Cannot delete table with active reservations.");
                            return;
                        }
                    }
                }
                if (ordTask.isSuccessful() && ordTask.getResult() != null && !tableName.isEmpty()) {
                    for (DocumentSnapshot d : ordTask.getResult().getDocuments()) {
                        String st = toStr(d.get("status"), "");
                        if ("Completed".equalsIgnoreCase(st) || "Cancelled".equalsIgnoreCase(st)) continue;
                        if (tableName.equalsIgnoreCase(toStr(d.get("tableName"), ""))) {
                            postError(callback, "Cannot delete table with active orders.");
                            return;
                        }
                    }
                }
                tableRef.delete()
                        .addOnSuccessListener(unused -> postSuccess(callback, new JSONObject()))
                        .addOnFailureListener(e -> postError(callback, errorMessage(e, "Failed to delete table.")));
            }).addOnFailureListener(e -> postError(callback, errorMessage(e, "Failed to verify table dependencies.")));
        }).addOnFailureListener(e -> postError(callback, errorMessage(e, "Failed to verify table.")));
    }

    private static int parseTimeMinutes(String timeStr) {
        if (timeStr == null || !timeStr.contains(":")) return -1;
        try {
            String[] parts = timeStr.trim().split(":");
            int h = Integer.parseInt(parts[0].trim());
            int m = Integer.parseInt(parts[1].trim());
            return h * 60 + m;
        } catch (Exception e) {
            return -1;
        }
    }

    public static void createReservation(
            TableData.Reservation reservation,
            Callback<TableData.Reservation> callback
    ) {
        if (reservation == null) {
            postError(callback, "Invalid reservation.");
            return;
        }
        String targetTable = reservation.tableName != null ? reservation.tableName.trim() : "";

        db().collection(COL_TABLES).get()
                .addOnSuccessListener(tableSnap -> {
                    String foundTableId = reservation.tableId != null ? reservation.tableId : "";
                    String foundTableStatus = "Available";
                    int tableSeats = 0;
                    boolean tableFound = false;
                    for (DocumentSnapshot d : tableSnap.getDocuments()) {
                        String tName = toStr(d.get("name"), "");
                        if (tName.equalsIgnoreCase(targetTable)) {
                            tableFound = true;
                            foundTableId = d.getId();
                            foundTableStatus = toStr(d.get("status"), "Available");
                            tableSeats = toInt(d.get("seats"), 4);
                            break;
                        }
                    }

                    if (tableFound && (reservation.guests < 1 || reservation.guests > tableSeats)) {
                        postError(callback, "Guest count must be between 1 and " + tableSeats + ".");
                        return;
                    }

                    final String tableIdToUpdate = foundTableId;
                    final String currentTableStatus = foundTableStatus;

                    db().collection(COL_RESERVATIONS).get()
                            .addOnSuccessListener(resSnap -> {
                                int newStart = parseTimeMinutes(reservation.startTime);
                                int newEnd = parseTimeMinutes(reservation.endTime);
                                if (newStart >= 0 && newEnd >= 0 && newEnd > newStart) {
                                    for (DocumentSnapshot d : resSnap.getDocuments()) {
                                        String st = toStr(d.get("status"), "");
                                        if ("Cancelled".equalsIgnoreCase(st) || "Completed".equalsIgnoreCase(st)) continue;
                                        if (!targetTable.equalsIgnoreCase(toStr(d.get("tableName"), ""))) continue;
                                        if (!toStr(d.get("date"), "").equals(reservation.date)) continue;

                                        int exStart = parseTimeMinutes(toStr(d.get("startTime"), ""));
                                        int exEnd = parseTimeMinutes(toStr(d.get("endTime"), ""));
                                        if (exStart >= 0 && exEnd >= 0 && newStart < exEnd && exStart < newEnd) {
                                            postError(callback, "This table already has an overlapping reservation for that time slot.");
                                            return;
                                        }
                                    }
                                }

                                long ts = System.currentTimeMillis();
                                Map<String, Object> resData = new HashMap<>();
                                resData.put("tableId", tableIdToUpdate);
                                resData.put("tableName", targetTable);
                                resData.put("customerName", reservation.customerName);
                                resData.put("guests", reservation.guests);
                                resData.put("date", reservation.date);
                                resData.put("startTime", reservation.startTime);
                                resData.put("endTime", reservation.endTime);
                                resData.put("status", "Reserved");
                                resData.put("createdAt", ts);
                                resData.put("updatedAt", ts);

                                db().collection(COL_RESERVATIONS).add(resData)
                                        .addOnSuccessListener(ref -> {
                                            if (!tableIdToUpdate.isEmpty() && "Available".equalsIgnoreCase(currentTableStatus)) {
                                                Map<String, Object> tUpd = new HashMap<>();
                                                tUpd.put("status", "Reserved");
                                                tUpd.put("updatedAt", ts);
                                                db().collection(COL_TABLES).document(tableIdToUpdate).update(tUpd);
                                            }
                                            TableData.Reservation created = new TableData.Reservation(
                                                    targetTable,
                                                    reservation.customerName,
                                                    reservation.guests,
                                                    reservation.date,
                                                    reservation.startTime,
                                                    reservation.endTime
                                            );
                                            created.id = ref.getId();
                                            created.tableId = tableIdToUpdate;
                                            created.status = "Reserved";
                                            postSuccess(callback, created);
                                        })
                                        .addOnFailureListener(e -> postError(callback, errorMessage(e, "Failed to create reservation.")));
                            })
                            .addOnFailureListener(e -> postError(callback, errorMessage(e, "Failed to check existing reservations.")));
                })
                .addOnFailureListener(e -> postError(callback, errorMessage(e, "Failed to verify table.")));
    }

    public static void updateReservation(
            TableData.Reservation reservation,
            Callback<JSONObject> callback
    ) {
        if (reservation == null || reservation.id == null || reservation.id.isEmpty()) return;
        Map<String, Object> updates = new HashMap<>();
        updates.put("customerName", reservation.customerName);
        updates.put("guests", reservation.guests);
        updates.put("date", reservation.date);
        updates.put("startTime", reservation.startTime);
        updates.put("endTime", reservation.endTime);
        updates.put("updatedAt", System.currentTimeMillis());

        db().collection(COL_RESERVATIONS).document(reservation.id).update(updates)
                .addOnSuccessListener(unused -> postSuccess(callback, new JSONObject()))
                .addOnFailureListener(e -> postError(callback, errorMessage(e, "Failed to update reservation.")));
    }

    public static void cancelReservation(String reservationId, Callback<JSONObject> callback) {
        if (reservationId == null || reservationId.isEmpty()) return;
        long now = System.currentTimeMillis();
        Map<String, Object> updates = new HashMap<>();
        updates.put("status", "Cancelled");
        updates.put("updatedAt", now);

        DocumentReference resRef = db().collection(COL_RESERVATIONS).document(reservationId);
        resRef.get()
                .addOnSuccessListener(resSnap -> {
                    String tableId = resSnap.exists() ? toStr(resSnap.get("tableId"), "") : "";
                    String tableName = resSnap.exists() ? toStr(resSnap.get("tableName"), "") : "";
                    resRef.update(updates)
                            .addOnSuccessListener(unused -> {
                                releaseTableIfNoActiveReservations(tableId, tableName, now);
                                postSuccess(callback, new JSONObject());
                            })
                            .addOnFailureListener(e -> postError(callback, errorMessage(e, "Failed to cancel reservation.")));
                })
                .addOnFailureListener(e -> postError(callback, errorMessage(e, "Failed to cancel reservation.")));
    }

    private static void releaseTableIfNoActiveReservations(String tableId, String tableName, long now) {
        if ((tableId == null || tableId.isEmpty()) && (tableName == null || tableName.isEmpty())) {
            return;
        }
        db().collection(COL_RESERVATIONS).get().addOnSuccessListener(snap -> {
            boolean hasActive = false;
            for (DocumentSnapshot d : snap.getDocuments()) {
                String st = toStr(d.get("status"), "");
                if ("Cancelled".equalsIgnoreCase(st)) continue;
                String dTableId = toStr(d.get("tableId"), "");
                String dTableName = toStr(d.get("tableName"), "");
                if ((!tableId.isEmpty() && tableId.equals(dTableId))
                        || (!tableName.isEmpty() && tableName.equalsIgnoreCase(dTableName))) {
                    hasActive = true;
                    break;
                }
            }
            if (hasActive) return;

            if (!tableId.isEmpty()) {
                db().collection(COL_TABLES).document(tableId).get().addOnSuccessListener(tDoc -> {
                    if (tDoc.exists() && "Reserved".equalsIgnoreCase(toStr(tDoc.get("status"), ""))) {
                        Map<String, Object> tUpd = new HashMap<>();
                        tUpd.put("status", "Available");
                        tUpd.put("updatedAt", now);
                        db().collection(COL_TABLES).document(tableId).update(tUpd);
                    }
                });
            }
        });
    }

    // -------------------------------------------------------------------------
    // Reports & Local Performance Summary
    // -------------------------------------------------------------------------

    public static void generateAiReportSummary(String period, Callback<JSONObject> callback) {
        Task<QuerySnapshot> ordersTask = db().collection(COL_ORDERS).get();
        Task<QuerySnapshot> invTask = db().collection(COL_INVENTORY).get();

        Tasks.whenAllComplete(ordersTask, invTask)
                .addOnSuccessListener(tasks -> {
                    try {
                        long startMs;
                        long endMs;
                        String periodTitle;
                        if ("yesterday".equalsIgnoreCase(period)) {
                            startMs = startOfDayMs(1);
                            endMs = endOfDayMs(1);
                            periodTitle = "Yesterday";
                        } else if ("last_7_days".equalsIgnoreCase(period)) {
                            startMs = startOfDayMs(6);
                            endMs = endOfDayMs(0);
                            periodTitle = "Last 7 Days";
                        } else {
                            startMs = startOfDayMs(0);
                            endMs = endOfDayMs(0);
                            periodTitle = "Today";
                        }

                        int totalOrders = 0;
                        int pendingCount = 0;
                        int unpaidCount = 0;
                        double totalRevenue = 0;
                        Map<String, Integer> itemCounts = new HashMap<>();

                        if (ordersTask.isSuccessful() && ordersTask.getResult() != null) {
                            for (DocumentSnapshot d : ordersTask.getResult().getDocuments()) {
                                OrderData.CafeOrder o = orderFromDoc(d);
                                if ("Cancelled".equalsIgnoreCase(o.status)) continue;
                                if (o.createdAt >= startMs && o.createdAt <= endMs) {
                                    totalOrders++;
                                    if (OrderData.PENDING.equalsIgnoreCase(o.status)) pendingCount++;
                                    if (!OrderData.PAID.equalsIgnoreCase(o.paymentStatus)) unpaidCount++;
                                    if (o.items != null) {
                                        for (Map.Entry<String, Integer> entry : o.items.entrySet()) {
                                            String name = entry.getKey();
                                            int qty = entry.getValue() != null ? entry.getValue() : 0;
                                            itemCounts.put(name, itemCounts.getOrDefault(name, 0) + qty);
                                        }
                                    }
                                }
                                if (OrderData.PAID.equalsIgnoreCase(o.paymentStatus)
                                        && o.paidAt >= startMs && o.paidAt <= endMs) {
                                    totalRevenue += o.total;
                                }
                            }
                        }

                        String topItem = null;
                        int topQty = 0;
                        for (Map.Entry<String, Integer> entry : itemCounts.entrySet()) {
                            if (entry.getValue() > topQty) {
                                topQty = entry.getValue();
                                topItem = entry.getKey();
                            }
                        }

                        int lowStock = 0;
                        if (invTask.isSuccessful() && invTask.getResult() != null) {
                            for (DocumentSnapshot d : invTask.getResult().getDocuments()) {
                                InventoryData.InventoryItem item = inventoryFromDoc(d);
                                if (item.quantity <= item.minimumStock) lowStock++;
                            }
                        }

                        StringBuilder summary = new StringBuilder();
                        summary.append(periodTitle).append(": ")
                                .append(totalOrders).append(" order(s) placed with Rs. ")
                                .append(String.format(Locale.US, "%.0f", totalRevenue))
                                .append(" in collected revenue.");
                        if (topItem != null) {
                            summary.append(" Top seller: ").append(topItem)
                                    .append(" (").append(topQty).append(" sold).");
                        }

                        JSONArray recs = new JSONArray();
                        if (pendingCount > 0) {
                            recs.put("Complete " + pendingCount + " pending order(s) to improve turnaround time.");
                        }
                        if (unpaidCount > 0) {
                            recs.put("Follow up on " + unpaidCount + " unpaid order(s) to finalize daily revenue.");
                        }
                        if (lowStock > 0) {
                            recs.put("Restock " + lowStock + " low-stock inventory item(s) before peak hours.");
                        }
                        if (recs.length() == 0) {
                            recs.put("Operations are running smoothly—keep inventory and table statuses updated.");
                        }

                        JSONObject resp = new JSONObject();
                        resp.put("summary", summary.toString());
                        resp.put("recommendations", recs);
                        postSuccess(callback, resp);
                    } catch (Exception e) {
                        postError(callback, errorMessage(e, "Failed to generate report summary."));
                    }
                })
                .addOnFailureListener(e -> postError(callback, errorMessage(e, "Failed to generate report summary.")));
    }

    // -------------------------------------------------------------------------
    // Firebase Authentication & Staff Profile
    // -------------------------------------------------------------------------

    private static JSONObject buildAuthJson(
            String uid, String name, String email, String role
    ) throws JSONException {
        JSONObject user = new JSONObject();
        user.put("uid", uid != null ? uid : "");
        user.put("name", name != null ? name : "");
        user.put("email", email != null ? email : "");
        user.put("role", role != null && !role.isEmpty() ? role : "Café Staff");

        JSONObject root = new JSONObject();
        root.put("accessToken", "firebase_session");
        root.put("refreshToken", "");
        root.put("expiresAt", 0L);
        root.put("user", user);
        return root;
    }

    public static void login(
            String email,
            String password,
            Callback<JSONObject> callback
    ) {
        String cleanedEmail = email != null ? email.trim().toLowerCase(Locale.ROOT) : "";
        auth().signInWithEmailAndPassword(cleanedEmail, password)
                .addOnSuccessListener(authResult -> {
                    FirebaseUser user = authResult.getUser();
                    if (user == null) {
                        postError(callback, "Authentication succeeded but user is unavailable.");
                        return;
                    }
                    String uid = user.getUid();
                    db().collection(COL_STAFF).document(uid).get()
                            .addOnSuccessListener(doc -> {
                                try {
                                    String fallbackName = user.getDisplayName() != null
                                            && !user.getDisplayName().trim().isEmpty()
                                            ? user.getDisplayName().trim()
                                            : cleanedEmail.split("@")[0];
                                    String name = doc.exists()
                                            ? toStr(doc.get("name"), fallbackName)
                                            : fallbackName;
                                    String role = doc.exists()
                                            ? toStr(doc.get("role"), "Café Staff")
                                            : "Café Staff";
                                    String resolvedEmail = doc.exists()
                                            ? toStr(doc.get("email"), cleanedEmail)
                                            : cleanedEmail;

                                    if (doc.exists()) {
                                        boolean active = toBool(doc.get("active"), true);
                                        boolean approved = toBool(doc.get("approved"), true);
                                        if (!active) {
                                            auth().signOut();
                                            postError(callback, "Your account has been deactivated by an Administrator.");
                                            return;
                                        }
                                        if (!approved) {
                                            auth().signOut();
                                            postError(callback, "Your staff account is pending Administrator approval.");
                                            return;
                                        }
                                    }

                                    if (!doc.exists()) {
                                        db().collection(COL_DELETED_STAFF).document(uid).get()
                                                .addOnSuccessListener(delDoc -> {
                                                    if (delDoc.exists()) {
                                                        auth().signOut();
                                                        postError(callback, "This account has been removed by an Administrator.");
                                                        return;
                                                    }
                                                    long ts = System.currentTimeMillis();
                                                    Map<String, Object> staffDoc = new HashMap<>();
                                                    staffDoc.put("uid", uid);
                                                    staffDoc.put("name", name);
                                                    staffDoc.put("email", resolvedEmail);
                                                    staffDoc.put("role", role);
                                                    staffDoc.put("phone", "");
                                                    staffDoc.put("shift", "Morning");
                                                    staffDoc.put("active", true);
                                                    staffDoc.put("approved", true);
                                                    staffDoc.put("createdAt", ts);
                                                    staffDoc.put("updatedAt", ts);
                                                    db().collection(COL_STAFF).document(uid).set(staffDoc)
                                                            .addOnSuccessListener(unused -> {
                                                                try {
                                                                    postSuccess(callback, buildAuthJson(uid, name, resolvedEmail, role));
                                                                } catch (JSONException e) {
                                                                    postError(callback, errorMessage(e, "Failed to load staff profile."));
                                                                }
                                                            })
                                                            .addOnFailureListener(e -> postError(
                                                                    callback,
                                                                    "Signed in, but Firestore write failed: "
                                                                            + errorMessage(e, "Permission denied.")
                                                            ));
                                                })
                                                .addOnFailureListener(e -> postError(
                                                        callback,
                                                        errorMessage(e, "Failed to verify account status.")
                                                ));
                                        return;
                                    }

                                    postSuccess(callback, buildAuthJson(uid, name, resolvedEmail, role));
                                } catch (Exception e) {
                                    postError(callback, errorMessage(e, "Failed to load staff profile."));
                                }
                            })
                            .addOnFailureListener(e -> {
                                try {
                                    String fallbackName = user.getDisplayName() != null
                                            ? user.getDisplayName()
                                            : cleanedEmail.split("@")[0];
                                    postSuccess(callback, buildAuthJson(uid, fallbackName, cleanedEmail, "Café Staff"));
                                } catch (Exception ex) {
                                    postError(callback, errorMessage(e, "Failed to load staff profile."));
                                }
                            });
                })
                .addOnFailureListener(e -> postError(callback, errorMessage(e, "Invalid email or password.")));
    }

    public static void register(
            String name,
            String email,
            String password,
            String role,
            Callback<JSONObject> callback
    ) {
        String cleanedName = name != null ? name.trim() : "";
        String cleanedEmail = email != null ? email.trim().toLowerCase(Locale.ROOT) : "";
        String cleanedRole = (role != null && !role.trim().isEmpty()) ? role.trim() : "Café Staff";

        auth().createUserWithEmailAndPassword(cleanedEmail, password)
                .addOnSuccessListener(authResult -> {
                    FirebaseUser user = authResult.getUser();
                    if (user == null) {
                        postError(callback, "Account created but user is unavailable.");
                        return;
                    }
                    UserProfileChangeRequest profileUpdate = new UserProfileChangeRequest.Builder()
                            .setDisplayName(cleanedName)
                            .build();

                    String uid = user.getUid();
                    long ts = System.currentTimeMillis();
                    Map<String, Object> staffDoc = new HashMap<>();
                    staffDoc.put("uid", uid);
                    staffDoc.put("name", cleanedName);
                    staffDoc.put("email", cleanedEmail);
                    staffDoc.put("role", cleanedRole);
                    staffDoc.put("phone", "");
                    staffDoc.put("shift", "Morning");
                    staffDoc.put("active", true);
                    staffDoc.put("approved", true);
                    staffDoc.put("createdAt", ts);
                    staffDoc.put("updatedAt", ts);

                    user.updateProfile(profileUpdate)
                            .addOnCompleteListener(profileTask ->
                                    user.getIdToken(false).addOnCompleteListener(tokenTask ->
                                            db().collection(COL_STAFF).document(uid).set(staffDoc)
                                                    .addOnSuccessListener(unused -> {
                                                        try {
                                                            postSuccess(callback, buildAuthJson(uid, cleanedName, cleanedEmail, cleanedRole));
                                                        } catch (JSONException e) {
                                                            postError(callback, errorMessage(e, "Failed to create account."));
                                                        }
                                                    })
                                                    .addOnFailureListener(e -> postError(
                                                            callback,
                                                            "Account created in Auth, but Firestore save failed: "
                                                                    + errorMessage(e, "Permission denied.")
                                                    ))
                                    )
                            );
                })
                .addOnFailureListener(e -> postError(callback, errorMessage(e, "Could not create account.")));
    }

    public static void refreshSession(
            String refreshToken,
            Callback<JSONObject> callback
    ) {
        verifySession(callback);
    }

    public static void verifySession(Callback<JSONObject> callback) {
        FirebaseUser user = auth().getCurrentUser();
        if (user == null) {
            postError(callback, "No active Firebase session.");
            return;
        }
        String uid = user.getUid();
        String fallbackEmail = user.getEmail() != null ? user.getEmail() : "";
        String fallbackName = user.getDisplayName() != null ? user.getDisplayName() : "";

        db().collection(COL_STAFF).document(uid).get()
                .addOnSuccessListener(doc -> {
                    if (!doc.exists()) {
                        db().collection(COL_DELETED_STAFF).document(uid).get()
                                .addOnSuccessListener(delDoc -> {
                                    if (delDoc.exists()) {
                                        auth().signOut();
                                        postError(callback, "This account has been removed by an Administrator.");
                                        return;
                                    }
                                    try {
                                        postSuccess(callback, buildAuthJson(uid, fallbackName, fallbackEmail, "Café Staff"));
                                    } catch (JSONException e) {
                                        postError(callback, errorMessage(e, "Failed to verify session."));
                                    }
                                })
                                .addOnFailureListener(e -> postError(callback, errorMessage(e, "Failed to verify session.")));
                        return;
                    }
                    boolean active = toBool(doc.get("active"), true);
                    boolean approved = toBool(doc.get("approved"), true);
                    if (!active) {
                        auth().signOut();
                        postError(callback, "Your account has been deactivated by an Administrator.");
                        return;
                    }
                    if (!approved) {
                        auth().signOut();
                        postError(callback, "Your staff account is pending Administrator approval.");
                        return;
                    }
                    try {
                        String name = toStr(doc.get("name"), fallbackName);
                        String email = toStr(doc.get("email"), fallbackEmail);
                        String role = toStr(doc.get("role"), "Café Staff");
                        postSuccess(callback, buildAuthJson(uid, name, email, role));
                    } catch (JSONException e) {
                        postError(callback, errorMessage(e, "Failed to verify session."));
                    }
                })
                .addOnFailureListener(e -> postError(callback, errorMessage(e, "Failed to verify session.")));
    }

    public static void fetchStaffProfile(Callback<JSONObject> callback) {
        FirebaseUser user = auth().getCurrentUser();
        if (user == null) {
            postError(callback, "Not signed in.");
            return;
        }
        String uid = user.getUid();
        db().collection(COL_STAFF).document(uid).get()
                .addOnSuccessListener(doc -> {
                    try {
                        JSONObject res = new JSONObject();
                        res.put("uid", uid);
                        res.put("name", doc.exists() ? toStr(doc.get("name"), user.getDisplayName()) : user.getDisplayName());
                        res.put("email", doc.exists() ? toStr(doc.get("email"), user.getEmail()) : user.getEmail());
                        res.put("role", doc.exists() ? toStr(doc.get("role"), "Café Staff") : "Café Staff");
                        postSuccess(callback, res);
                    } catch (JSONException e) {
                        postError(callback, errorMessage(e, "Failed to load profile."));
                    }
                })
                .addOnFailureListener(e -> postError(callback, errorMessage(e, "Failed to load profile.")));
    }

    public static void updateStaffProfile(
            String name, String role, Callback<JSONObject> callback
    ) {
        FirebaseUser user = auth().getCurrentUser();
        if (user == null) {
            postError(callback, "Not signed in.");
            return;
        }
        String uid = user.getUid();
        String cleanedName = name != null ? name.trim() : "";
        String cleanedRole = role != null ? role.trim() : "Café Staff";

        UserProfileChangeRequest profileUpdate = new UserProfileChangeRequest.Builder()
                .setDisplayName(cleanedName)
                .build();
        user.updateProfile(profileUpdate);

        Map<String, Object> updates = new HashMap<>();
        updates.put("uid", uid);
        updates.put("name", cleanedName);
        updates.put("email", user.getEmail() != null ? user.getEmail() : "");
        updates.put("role", cleanedRole);
        updates.put("updatedAt", System.currentTimeMillis());

        db().collection(COL_STAFF).document(uid)
                .set(updates, com.google.firebase.firestore.SetOptions.merge())
                .addOnSuccessListener(unused -> {
                    try {
                        JSONObject res = new JSONObject();
                        res.put("uid", uid);
                        res.put("name", cleanedName);
                        res.put("email", user.getEmail() != null ? user.getEmail() : "");
                        res.put("role", cleanedRole);
                        postSuccess(callback, res);
                    } catch (JSONException e) {
                        postError(callback, errorMessage(e, "Failed to update profile."));
                    }
                })
                .addOnFailureListener(e -> postError(callback, errorMessage(e, "Failed to update profile.")));
    }

    public static void logoutStaff(Callback<JSONObject> callback) {
        auth().signOut();
        try {
            JSONObject res = new JSONObject();
            res.put("message", "Signed out successfully.");
            postSuccess(callback, res);
        } catch (JSONException e) {
            postSuccess(callback, new JSONObject());
        }
    }

    // -------------------------------------------------------------------------
    // Administrator Dashboard & Management APIs (Firestore + FirebaseAuth)
    // -------------------------------------------------------------------------

    public static void fetchAdminDashboard(String period, Callback<JSONObject> callback) {
        Task<QuerySnapshot> ordersTask = db().collection(COL_ORDERS).get();
        Task<QuerySnapshot> staffTask = db().collection(COL_STAFF).get();
        Task<QuerySnapshot> resTask = db().collection(COL_RESERVATIONS).get();
        Task<QuerySnapshot> invTask = db().collection(COL_INVENTORY).get();
        Task<QuerySnapshot> tablesTask = db().collection(COL_TABLES).get();

        Tasks.whenAllComplete(ordersTask, staffTask, resTask, invTask, tablesTask)
                .addOnSuccessListener(tasks -> {
                    try {
                        long todayStart = startOfDayMs(0);
                        long weekStart = startOfDayMs(6);
                        long monthStart = startOfDayMs(29);
                        String normPeriod = period != null ? period.trim().toLowerCase(Locale.ROOT) : "daily";

                        List<OrderData.CafeOrder> allOrders = new ArrayList<>();
                        if (ordersTask.isSuccessful() && ordersTask.getResult() != null) {
                            for (DocumentSnapshot d : ordersTask.getResult().getDocuments()) {
                                allOrders.add(orderFromDoc(d));
                            }
                        }
                        Collections.sort(allOrders, (a, b) -> Long.compare(b.createdAt, a.createdAt));

                        double totalRevenue = 0;
                        double todayRevenue = 0;
                        double weeklyRevenue = 0;
                        double monthlyRevenue = 0;
                        int totalOrders = 0;
                        int pendingOrders = 0;
                        int preparingOrders = 0;
                        int readyOrders = 0;
                        int completedOrders = 0;
                        int cancelledOrders = 0;

                        Map<String, Integer> itemQtyMap = new HashMap<>();
                        Map<String, Double> itemRevMap = new HashMap<>();
                        JSONArray recentOrdersArr = new JSONArray();

                        // Revenue chart buckets
                        String[] chartLabels;
                        double[] chartValues;
                        long chartStartMs;
                        if ("weekly".equals(normPeriod)) {
                            chartLabels = new String[7];
                            chartValues = new double[7];
                            Calendar c = Calendar.getInstance(cafeTimeZone());
                            c.add(Calendar.DAY_OF_YEAR, -6);
                            c.set(Calendar.HOUR_OF_DAY, 0);
                            c.set(Calendar.MINUTE, 0);
                            c.set(Calendar.SECOND, 0);
                            c.set(Calendar.MILLISECOND, 0);
                            chartStartMs = c.getTimeInMillis();
                            java.text.SimpleDateFormat sdf = new java.text.SimpleDateFormat("EEE", Locale.US);
                            sdf.setTimeZone(cafeTimeZone());
                            for (int i = 0; i < 7; i++) {
                                chartLabels[i] = sdf.format(c.getTime());
                                c.add(Calendar.DAY_OF_YEAR, 1);
                            }
                        } else if ("monthly".equals(normPeriod)) {
                            chartLabels = new String[]{"Wk 1", "Wk 2", "Wk 3", "Wk 4"};
                            chartValues = new double[4];
                            chartStartMs = startOfDayMs(27);
                        } else {
                            chartLabels = new String[]{"00h", "03h", "06h", "09h", "12h", "15h", "18h", "21h"};
                            chartValues = new double[8];
                            chartStartMs = todayStart;
                        }

                        for (OrderData.CafeOrder o : allOrders) {
                            String st = o.status != null ? o.status.trim().toLowerCase(Locale.ROOT) : "";
                            if ("cancelled".equals(st)) {
                                cancelledOrders++;
                                continue;
                            }
                            totalOrders++;
                            if ("pending".equals(st)) pendingOrders++;
                            else if ("preparing".equals(st)) preparingOrders++;
                            else if ("ready".equals(st)) readyOrders++;
                            else if ("completed".equals(st)) completedOrders++;

                            if (OrderData.PAID.equalsIgnoreCase(o.paymentStatus)) {
                                totalRevenue += o.total;
                                if (o.paidAt >= todayStart) {
                                    todayRevenue += o.total;
                                }
                                if (o.paidAt >= weekStart) {
                                    weeklyRevenue += o.total;
                                }
                                if (o.paidAt >= monthStart) {
                                    monthlyRevenue += o.total;
                                }
                                if (o.paidAt >= chartStartMs) {
                                    if ("weekly".equals(normPeriod)) {
                                        int dayIdx = (int) ((o.paidAt - chartStartMs) / 86_400_000L);
                                        if (dayIdx >= 0 && dayIdx < 7) chartValues[dayIdx] += o.total;
                                    } else if ("monthly".equals(normPeriod)) {
                                        int wkIdx = (int) ((o.paidAt - chartStartMs) / (7L * 86_400_000L));
                                        if (wkIdx >= 0 && wkIdx < 4) chartValues[wkIdx] += o.total;
                                    } else {
                                        Calendar cal = Calendar.getInstance(cafeTimeZone());
                                        cal.setTimeInMillis(o.paidAt);
                                        int bucket = cal.get(Calendar.HOUR_OF_DAY) / 3;
                                        if (bucket >= 0 && bucket < 8) chartValues[bucket] += o.total;
                                    }
                                }
                            }

                            if (o.items != null) {
                                for (Map.Entry<String, Integer> entry : o.items.entrySet()) {
                                    String name = entry.getKey();
                                    int qty = entry.getValue() != null ? entry.getValue() : 0;
                                    if (qty <= 0) continue;
                                    int unitPrice = (o.itemPrices != null && o.itemPrices.containsKey(name))
                                            ? o.itemPrices.get(name) : 0;
                                    itemQtyMap.put(name, itemQtyMap.getOrDefault(name, 0) + qty);
                                    itemRevMap.put(name, itemRevMap.getOrDefault(name, 0.0) + (unitPrice * qty));
                                }
                            }

                            if (recentOrdersArr.length() < 5) {
                                recentOrdersArr.put(orderToJson(o));
                            }
                        }

                        // Best-selling items (top 5)
                        List<Map.Entry<String, Integer>> sortedBest = new ArrayList<>(itemQtyMap.entrySet());
                        Collections.sort(sortedBest, (a, b) -> Integer.compare(b.getValue(), a.getValue()));
                        JSONArray bestArr = new JSONArray();
                        for (int i = 0; i < Math.min(5, sortedBest.size()); i++) {
                            String name = sortedBest.get(i).getKey();
                            int qty = sortedBest.get(i).getValue();
                            JSONObject bObj = new JSONObject();
                            bObj.put("name", name);
                            bObj.put("quantity", qty);
                            bObj.put("revenue", Math.round(itemRevMap.getOrDefault(name, 0.0) * 100.0) / 100.0);
                            bestArr.put(bObj);
                        }

                        // Staff counts
                        int totalStaff = 0;
                        int pendingApprovals = 0;
                        if (staffTask.isSuccessful() && staffTask.getResult() != null) {
                            for (DocumentSnapshot d : staffTask.getResult().getDocuments()) {
                                totalStaff++;
                                if (!toBool(d.get("approved"), true)) {
                                    pendingApprovals++;
                                }
                            }
                        }

                        // Reservations
                        List<TableData.Reservation> reservations = new ArrayList<>();
                        int activeReservations = 0;
                        if (resTask.isSuccessful() && resTask.getResult() != null) {
                            for (DocumentSnapshot d : resTask.getResult().getDocuments()) {
                                TableData.Reservation r = reservationFromDoc(d);
                                reservations.add(r);
                                if (!"cancelled".equalsIgnoreCase(r.status)) {
                                    activeReservations++;
                                }
                            }
                        }
                        JSONArray recentResArr = new JSONArray();
                        int resStart = Math.max(0, reservations.size() - 5);
                        for (int i = reservations.size() - 1; i >= resStart; i--) {
                            TableData.Reservation r = reservations.get(i);
                            JSONObject rObj = new JSONObject();
                            rObj.put("id", r.id != null ? r.id : "");
                            rObj.put("tableName", r.tableName);
                            rObj.put("customerName", r.customerName);
                            rObj.put("guests", r.guests);
                            rObj.put("date", r.date);
                            rObj.put("startTime", r.startTime);
                            rObj.put("status", r.status);
                            recentResArr.put(rObj);
                        }

                        // Inventory alerts
                        int lowStockCount = 0;
                        JSONArray invAlertsArr = new JSONArray();
                        if (invTask.isSuccessful() && invTask.getResult() != null) {
                            for (DocumentSnapshot d : invTask.getResult().getDocuments()) {
                                InventoryData.InventoryItem item = inventoryFromDoc(d);
                                if (item.quantity <= item.minimumStock) {
                                    lowStockCount++;
                                    if (invAlertsArr.length() < 6) {
                                        JSONObject aObj = new JSONObject();
                                        aObj.put("name", item.name);
                                        aObj.put("quantity", item.quantity);
                                        aObj.put("unit", item.unit);
                                        aObj.put("minimumStock", item.minimumStock);
                                        invAlertsArr.put(aObj);
                                    }
                                }
                            }
                        }

                        JSONArray labelsArr = new JSONArray();
                        JSONArray valuesArr = new JSONArray();
                        for (int i = 0; i < chartLabels.length; i++) {
                            labelsArr.put(chartLabels[i]);
                            valuesArr.put(Math.round(chartValues[i] * 100.0) / 100.0);
                        }

                        int availableTables = 0;
                        int occupiedTables = 0;
                        int reservedTables = 0;
                        if (tablesTask.isSuccessful() && tablesTask.getResult() != null) {
                            for (DocumentSnapshot d : tablesTask.getResult().getDocuments()) {
                                String st = toStr(d.get("status"), "Available").trim().toLowerCase(Locale.ROOT);
                                if ("occupied".equals(st)) occupiedTables++;
                                else if ("reserved".equals(st)) reservedTables++;
                                else availableTables++;
                            }
                        }

                        JSONObject resp = new JSONObject();
                        resp.put("totalRevenue", Math.round(totalRevenue * 100.0) / 100.0);
                        resp.put("todayRevenue", Math.round(todayRevenue * 100.0) / 100.0);
                        resp.put("weeklyRevenue", Math.round(weeklyRevenue * 100.0) / 100.0);
                        resp.put("monthlyRevenue", Math.round(monthlyRevenue * 100.0) / 100.0);
                        resp.put("totalOrders", totalOrders);
                        resp.put("pendingOrders", pendingOrders);
                        resp.put("preparingOrders", preparingOrders);
                        resp.put("readyOrders", readyOrders);
                        resp.put("completedOrders", completedOrders);
                        resp.put("cancelledOrders", cancelledOrders);
                        resp.put("totalStaff", totalStaff);
                        resp.put("pendingApprovals", pendingApprovals);
                        resp.put("totalReservations", activeReservations);
                        resp.put("availableTables", availableTables);
                        resp.put("occupiedTables", occupiedTables);
                        resp.put("reservedTables", reservedTables);
                        resp.put("lowStockCount", lowStockCount);
                        resp.put("chartLabels", labelsArr);
                        resp.put("chartValues", valuesArr);
                        resp.put("bestSellingItems", bestArr);
                        resp.put("recentOrders", recentOrdersArr);
                        resp.put("recentReservations", recentResArr);
                        resp.put("inventoryAlerts", invAlertsArr);
                        postSuccess(callback, resp);
                    } catch (Exception e) {
                        postError(callback, errorMessage(e, "Failed to load admin dashboard."));
                    }
                })
                .addOnFailureListener(e -> postError(callback, errorMessage(e, "Failed to load admin dashboard.")));
    }

    public static void fetchAllStaff(Callback<List<AdminModels.StaffMember>> callback) {
        db().collection(COL_STAFF).get()
                .addOnSuccessListener(snap -> {
                    List<AdminModels.StaffMember> list = new ArrayList<>();
                    for (DocumentSnapshot doc : snap.getDocuments()) {
                        Map<String, Object> d = doc.getData();
                        if (d == null) d = Collections.emptyMap();
                        list.add(new AdminModels.StaffMember(
                                doc.getId(),
                                toStr(d.get("name"), ""),
                                toStr(d.get("email"), ""),
                                toStr(d.get("role"), "Café Staff"),
                                toStr(d.get("phone"), ""),
                                toStr(d.get("shift"), "Morning"),
                                toBool(d.get("active"), true),
                                toBool(d.get("approved"), true),
                                toLong(d.get("createdAt"), 0)
                        ));
                    }
                    Collections.sort(list, (a, b) -> a.name.compareToIgnoreCase(b.name));
                    postSuccess(callback, list);
                })
                .addOnFailureListener(e -> postError(callback, errorMessage(e, "Failed to load staff list.")));
    }

    public static void createStaffMember(
            Context context,
            String name,
            String email,
            String password,
            String role,
            String phone,
            String shift,
            Callback<AdminModels.StaffMember> callback
    ) {
        String cleanedName = name != null ? name.trim() : "";
        String cleanedEmail = email != null ? email.trim().toLowerCase(Locale.ROOT) : "";
        String cleanedRole = (role != null && !role.trim().isEmpty()) ? role.trim() : "Café Staff";
        String cleanedPhone = phone != null ? phone.trim() : "";
        String cleanedShift = (shift != null && !shift.trim().isEmpty()) ? shift.trim() : "Morning";

        // Use a secondary FirebaseApp so creating a staff Auth user does NOT sign out the Admin
        FirebaseApp secondaryApp;
        try {
            secondaryApp = FirebaseApp.getInstance("AdminStaffCreator");
        } catch (IllegalStateException ex) {
            FirebaseApp defaultApp = FirebaseApp.getInstance();
            secondaryApp = FirebaseApp.initializeApp(
                    context.getApplicationContext(),
                    defaultApp.getOptions(),
                    "AdminStaffCreator"
            );
        }

        FirebaseAuth secondaryAuth = FirebaseAuth.getInstance(secondaryApp);
        secondaryAuth.createUserWithEmailAndPassword(cleanedEmail, password)
                .addOnSuccessListener(authResult -> {
                    FirebaseUser newUser = authResult.getUser();
                    if (newUser == null) {
                        secondaryAuth.signOut();
                        postError(callback, "Failed to create staff user.");
                        return;
                    }
                    String uid = newUser.getUid();
                    secondaryAuth.signOut();

                    long ts = System.currentTimeMillis();
                    Map<String, Object> staffDoc = new HashMap<>();
                    staffDoc.put("uid", uid);
                    staffDoc.put("name", cleanedName);
                    staffDoc.put("email", cleanedEmail);
                    staffDoc.put("role", cleanedRole);
                    staffDoc.put("phone", cleanedPhone);
                    staffDoc.put("shift", cleanedShift);
                    staffDoc.put("active", true);
                    staffDoc.put("approved", true);
                    staffDoc.put("createdAt", ts);
                    staffDoc.put("updatedAt", ts);

                    db().collection(COL_STAFF).document(uid).set(staffDoc)
                            .addOnSuccessListener(unused -> postSuccess(
                                    callback,
                                    new AdminModels.StaffMember(
                                            uid, cleanedName, cleanedEmail, cleanedRole,
                                            cleanedPhone, cleanedShift, true, true, ts
                                    )
                            ))
                            .addOnFailureListener(e -> postError(callback, errorMessage(e, "Failed to save staff record.")));
                })
                .addOnFailureListener(e -> postError(callback, errorMessage(e, "Failed to create staff account.")));
    }

    public static void updateStaffMember(
            String uid,
            String name,
            String role,
            String phone,
            String shift,
            boolean active,
            boolean approved,
            Callback<JSONObject> callback
    ) {
        if (uid == null || uid.isEmpty()) {
            postError(callback, "Missing staff ID.");
            return;
        }
        Map<String, Object> updates = new HashMap<>();
        updates.put("name", name != null ? name.trim() : "");
        updates.put("role", role != null ? role.trim() : "Café Staff");
        updates.put("phone", phone != null ? phone.trim() : "");
        updates.put("shift", shift != null ? shift.trim() : "Morning");
        updates.put("active", active);
        updates.put("approved", approved);
        updates.put("updatedAt", System.currentTimeMillis());

        db().collection(COL_STAFF).document(uid).update(updates)
                .addOnSuccessListener(unused -> postSuccess(callback, new JSONObject()))
                .addOnFailureListener(e -> postError(callback, errorMessage(e, "Failed to update staff member.")));
    }

    public static void deleteStaffMember(String uid, Callback<JSONObject> callback) {
        if (uid == null || uid.isEmpty()) {
            postError(callback, "Missing staff ID.");
            return;
        }
        Map<String, Object> deletedMarker = new HashMap<>();
        deletedMarker.put("deletedAt", System.currentTimeMillis());
        db().collection(COL_DELETED_STAFF).document(uid).set(deletedMarker)
                .addOnSuccessListener(u -> db().collection(COL_STAFF).document(uid).delete()
                        .addOnSuccessListener(unused -> postSuccess(callback, new JSONObject()))
                        .addOnFailureListener(e -> postError(callback, errorMessage(e, "Failed to delete staff record."))))
                .addOnFailureListener(e -> postError(callback, errorMessage(e, "Failed to delete staff record.")));
    }

    public static void sendStaffPasswordReset(String email, Callback<JSONObject> callback) {
        if (email == null || email.trim().isEmpty()) {
            postError(callback, "Staff email is required.");
            return;
        }
        auth().sendPasswordResetEmail(email.trim().toLowerCase(Locale.ROOT))
                .addOnSuccessListener(unused -> postSuccess(callback, new JSONObject()))
                .addOnFailureListener(e -> postError(callback, errorMessage(e, "Failed to send reset email.")));
    }

    public static void toggleMenuItemAvailability(
            String itemId, boolean available, Callback<JSONObject> callback
    ) {
        if (itemId == null || itemId.isEmpty()) {
            postError(callback, "Missing menu item ID.");
            return;
        }
        Map<String, Object> updates = new HashMap<>();
        updates.put("available", available);
        updates.put("updatedAt", System.currentTimeMillis());

        db().collection(COL_MENU).document(itemId).update(updates)
                .addOnSuccessListener(unused -> postSuccess(callback, new JSONObject()))
                .addOnFailureListener(e -> postError(callback, errorMessage(e, "Failed to update item availability.")));
    }

    public static void fetchStaffOrderCount(String staffUid, Callback<Integer> callback) {
        if (staffUid == null || staffUid.isEmpty()) {
            postSuccess(callback, 0);
            return;
        }
        db().collection(COL_ORDERS).whereEqualTo("staffUid", staffUid).get()
                .addOnSuccessListener(snap -> postSuccess(callback, snap.size()))
                .addOnFailureListener(e -> postSuccess(callback, 0));
    }

    public static void fetchAdminReport(
            long startMs,
            long endMs,
            boolean multiDay,
            Callback<JSONObject> callback
    ) {
        Task<QuerySnapshot> ordersTask = db().collection(COL_ORDERS).get();
        Task<QuerySnapshot> menuTask = db().collection(COL_MENU).get();
        Task<QuerySnapshot> invTask = db().collection(COL_INVENTORY).get();
        Task<QuerySnapshot> shortageTask = db().collection(COL_SHORTAGE_REPORTS).get();
        Task<QuerySnapshot> staffTask = db().collection(COL_STAFF).get();

        Tasks.whenAllComplete(ordersTask, menuTask, invTask, shortageTask, staffTask)
                .addOnSuccessListener(tasks -> {
                    try {
                        int totalOrders = 0;
                        int completedOrders = 0;
                        int cancelledOrders = 0;
                        double totalRevenue = 0;

                        Map<String, Integer> itemQty = new HashMap<>();
                        Map<String, Double> itemRev = new HashMap<>();
                        Map<String, Integer> staffOrders = new HashMap<>();
                        Map<String, Double> staffRevenue = new HashMap<>();

                        // Chart buckets: 7 daily buckets if multiDay, else 8 x 3-hour buckets
                        String[] chartLabels;
                        double[] chartValues;
                        long bucketSpanMs = Math.max(1L, endMs - startMs + 1L);
                        if (multiDay) {
                            int numBuckets = 7;
                            chartLabels = new String[numBuckets];
                            chartValues = new double[numBuckets];
                            long step = Math.max(1L, bucketSpanMs / numBuckets);
                            java.text.SimpleDateFormat sdf = new java.text.SimpleDateFormat("dd/MM", Locale.US);
                            sdf.setTimeZone(cafeTimeZone());
                            for (int i = 0; i < numBuckets; i++) {
                                chartLabels[i] = sdf.format(new java.util.Date(startMs + i * step));
                            }
                        } else {
                            chartLabels = new String[]{"00h", "03h", "06h", "09h", "12h", "15h", "18h", "21h"};
                            chartValues = new double[8];
                        }

                        if (ordersTask.isSuccessful() && ordersTask.getResult() != null) {
                            for (DocumentSnapshot d : ordersTask.getResult().getDocuments()) {
                                OrderData.CafeOrder o = orderFromDoc(d);
                                String staffUid = toStr(d.get("staffUid"), "");
                                String st = o.status != null ? o.status.trim().toLowerCase(Locale.ROOT) : "";

                                if (o.createdAt >= startMs && o.createdAt <= endMs) {
                                    if ("cancelled".equals(st)) {
                                        cancelledOrders++;
                                    } else {
                                        totalOrders++;
                                        if ("completed".equals(st)) completedOrders++;
                                        if (!staffUid.isEmpty()) {
                                            staffOrders.put(staffUid, staffOrders.getOrDefault(staffUid, 0) + 1);
                                        }
                                        if (o.items != null) {
                                            for (Map.Entry<String, Integer> e : o.items.entrySet()) {
                                                String n = e.getKey();
                                                int q = e.getValue() != null ? e.getValue() : 0;
                                                if (q <= 0) continue;
                                                int price = (o.itemPrices != null && o.itemPrices.containsKey(n))
                                                        ? o.itemPrices.get(n) : 0;
                                                itemQty.put(n, itemQty.getOrDefault(n, 0) + q);
                                                itemRev.put(n, itemRev.getOrDefault(n, 0.0) + price * q);
                                            }
                                        }
                                    }
                                }

                                if (!"cancelled".equals(st)
                                        && OrderData.PAID.equalsIgnoreCase(o.paymentStatus)
                                        && o.paidAt >= startMs && o.paidAt <= endMs) {
                                    totalRevenue += o.total;
                                    if (!staffUid.isEmpty()) {
                                        staffRevenue.put(staffUid, staffRevenue.getOrDefault(staffUid, 0.0) + o.total);
                                    }
                                    if (multiDay) {
                                        int idx = (int) (((o.paidAt - startMs) * 7L) / bucketSpanMs);
                                        if (idx >= 0 && idx < 7) chartValues[idx] += o.total;
                                    } else {
                                        Calendar cal = Calendar.getInstance(cafeTimeZone());
                                        cal.setTimeInMillis(o.paidAt);
                                        int b = cal.get(Calendar.HOUR_OF_DAY) / 3;
                                        if (b >= 0 && b < 8) chartValues[b] += o.total;
                                    }
                                }
                            }
                        }

                        // Include all menu items so low-performing items (0 sales) are visible
                        if (menuTask.isSuccessful() && menuTask.getResult() != null) {
                            for (DocumentSnapshot d : menuTask.getResult().getDocuments()) {
                                String mName = toStr(d.get("name"), "");
                                if (!mName.isEmpty() && !itemQty.containsKey(mName)) {
                                    itemQty.put(mName, 0);
                                    itemRev.put(mName, 0.0);
                                }
                            }
                        }

                        List<Map.Entry<String, Integer>> sortedItems = new ArrayList<>(itemQty.entrySet());
                        Collections.sort(sortedItems, (a, b) -> Integer.compare(b.getValue(), a.getValue()));

                        JSONArray bestArr = new JSONArray();
                        for (int i = 0; i < Math.min(5, sortedItems.size()); i++) {
                            String n = sortedItems.get(i).getKey();
                            JSONObject obj = new JSONObject();
                            obj.put("name", n);
                            obj.put("quantity", sortedItems.get(i).getValue());
                            obj.put("revenue", Math.round(itemRev.getOrDefault(n, 0.0) * 100.0) / 100.0);
                            bestArr.put(obj);
                        }

                        JSONArray lowArr = new JSONArray();
                        for (int i = sortedItems.size() - 1; i >= Math.max(0, sortedItems.size() - 5); i--) {
                            String n = sortedItems.get(i).getKey();
                            JSONObject obj = new JSONObject();
                            obj.put("name", n);
                            obj.put("quantity", sortedItems.get(i).getValue());
                            obj.put("revenue", Math.round(itemRev.getOrDefault(n, 0.0) * 100.0) / 100.0);
                            lowArr.put(obj);
                        }

                        int lowStockCount = 0;
                        int criticalStockCount = 0;
                        if (invTask.isSuccessful() && invTask.getResult() != null) {
                            for (DocumentSnapshot d : invTask.getResult().getDocuments()) {
                                InventoryData.InventoryItem item = inventoryFromDoc(d);
                                if (item.quantity <= item.minimumStock) {
                                    lowStockCount++;
                                    if (item.minimumStock > 0 && item.quantity <= item.minimumStock * 0.5) {
                                        criticalStockCount++;
                                    }
                                }
                            }
                        }

                        int pendingShortages = 0;
                        int resolvedShortages = 0;
                        if (shortageTask.isSuccessful() && shortageTask.getResult() != null) {
                            for (DocumentSnapshot d : shortageTask.getResult().getDocuments()) {
                                if ("Resolved".equalsIgnoreCase(toStr(d.get("status"), ""))) {
                                    resolvedShortages++;
                                } else {
                                    pendingShortages++;
                                }
                            }
                        }

                        Map<String, String> staffNames = new HashMap<>();
                        if (staffTask.isSuccessful() && staffTask.getResult() != null) {
                            for (DocumentSnapshot d : staffTask.getResult().getDocuments()) {
                                staffNames.put(d.getId(), toStr(d.get("name"), toStr(d.get("email"), d.getId())));
                            }
                        }

                        JSONArray staffPerfArr = new JSONArray();
                        for (Map.Entry<String, Integer> entry : staffOrders.entrySet()) {
                            String uid = entry.getKey();
                            JSONObject sObj = new JSONObject();
                            sObj.put("name", staffNames.getOrDefault(uid, uid));
                            sObj.put("orders", entry.getValue());
                            sObj.put("revenue", Math.round(staffRevenue.getOrDefault(uid, 0.0) * 100.0) / 100.0);
                            staffPerfArr.put(sObj);
                        }

                        JSONArray labelsArr = new JSONArray();
                        JSONArray valuesArr = new JSONArray();
                        for (int i = 0; i < chartLabels.length; i++) {
                            labelsArr.put(chartLabels[i]);
                            valuesArr.put(Math.round(chartValues[i] * 100.0) / 100.0);
                        }

                        JSONObject resp = new JSONObject();
                        resp.put("totalRevenue", Math.round(totalRevenue * 100.0) / 100.0);
                        resp.put("totalOrders", totalOrders);
                        resp.put("completedOrders", completedOrders);
                        resp.put("cancelledOrders", cancelledOrders);
                        resp.put("lowStockCount", lowStockCount);
                        resp.put("criticalStockCount", criticalStockCount);
                        resp.put("pendingShortages", pendingShortages);
                        resp.put("resolvedShortages", resolvedShortages);
                        resp.put("chartLabels", labelsArr);
                        resp.put("chartValues", valuesArr);
                        resp.put("bestSellingItems", bestArr);
                        resp.put("lowPerformingItems", lowArr);
                        resp.put("staffPerformance", staffPerfArr);
                        postSuccess(callback, resp);
                    } catch (Exception e) {
                        postError(callback, errorMessage(e, "Failed to build administrator report."));
                    }
                })
                .addOnFailureListener(e -> postError(callback, errorMessage(e, "Failed to load report data.")));
    }

    public static void fetchShortageReports(Callback<List<AdminModels.ShortageReport>> callback) {
        db().collection(COL_SHORTAGE_REPORTS).get()
                .addOnSuccessListener(snap -> {
                    List<AdminModels.ShortageReport> list = new ArrayList<>();
                    for (DocumentSnapshot doc : snap.getDocuments()) {
                        Map<String, Object> d = doc.getData();
                        if (d == null) d = Collections.emptyMap();
                        list.add(new AdminModels.ShortageReport(
                                doc.getId(),
                                toStr(d.get("itemName"), ""),
                                toDouble(d.get("currentQuantity"), 0),
                                toStr(d.get("unit"), "pieces"),
                                toDouble(d.get("requestedQuantity"), 0),
                                toStr(d.get("notes"), ""),
                                toStr(d.get("status"), "Pending"),
                                toStr(d.get("reportedBy"), "Staff"),
                                toStr(d.get("resolutionNotes"), ""),
                                toLong(d.get("createdAt"), 0),
                                toLong(d.get("resolvedAt"), 0)
                        ));
                    }
                    Collections.sort(list, (a, b) -> Long.compare(b.createdAt, a.createdAt));
                    postSuccess(callback, list);
                })
                .addOnFailureListener(e -> postError(callback, errorMessage(e, "Failed to load shortage reports.")));
    }

    public static void createShortageReport(
            String itemName,
            double currentQty,
            String unit,
            double requestedQty,
            String notes,
            Callback<AdminModels.ShortageReport> callback
    ) {
        long ts = System.currentTimeMillis();
        FirebaseUser user = auth().getCurrentUser();
        String reporter = (user != null && user.getDisplayName() != null && !user.getDisplayName().isEmpty())
                ? user.getDisplayName()
                : (user != null && user.getEmail() != null ? user.getEmail() : "Administrator");

        Map<String, Object> data = new HashMap<>();
        data.put("itemName", itemName != null ? itemName.trim() : "");
        data.put("currentQuantity", currentQty);
        data.put("unit", unit != null ? unit.trim() : "pieces");
        data.put("requestedQuantity", requestedQty);
        data.put("notes", notes != null ? notes.trim() : "");
        data.put("status", "Pending");
        data.put("reportedBy", reporter);
        data.put("resolutionNotes", "");
        data.put("createdAt", ts);
        data.put("resolvedAt", 0L);

        db().collection(COL_SHORTAGE_REPORTS).add(data)
                .addOnSuccessListener(ref -> postSuccess(
                        callback,
                        new AdminModels.ShortageReport(
                                ref.getId(),
                                toStr(data.get("itemName"), ""),
                                currentQty,
                                toStr(data.get("unit"), "pieces"),
                                requestedQty,
                                toStr(data.get("notes"), ""),
                                "Pending",
                                reporter,
                                "",
                                ts,
                                0L
                        )
                ))
                .addOnFailureListener(e -> postError(callback, errorMessage(e, "Failed to create shortage report.")));
    }

    public static void resolveShortageReport(
            String reportId, String resolutionNotes, Callback<JSONObject> callback
    ) {
        if (reportId == null || reportId.isEmpty()) {
            postError(callback, "Missing report ID.");
            return;
        }
        long now = System.currentTimeMillis();
        Map<String, Object> updates = new HashMap<>();
        updates.put("status", "Resolved");
        updates.put("resolutionNotes", resolutionNotes != null ? resolutionNotes.trim() : "");
        updates.put("resolvedAt", now);

        db().collection(COL_SHORTAGE_REPORTS).document(reportId).update(updates)
                .addOnSuccessListener(unused -> postSuccess(callback, new JSONObject()))
                .addOnFailureListener(e -> postError(callback, errorMessage(e, "Failed to resolve shortage report.")));
    }

    public static void changeAdminPassword(
            String currentPassword,
            String newPassword,
            Callback<JSONObject> callback
    ) {
        FirebaseUser user = auth().getCurrentUser();
        if (user == null || user.getEmail() == null) {
            postError(callback, "Not signed in.");
            return;
        }
        AuthCredential credential = EmailAuthProvider.getCredential(user.getEmail(), currentPassword);
        user.reauthenticate(credential)
                .addOnSuccessListener(unused -> user.updatePassword(newPassword)
                        .addOnSuccessListener(u -> postSuccess(callback, new JSONObject()))
                        .addOnFailureListener(e -> postError(callback, errorMessage(e, "Failed to update password."))))
                .addOnFailureListener(e -> postError(callback, errorMessage(e, "Current password is incorrect.")));
    }

    public static void answerAdminBusinessQuestion(
            String question, Callback<String> callback
    ) {
        String q = question != null ? question.trim().toLowerCase(Locale.ROOT) : "";
        Task<QuerySnapshot> ordersTask = db().collection(COL_ORDERS).get();
        Task<QuerySnapshot> invTask = db().collection(COL_INVENTORY).get();
        Task<QuerySnapshot> menuTask = db().collection(COL_MENU).get();
        Task<QuerySnapshot> resTask = db().collection(COL_RESERVATIONS).get();

        Tasks.whenAllComplete(ordersTask, invTask, menuTask, resTask)
                .addOnSuccessListener(tasks -> {
                    long todayStart = startOfDayMs(0);
                    long thisWeekStart = startOfDayMs(6);
                    long lastWeekStart = startOfDayMs(13);
                    long lastWeekEnd = endOfDayMs(7);
                    long monthStart = startOfDayMs(29);

                    java.text.SimpleDateFormat dayFmt = new java.text.SimpleDateFormat("yyyy-MM-dd", Locale.US);
                    dayFmt.setTimeZone(cafeTimeZone());
                    String todayDateStr = dayFmt.format(new java.util.Date());

                    int todayOrders = 0;
                    int pendingOrders = 0;
                    int completedOrders = 0;
                    int paidOrdersCount = 0;

                    double todayRevenue = 0;
                    double thisWeekRevenue = 0;
                    double lastWeekRevenue = 0;
                    double monthRevenue = 0;
                    double totalPaidRevenue = 0;

                    Map<String, Double> dailyRevMap = new HashMap<>();
                    Map<String, Integer> itemQty = new HashMap<>();
                    Map<String, Double> itemRev = new HashMap<>();

                    if (ordersTask.isSuccessful() && ordersTask.getResult() != null) {
                        for (DocumentSnapshot d : ordersTask.getResult().getDocuments()) {
                            OrderData.CafeOrder o = orderFromDoc(d);
                            String st = o.status != null ? o.status.trim().toLowerCase(Locale.ROOT) : "";
                            if ("cancelled".equals(st)) continue;

                            if ("pending".equals(st)) pendingOrders++;
                            if ("completed".equals(st)) completedOrders++;
                            if (o.createdAt >= todayStart) todayOrders++;

                            if (o.items != null) {
                                for (Map.Entry<String, Integer> e : o.items.entrySet()) {
                                    String name = e.getKey();
                                    int qty = e.getValue() != null ? e.getValue() : 0;
                                    if (qty <= 0) continue;
                                    int price = (o.itemPrices != null && o.itemPrices.containsKey(name))
                                            ? o.itemPrices.get(name) : 0;
                                    itemQty.put(name, itemQty.getOrDefault(name, 0) + qty);
                                    itemRev.put(name, itemRev.getOrDefault(name, 0.0) + (price * qty));
                                }
                            }

                            if (OrderData.PAID.equalsIgnoreCase(o.paymentStatus) && o.paidAt > 0) {
                                paidOrdersCount++;
                                totalPaidRevenue += o.total;
                                if (o.paidAt >= todayStart) todayRevenue += o.total;
                                if (o.paidAt >= thisWeekStart) thisWeekRevenue += o.total;
                                if (o.paidAt >= lastWeekStart && o.paidAt <= lastWeekEnd) lastWeekRevenue += o.total;
                                if (o.paidAt >= monthStart) monthRevenue += o.total;

                                String dKey = dayFmt.format(new java.util.Date(o.paidAt));
                                dailyRevMap.put(dKey, dailyRevMap.getOrDefault(dKey, 0.0) + o.total);
                            }
                        }
                    }

                    if (menuTask.isSuccessful() && menuTask.getResult() != null) {
                        for (DocumentSnapshot d : menuTask.getResult().getDocuments()) {
                            String mName = toStr(d.get("name"), "");
                            if (!mName.isEmpty() && !itemQty.containsKey(mName)) {
                                itemQty.put(mName, 0);
                                itemRev.put(mName, 0.0);
                            }
                        }
                    }

                    List<Map.Entry<String, Integer>> sortedQty = new ArrayList<>(itemQty.entrySet());
                    Collections.sort(sortedQty, (a, b) -> Integer.compare(b.getValue(), a.getValue()));

                    List<Map.Entry<String, Double>> sortedRev = new ArrayList<>(itemRev.entrySet());
                    Collections.sort(sortedRev, (a, b) -> Double.compare(b.getValue(), a.getValue()));

                    List<String> lowStockLines = new ArrayList<>();
                    if (invTask.isSuccessful() && invTask.getResult() != null) {
                        for (DocumentSnapshot d : invTask.getResult().getDocuments()) {
                            InventoryData.InventoryItem item = inventoryFromDoc(d);
                            if (item.quantity <= item.minimumStock) {
                                lowStockLines.add(String.format(Locale.US, "• %s: %.1f %s left (min %.1f)",
                                        item.name, item.quantity, item.unit, item.minimumStock));
                            }
                        }
                    }

                    int resToday = 0;
                    Map<String, Integer> resDist = new LinkedHashMap<>();
                    if (resTask.isSuccessful() && resTask.getResult() != null) {
                        for (DocumentSnapshot d : resTask.getResult().getDocuments()) {
                            TableData.Reservation r = reservationFromDoc(d);
                            resDist.put(r.status, resDist.getOrDefault(r.status, 0) + 1);
                            if (todayDateStr.equals(r.date) && !"Cancelled".equalsIgnoreCase(r.status)) {
                                resToday++;
                            }
                        }
                    }

                    StringBuilder ans = new StringBuilder();
                    if (q.contains("compare") || q.contains("last week")) {
                        double diff = thisWeekRevenue - lastWeekRevenue;
                        ans.append(String.format(Locale.US,
                                "Weekly Comparison (Asia/Karachi):\n• Last 7 Days: Rs. %.0f\n• Previous 7 Days: Rs. %.0f\n• Change: %s by Rs. %.0f",
                                thisWeekRevenue, lastWeekRevenue, (diff >= 0 ? "Up" : "Down"), Math.abs(diff)));
                    } else if (q.contains("highest sales") || q.contains("best day") || q.contains("peak day")) {
                        if (dailyRevMap.isEmpty()) {
                            ans.append("No paid sales records exist yet to determine the highest sales day.");
                        } else {
                            String bestDay = "";
                            double bestRev = -1;
                            for (Map.Entry<String, Double> e : dailyRevMap.entrySet()) {
                                if (e.getValue() > bestRev) {
                                    bestRev = e.getValue();
                                    bestDay = e.getKey();
                                }
                            }
                            ans.append(String.format(Locale.US, "Highest Sales Day: %s with Rs. %.0f in paid revenue.", bestDay, bestRev));
                        }
                    } else if (q.contains("average order") || q.contains("avg order") || q.contains("aov")) {
                        double aov = paidOrdersCount > 0 ? (totalPaidRevenue / paidOrdersCount) : 0;
                        ans.append(paidOrdersCount == 0
                                ? "No paid orders recorded yet to compute average order value."
                                : String.format(Locale.US, "Average Paid Order Value: Rs. %.0f (across %d paid orders).", aov, paidOrdersCount));
                    } else if (q.contains("pending")) {
                        ans.append("There are currently ").append(pendingOrders).append(" pending order(s).");
                    } else if (q.contains("completed")) {
                        ans.append("There are ").append(completedOrders).append(" completed order(s) recorded.");
                    } else if (q.contains("low sales") || q.contains("least") || q.contains("worst")) {
                        if (sortedQty.isEmpty()) {
                            ans.append("No menu items found.");
                        } else {
                            ans.append("Lowest-Selling Menu Items:\n");
                            for (int i = sortedQty.size() - 1; i >= Math.max(0, sortedQty.size() - 5); i--) {
                                ans.append("• ").append(sortedQty.get(i).getKey())
                                        .append(" — ").append(sortedQty.get(i).getValue()).append(" sold\n");
                            }
                        }
                    } else if (q.contains("most revenue") || q.contains("highest revenue")) {
                        if (sortedRev.isEmpty() || sortedRev.get(0).getValue() <= 0) {
                            ans.append("No menu revenue has been recorded yet.");
                        } else {
                            ans.append("Highest-Revenue Menu Items:\n");
                            for (int i = 0; i < Math.min(5, sortedRev.size()); i++) {
                                String n = sortedRev.get(i).getKey();
                                ans.append(String.format(Locale.US, "%d. %s — Rs. %.0f (%d sold)\n",
                                        i + 1, n, sortedRev.get(i).getValue(), itemQty.getOrDefault(n, 0)));
                            }
                        }
                    } else if (q.contains("sell") || q.contains("best") || q.contains("top") || q.contains("menu")) {
                        if (sortedQty.isEmpty() || sortedQty.get(0).getValue() == 0) {
                            ans.append("No menu item sales have been recorded yet.");
                        } else {
                            ans.append("Top-Selling Menu Items:\n");
                            for (int i = 0; i < Math.min(5, sortedQty.size()); i++) {
                                String n = sortedQty.get(i).getKey();
                                ans.append(String.format(Locale.US, "%d. %s — %d sold (Rs. %.0f)\n",
                                        i + 1, n, sortedQty.get(i).getValue(), itemRev.getOrDefault(n, 0.0)));
                            }
                        }
                    } else if (q.contains("stock") || q.contains("restock") || q.contains("inventory") || q.contains("shortage")) {
                        if (lowStockLines.isEmpty()) {
                            ans.append("All inventory items are currently above minimum stock levels.");
                        } else {
                            ans.append("Items Needing Restock (").append(lowStockLines.size()).append("):\n");
                            for (String line : lowStockLines) ans.append(line).append("\n");
                        }
                    } else if (q.contains("reservation") || q.contains("booking")) {
                        if (q.contains("today")) {
                            ans.append("Active reservations scheduled for today (").append(todayDateStr).append("): ").append(resToday);
                        } else if (q.contains("confirm")) {
                            int conf = resDist.getOrDefault("Confirmed", 0) + resDist.getOrDefault("Reserved", 0);
                            ans.append("Confirmed/Reserved bookings: ").append(conf);
                        } else if (resDist.isEmpty()) {
                            ans.append("No reservations recorded yet.");
                        } else {
                            ans.append("Reservation Status Distribution: ");
                            for (Map.Entry<String, Integer> e : resDist.entrySet()) {
                                ans.append(e.getKey()).append(": ").append(e.getValue()).append("  ");
                            }
                        }
                    } else if (q.contains("month")) {
                        ans.append(String.format(Locale.US,
                                "Last 30 Days Revenue (Asia/Karachi):\n• Paid Revenue: Rs. %.0f", monthRevenue));
                    } else if (q.contains("today") || q.contains("sale") || q.contains("revenue")) {
                        ans.append(String.format(Locale.US,
                                "Today's Sales (%s, Asia/Karachi):\n• Paid Revenue: Rs. %.0f (excluding cancelled & unpaid)\n• Orders Placed Today: %d",
                                todayDateStr, todayRevenue, todayOrders));
                    } else if (q.contains("summary") || q.contains("problem") || q.contains("improve") || q.contains("perform")) {
                        ans.append(String.format(Locale.US,
                                "Business Summary (%s):\n• Today's Paid Revenue: Rs. %.0f (%d orders)\n• 30-Day Paid Revenue: Rs. %.0f\n• Observations: %d pending order(s), %d low-stock item(s).\n• Recommendation: %s",
                                todayDateStr, todayRevenue, todayOrders, monthRevenue, pendingOrders, lowStockLines.size(),
                                lowStockLines.isEmpty() ? "Promote top-selling items to grow average order value." : "Restock low-inventory items before peak hours."));
                    } else {
                        ans.append("I can answer questions about today's sales, monthly revenue, weekly comparisons, pending/completed orders, best/low-selling menu items, low-stock inventory, and reservations. Please try asking one of those!");
                    }
                    postSuccess(callback, ans.toString().trim());
                })
                .addOnFailureListener(e -> postError(callback, errorMessage(e, "Failed to query Firestore.")));
    }

    // -------------------------------------------------------------------------
    // Feature 1: Customer Loyalty & CRM (Firestore: customers)
    // -------------------------------------------------------------------------

    private static FeatureModels.Customer customerFromDoc(DocumentSnapshot doc) {
        Map<String, Object> d = doc.getData();
        if (d == null) d = Collections.emptyMap();
        return new FeatureModels.Customer(
                doc.getId(),
                toStr(d.get("name"), ""),
                toStr(d.get("phone"), ""),
                toInt(d.get("points"), 0),
                toDouble(d.get("totalSpent"), 0),
                toInt(d.get("visits"), 0),
                toLong(d.get("createdAt"), 0)
        );
    }

    public static void fetchAllCustomers(Callback<List<FeatureModels.Customer>> callback) {
        if (auth().getCurrentUser() == null) {
            postError(callback, "Authentication required to view loyalty customers.");
            return;
        }
        db().collection(COL_CUSTOMERS).get()
                .addOnSuccessListener(snap -> {
                    List<FeatureModels.Customer> list = new ArrayList<>();
                    for (DocumentSnapshot d : snap.getDocuments()) {
                        list.add(customerFromDoc(d));
                    }
                    Collections.sort(list, (a, b) -> Integer.compare(b.points, a.points));
                    postSuccess(callback, list);
                })
                .addOnFailureListener(e -> postError(callback, errorMessage(e, "Failed to load customers.")));
    }

    public static void registerCustomer(
            String name, String phone, Callback<FeatureModels.Customer> callback
    ) {
        if (auth().getCurrentUser() == null) {
            postError(callback, "Authentication required to register customers.");
            return;
        }
        String cleanedPhone = phone != null ? phone.trim() : "";
        String cleanedName = name != null ? name.trim() : "";
        if (cleanedName.length() < 2 || cleanedPhone.length() < 6) {
            postError(callback, "Enter valid customer name and phone number.");
            return;
        }
        db().collection(COL_CUSTOMERS).whereEqualTo("phone", cleanedPhone).get()
                .addOnSuccessListener(snap -> {
                    if (!snap.isEmpty()) {
                        postError(callback, "A customer with this phone number already exists.");
                        return;
                    }
                    long ts = System.currentTimeMillis();
                    Map<String, Object> data = new HashMap<>();
                    data.put("name", cleanedName);
                    data.put("phone", cleanedPhone);
                    data.put("points", 0);
                    data.put("totalSpent", 0.0);
                    data.put("visits", 0);
                    data.put("createdAt", ts);
                    db().collection(COL_CUSTOMERS).add(data)
                            .addOnSuccessListener(ref -> postSuccess(callback,
                                    new FeatureModels.Customer(ref.getId(), cleanedName, cleanedPhone, 0, 0.0, 0, ts)))
                            .addOnFailureListener(e -> postError(callback, errorMessage(e, "Failed to register customer.")));
                })
                .addOnFailureListener(e -> postError(callback, errorMessage(e, "Failed to check customer.")));
    }

    public static void awardLoyaltyPoints(
            String customerId, double orderAmount, Callback<FeatureModels.Customer> callback
    ) {
        if (auth().getCurrentUser() == null) {
            postError(callback, "Authentication required to award loyalty points.");
            return;
        }
        if (customerId == null || customerId.isEmpty() || orderAmount <= 0) {
            postError(callback, "Invalid customer or order amount.");
            return;
        }
        int earned = Math.max(1, (int) (orderAmount / 100.0));
        DocumentReference ref = db().collection(COL_CUSTOMERS).document(customerId);
        db().runTransaction(tx -> {
            DocumentSnapshot snap = tx.get(ref);
            int curPts = toInt(snap.get("points"), 0) + earned;
            double curSpent = toDouble(snap.get("totalSpent"), 0) + orderAmount;
            int curVisits = toInt(snap.get("visits"), 0) + 1;
            Map<String, Object> upd = new HashMap<>();
            upd.put("points", curPts);
            upd.put("totalSpent", Math.round(curSpent * 100.0) / 100.0);
            upd.put("visits", curVisits);
            tx.update(ref, upd);
            return new FeatureModels.Customer(
                    customerId,
                    toStr(snap.get("name"), ""),
                    toStr(snap.get("phone"), ""),
                    curPts, curSpent, curVisits,
                    toLong(snap.get("createdAt"), 0)
            );
        }).addOnSuccessListener(c -> postSuccess(callback, c))
          .addOnFailureListener(e -> postError(callback, errorMessage(e, "Failed to award points.")));
    }

    public static void redeemLoyaltyPoints(
            String customerId, int pointsToRedeem, Callback<FeatureModels.Customer> callback
    ) {
        if (auth().getCurrentUser() == null) {
            postError(callback, "Authentication required to redeem loyalty points.");
            return;
        }
        if (customerId == null || customerId.isEmpty() || pointsToRedeem <= 0) {
            postError(callback, "Enter valid points to redeem.");
            return;
        }
        DocumentReference ref = db().collection(COL_CUSTOMERS).document(customerId);
        db().runTransaction(tx -> {
            DocumentSnapshot snap = tx.get(ref);
            int curPts = toInt(snap.get("points"), 0);
            if (curPts < pointsToRedeem) {
                throw new IllegalStateException("Insufficient points balance (" + curPts + " pts).");
            }
            int nextPts = curPts - pointsToRedeem;
            tx.update(ref, "points", nextPts);
            return new FeatureModels.Customer(
                    customerId,
                    toStr(snap.get("name"), ""),
                    toStr(snap.get("phone"), ""),
                    nextPts,
                    toDouble(snap.get("totalSpent"), 0),
                    toInt(snap.get("visits"), 0),
                    toLong(snap.get("createdAt"), 0)
            );
        }).addOnSuccessListener(c -> postSuccess(callback, c))
          .addOnFailureListener(e -> postError(callback, errorMessage(e, "Failed to redeem points.")));
    }

    public static void deleteCustomer(String customerId, Callback<JSONObject> callback) {
        if (auth().getCurrentUser() == null) {
            postError(callback, "Authentication required.");
            return;
        }
        SessionManager session = SessionManager.getIfInitialized();
        if (session == null || !session.isAdmin()) {
            postError(callback, "Permission denied: only Administrators can delete loyalty customers.");
            return;
        }
        if (customerId == null || customerId.isEmpty()) {
            postError(callback, "Invalid customer ID.");
            return;
        }
        db().collection(COL_CUSTOMERS).document(customerId).delete()
                .addOnSuccessListener(unused -> postSuccess(callback, new JSONObject()))
                .addOnFailureListener(e -> postError(callback, errorMessage(e, "Failed to delete customer.")));
    }

    // -------------------------------------------------------------------------
    // Feature 2: Live Kitchen Display System (KDS) Listener
    // -------------------------------------------------------------------------

    public static ListenerRegistration listenActiveKitchenOrders(
            Callback<List<OrderData.CafeOrder>> callback
    ) {
        return db().collection(COL_ORDERS).addSnapshotListener((snap, error) -> {
            if (error != null) {
                postError(callback, errorMessage(error, "Live kitchen sync failed."));
                return;
            }
            if (snap == null) return;
            List<OrderData.CafeOrder> active = new ArrayList<>();
            for (DocumentSnapshot d : snap.getDocuments()) {
                OrderData.CafeOrder o = orderFromDoc(d);
                String st = o.status != null ? o.status.trim().toLowerCase(Locale.ROOT) : "";
                if ("pending".equals(st) || "preparing".equals(st) || "ready".equals(st)) {
                    active.add(o);
                }
            }
            Collections.sort(active, Comparator.comparingLong(o -> o.createdAt));
            postSuccess(callback, active);
        });
    }

    // -------------------------------------------------------------------------
    // Feature 4: Staff Scheduling, Clock-In / Clock-Out & Shift Logs
    // -------------------------------------------------------------------------

    private static FeatureModels.ShiftRecord shiftFromDoc(DocumentSnapshot doc) {
        Map<String, Object> d = doc.getData();
        if (d == null) d = Collections.emptyMap();
        return new FeatureModels.ShiftRecord(
                doc.getId(),
                toStr(d.get("staffUid"), ""),
                toStr(d.get("staffName"), ""),
                toStr(d.get("staffRole"), ""),
                toStr(d.get("shiftName"), "Morning"),
                toLong(d.get("clockInAt"), 0),
                toLong(d.get("clockOutAt"), 0),
                toStr(d.get("status"), "Active")
        );
    }

    public static void fetchShiftLogs(boolean allStaff, Callback<List<FeatureModels.ShiftRecord>> callback) {
        FirebaseUser user = auth().getCurrentUser();
        if (user == null) {
            postError(callback, "Authentication required to view shift logs.");
            return;
        }
        String uid = user.getUid();
        SessionManager session = SessionManager.getIfInitialized();
        boolean effectiveAll = allStaff && session != null && session.isAdmin();
        Task<QuerySnapshot> task = effectiveAll
                ? db().collection(COL_SHIFTS).get()
                : db().collection(COL_SHIFTS).whereEqualTo("staffUid", uid).get();

        task.addOnSuccessListener(snap -> {
            List<FeatureModels.ShiftRecord> list = new ArrayList<>();
            for (DocumentSnapshot d : snap.getDocuments()) {
                list.add(shiftFromDoc(d));
            }
            Collections.sort(list, (a, b) -> Long.compare(b.clockInAt, a.clockInAt));
            postSuccess(callback, list);
        }).addOnFailureListener(e -> postError(callback, errorMessage(e, "Failed to load shift logs.")));
    }

    public static void clockInStaff(String shiftName, Callback<FeatureModels.ShiftRecord> callback) {
        FirebaseUser user = auth().getCurrentUser();
        if (user == null) {
            postError(callback, "Not signed in.");
            return;
        }
        String uid = user.getUid();
        SessionManager session = SessionManager.getIfInitialized();
        String name = (session != null && !session.getName().isEmpty())
                ? session.getName()
                : (user.getDisplayName() != null ? user.getDisplayName() : user.getEmail());
        String role = (session != null && !session.getRole().isEmpty()) ? session.getRole() : "Café Staff";
        String shift = (shiftName != null && !shiftName.trim().isEmpty()) ? shiftName.trim() : "Morning";

        db().collection(COL_SHIFTS).whereEqualTo("staffUid", uid).get()
                .addOnSuccessListener(snap -> {
                    for (DocumentSnapshot d : snap.getDocuments()) {
                        if ("Active".equalsIgnoreCase(toStr(d.get("status"), ""))) {
                            postError(callback, "You already have an active shift. Please clock out first.");
                            return;
                        }
                    }
                    long now = System.currentTimeMillis();
                    Map<String, Object> data = new HashMap<>();
                    data.put("staffUid", uid);
                    data.put("staffName", name);
                    data.put("staffRole", role);
                    data.put("shiftName", shift);
                    data.put("clockInAt", now);
                    data.put("clockOutAt", 0L);
                    data.put("status", "Active");

                    db().collection(COL_SHIFTS).add(data)
                            .addOnSuccessListener(ref -> postSuccess(callback,
                                    new FeatureModels.ShiftRecord(ref.getId(), uid, name, role, shift, now, 0L, "Active")))
                            .addOnFailureListener(e -> postError(callback, errorMessage(e, "Failed to clock in.")));
                })
                .addOnFailureListener(e -> postError(callback, errorMessage(e, "Failed to check shift status.")));
    }

    public static void clockOutStaff(String shiftId, Callback<JSONObject> callback) {
        FirebaseUser user = auth().getCurrentUser();
        if (user == null) {
            postError(callback, "Not signed in.");
            return;
        }
        if (shiftId == null || shiftId.isEmpty()) {
            postError(callback, "Missing shift ID.");
            return;
        }
        SessionManager session = SessionManager.getIfInitialized();
        boolean isAdmin = session != null && session.isAdmin();
        DocumentReference ref = db().collection(COL_SHIFTS).document(shiftId);
        ref.get().addOnSuccessListener(snap -> {
            if (!snap.exists()) {
                postError(callback, "Shift record not found.");
                return;
            }
            String ownerUid = toStr(snap.get("staffUid"), "");
            if (!isAdmin && !user.getUid().equals(ownerUid)) {
                postError(callback, "Permission denied: you can only clock out your own shift.");
                return;
            }
            Map<String, Object> upd = new HashMap<>();
            upd.put("clockOutAt", System.currentTimeMillis());
            upd.put("status", "Completed");

            ref.update(upd)
                    .addOnSuccessListener(unused -> postSuccess(callback, new JSONObject()))
                    .addOnFailureListener(e -> postError(callback, errorMessage(e, "Failed to clock out.")));
        }).addOnFailureListener(e -> postError(callback, errorMessage(e, "Failed to verify shift ownership.")));
    }

    // -------------------------------------------------------------------------
    // Feature 6: Demand Forecasting & Automated Daily Closing (Z-Report)
    // -------------------------------------------------------------------------

    public static void fetchForecastAndClosingReport(Callback<JSONObject> callback) {
        Task<QuerySnapshot> ordersTask = db().collection(COL_ORDERS).get();
        Task<QuerySnapshot> invTask = db().collection(COL_INVENTORY).get();

        Tasks.whenAllComplete(ordersTask, invTask)
                .addOnSuccessListener(tasks -> {
                    try {
                        long todayStart = startOfDayMs(0);
                        long todayEnd = endOfDayMs(0);
                        long historyStart = startOfDayMs(29);

                        int todayOrders = 0;
                        int todayCompleted = 0;
                        int todayCancelled = 0;
                        double todayPaidRevenue = 0;
                        double cashRevenue = 0;
                        double cardRevenue = 0;
                        double otherRevenue = 0;

                        int[] hourBuckets = new int[8]; // 3-hour windows
                        String[] weekdayNames = {"Sun", "Mon", "Tue", "Wed", "Thu", "Fri", "Sat"};
                        int[] weekdayCounts = new int[7];
                        int historyOrderCount = 0;
                        Map<String, Integer> todayItems = new HashMap<>();

                        if (ordersTask.isSuccessful() && ordersTask.getResult() != null) {
                            for (DocumentSnapshot d : ordersTask.getResult().getDocuments()) {
                                OrderData.CafeOrder o = orderFromDoc(d);
                                String st = o.status != null ? o.status.trim().toLowerCase(Locale.ROOT) : "";

                                if (o.createdAt >= todayStart && o.createdAt <= todayEnd) {
                                    if ("cancelled".equals(st)) {
                                        todayCancelled++;
                                    } else {
                                        todayOrders++;
                                        if ("completed".equals(st)) todayCompleted++;
                                        if (o.items != null) {
                                            for (Map.Entry<String, Integer> e : o.items.entrySet()) {
                                                int q = e.getValue() != null ? e.getValue() : 0;
                                                if (q > 0) todayItems.put(e.getKey(), todayItems.getOrDefault(e.getKey(), 0) + q);
                                            }
                                        }
                                    }
                                }

                                if (!"cancelled".equals(st) && OrderData.PAID.equalsIgnoreCase(o.paymentStatus)
                                        && o.paidAt >= todayStart && o.paidAt <= todayEnd) {
                                    todayPaidRevenue += o.total;
                                    String pm = o.paymentMethod != null ? o.paymentMethod.trim().toLowerCase(Locale.ROOT) : "";
                                    if (pm.contains("cash")) cashRevenue += o.total;
                                    else if (pm.contains("card")) cardRevenue += o.total;
                                    else otherRevenue += o.total;
                                }

                                if (!"cancelled".equals(st) && o.createdAt >= historyStart) {
                                    historyOrderCount++;
                                    Calendar cal = Calendar.getInstance(cafeTimeZone());
                                    cal.setTimeInMillis(o.createdAt);
                                    int b = cal.get(Calendar.HOUR_OF_DAY) / 3;
                                    if (b >= 0 && b < 8) hourBuckets[b]++;
                                    int dow = cal.get(Calendar.DAY_OF_WEEK) - 1;
                                    if (dow >= 0 && dow < 7) weekdayCounts[dow]++;
                                }
                            }
                        }

                        int peakBucket = 0;
                        for (int i = 1; i < 8; i++) {
                            if (hourBuckets[i] > hourBuckets[peakBucket]) peakBucket = i;
                        }
                        String peakWindow = String.format(Locale.US, "%02d:00 - %02d:00",
                                peakBucket * 3, (peakBucket + 1) * 3);

                        int busiestDow = 0;
                        for (int i = 1; i < 7; i++) {
                            if (weekdayCounts[i] > weekdayCounts[busiestDow]) busiestDow = i;
                        }

                        int lowStock = 0;
                        if (invTask.isSuccessful() && invTask.getResult() != null) {
                            for (DocumentSnapshot d : invTask.getResult().getDocuments()) {
                                InventoryData.InventoryItem item = inventoryFromDoc(d);
                                if (item.quantity <= item.minimumStock) lowStock++;
                            }
                        }

                        List<Map.Entry<String, Integer>> topList = new ArrayList<>(todayItems.entrySet());
                        Collections.sort(topList, (a, b) -> Integer.compare(b.getValue(), a.getValue()));
                        JSONArray topArr = new JSONArray();
                        for (int i = 0; i < Math.min(5, topList.size()); i++) {
                            JSONObject tObj = new JSONObject();
                            tObj.put("name", topList.get(i).getKey());
                            tObj.put("quantity", topList.get(i).getValue());
                            topArr.put(tObj);
                        }

                        double avgDailyOrders = historyOrderCount / 30.0;
                        int projectedTomorrow = Math.max(todayOrders, (int) Math.round(avgDailyOrders));

                        JSONObject resp = new JSONObject();
                        resp.put("todayOrders", todayOrders);
                        resp.put("todayCompleted", todayCompleted);
                        resp.put("todayCancelled", todayCancelled);
                        resp.put("todayPaidRevenue", Math.round(todayPaidRevenue * 100.0) / 100.0);
                        resp.put("cashRevenue", Math.round(cashRevenue * 100.0) / 100.0);
                        resp.put("cardRevenue", Math.round(cardRevenue * 100.0) / 100.0);
                        resp.put("otherRevenue", Math.round(otherRevenue * 100.0) / 100.0);
                        resp.put("lowStockCount", lowStock);
                        resp.put("topItems", topArr);
                        resp.put("peakWindow", historyOrderCount > 0 ? peakWindow : "Insufficient data");
                        resp.put("busiestDay", historyOrderCount > 0 ? weekdayNames[busiestDow] : "Insufficient data");
                        resp.put("avgDailyOrders", Math.round(avgDailyOrders * 10.0) / 10.0);
                        resp.put("projectedTomorrowOrders", projectedTomorrow);
                        postSuccess(callback, resp);
                    } catch (Exception e) {
                        postError(callback, errorMessage(e, "Failed to compute closing report."));
                    }
                })
                .addOnFailureListener(e -> postError(callback, errorMessage(e, "Failed to load closing report.")));
    }

    // -------------------------------------------------------------------------
    // Smart Table Occupancy Monitoring (Vision + Firestore Real-Time)
    // -------------------------------------------------------------------------

    public static ListenerRegistration listenTables(Callback<List<TableData.CafeTable>> callback) {
        return db().collection(COL_TABLES).addSnapshotListener((snap, error) -> {
            if (error != null) {
                postError(callback, errorMessage(error, "Table sync failed."));
                return;
            }
            if (snap == null) return;
            List<TableData.CafeTable> parsed = new ArrayList<>();
            for (DocumentSnapshot doc : snap.getDocuments()) {
                parsed.add(tableFromDoc(doc));
            }
            Collections.sort(parsed, (a, b) -> {
                String n1 = a.name != null ? a.name.toLowerCase(Locale.ROOT) : "";
                String n2 = b.name != null ? b.name.toLowerCase(Locale.ROOT) : "";
                return n1.compareTo(n2);
            });
            TableData.tables.clear();
            TableData.tables.addAll(parsed);
            postSuccess(callback, parsed);
        });
    }

    public static ListenerRegistration listenCameraStatus(Callback<List<com.example.cafemanagement.VisionModels.CameraStatusInfo>> callback) {
        return db().collection(COL_VISION_CAMERAS).addSnapshotListener((snap, error) -> {
            if (error != null) {
                postError(callback, errorMessage(error, "Camera telemetry sync failed."));
                return;
            }
            if (snap == null) return;
            List<com.example.cafemanagement.VisionModels.CameraStatusInfo> list = new ArrayList<>();
            for (DocumentSnapshot d : snap.getDocuments()) {
                Map<String, Object> m = d.getData();
                if (m == null) m = Collections.emptyMap();
                list.add(new com.example.cafemanagement.VisionModels.CameraStatusInfo(
                        toStr(m.get("camera_id"), d.getId()),
                        toStr(m.get("label"), d.getId()),
                        toStr(m.get("type"), "ip_camera"),
                        toStr(m.get("status"), "OFFLINE"),
                        toBool(m.get("online"), false),
                        toInt(m.get("width"), 0),
                        toInt(m.get("height"), 0),
                        toDouble(m.get("inference_fps"), 0.0),
                        toStr(m.get("model_status"), "UNKNOWN"),
                        toLong(m.get("last_frame_at_ms"), 0L),
                        toStr(m.get("last_error"), ""),
                        toLong(m.get("updated_at_ms"), 0L)
                ));
            }
            postSuccess(callback, list);
        });
    }

    public static ListenerRegistration listenDetectionLogs(Callback<List<com.example.cafemanagement.VisionModels.DetectionLog>> callback) {
        return db().collection(COL_VISION_LOGS).addSnapshotListener((snap, error) -> {
            if (error != null) {
                postError(callback, errorMessage(error, "Detection log sync failed."));
                return;
            }
            if (snap == null) return;
            List<com.example.cafemanagement.VisionModels.DetectionLog> logs = new ArrayList<>();
            for (DocumentSnapshot d : snap.getDocuments()) {
                Map<String, Object> m = d.getData();
                if (m == null) m = Collections.emptyMap();
                long ts = toLong(m.get("timestamp_ms"), 0L);
                if (ts == 0L && m.get("timestamp") instanceof com.google.firebase.Timestamp) {
                    ts = ((com.google.firebase.Timestamp) m.get("timestamp")).toDate().getTime();
                }
                logs.add(new com.example.cafemanagement.VisionModels.DetectionLog(
                        d.getId(),
                        toStr(m.get("table_id"), ""),
                        toStr(m.get("table_name"), ""),
                        toStr(m.get("previous_status"), ""),
                        toStr(m.get("new_status"), ""),
                        toInt(m.get("detected_people_count"), 0),
                        toStr(m.get("detection_source"), "vision"),
                        ts
                ));
            }
            Collections.sort(logs, (a, b) -> Long.compare(b.timestampMs, a.timestampMs));
            if (logs.size() > 50) {
                logs = new ArrayList<>(logs.subList(0, 50));
            }
            postSuccess(callback, logs);
        });
    }

    public static void setManualTableOverride(
            String tableId,
            String tableName,
            String previousStatus,
            String newStatus,
            boolean isOverride,
            Callback<JSONObject> callback
    ) {
        if (auth().getCurrentUser() == null) {
            postError(callback, "Authentication required.");
            return;
        }
        SessionManager session = SessionManager.getIfInitialized();
        if (isOverride && (session == null || !session.isAdmin())) {
            postError(callback, "Only Administrators can lock manual overrides.");
            return;
        }
        if (tableId == null || tableId.isEmpty()) {
            postError(callback, "Invalid table ID.");
            return;
        }
        long now = System.currentTimeMillis();
        Map<String, Object> updates = new HashMap<>();
        updates.put("status", newStatus);
        updates.put("occupancy_status", newStatus);
        updates.put("manual_override", isOverride);
        updates.put("manual_override_at", isOverride ? now : 0L);
        updates.put("detection_source", isOverride ? "manual_override" : "staff_correction");
        updates.put("last_occupancy_update", now);
        updates.put("updatedAt", now);

        db().collection(COL_TABLES).document(tableId).update(updates)
                .addOnSuccessListener(unused -> {
                    Map<String, Object> logDoc = new HashMap<>();
                    logDoc.put("table_id", tableId);
                    logDoc.put("table_name", tableName != null ? tableName : tableId);
                    logDoc.put("previous_status", previousStatus != null ? previousStatus : "Unknown");
                    logDoc.put("new_status", newStatus);
                    logDoc.put("detected_people_count", 0);
                    logDoc.put("detection_source", isOverride ? "manual_override" : "staff_correction");
                    logDoc.put("timestamp_ms", now);
                    db().collection(COL_VISION_LOGS).add(logDoc);
                    postSuccess(callback, new JSONObject());
                })
                .addOnFailureListener(e -> postError(callback, errorMessage(e, "Failed to update table status.")));
    }
}
