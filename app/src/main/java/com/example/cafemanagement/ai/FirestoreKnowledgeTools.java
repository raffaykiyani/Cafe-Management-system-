package com.example.cafemanagement.ai;

import com.example.cafemanagement.api.SessionManager;
import com.google.android.gms.tasks.Task;
import com.google.android.gms.tasks.Tasks;
import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.auth.FirebaseUser;
import com.google.firebase.firestore.DocumentSnapshot;
import com.google.firebase.firestore.FirebaseFirestore;
import com.google.firebase.firestore.QuerySnapshot;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Live Firestore knowledge tool layer with 30s TTL caching and strict role-scoped filtering.
 * Staff queries never receive admin-only revenue, payroll, or staff email/roster records.
 */
public final class FirestoreKnowledgeTools {

    public interface SnapshotCallback {
        void onResult(AiKnowledgeSnapshot snapshot);
    }

    public interface SnapshotProvider {
        void fetchSnapshot(UserRole role, String userUid, String userName, SnapshotCallback callback);
    }

    private static final long CACHE_TTL_MS = 30_000L;

    private AiKnowledgeSnapshot cachedSnapshot;
    private UserRole cachedRole;
    private String cachedUid = "";

    public void invalidateCache() {
        cachedSnapshot = null;
    }

    public void fetchLiveSnapshot(SessionManager session, SnapshotCallback callback) {
        UserRole role = session != null ? UserRole.fromRoleString(session.getRole()) : UserRole.STAFF;
        FirebaseUser fbUser = FirebaseAuth.getInstance().getCurrentUser();
        String uid = (session != null && !session.getUid().isEmpty())
                ? session.getUid()
                : (fbUser != null ? fbUser.getUid() : "");
        String name = (session != null && !session.getName().isEmpty())
                ? session.getName()
                : (fbUser != null && fbUser.getDisplayName() != null ? fbUser.getDisplayName() : "Team Member");

        long now = System.currentTimeMillis();
        if (cachedSnapshot != null
                && cachedRole == role
                && cachedUid.equals(uid)
                && (now - cachedSnapshot.fetchedAtMs) < CACHE_TTL_MS) {
            callback.onResult(cachedSnapshot);
            return;
        }

        FirebaseFirestore db = FirebaseFirestore.getInstance();
        List<Task<QuerySnapshot>> tasks = new ArrayList<>();
        Task<QuerySnapshot> ordersTask = db.collection("orders").get();
        Task<QuerySnapshot> menuTask = db.collection("menu_items").get();
        Task<QuerySnapshot> tablesTask = db.collection("tables").get();
        Task<QuerySnapshot> invTask = db.collection("inventory_items").get();
        Task<QuerySnapshot> shortTask = db.collection("shortage_reports").get();
        Task<QuerySnapshot> shiftsTask = uid.isEmpty()
                ? db.collection("shift_logs").limit(10).get()
                : db.collection("shift_logs").whereEqualTo("staffUid", uid).get();

        tasks.add(ordersTask);
        tasks.add(menuTask);
        tasks.add(tablesTask);
        tasks.add(invTask);
        tasks.add(shortTask);
        tasks.add(shiftsTask);

        Task<QuerySnapshot> staffTask = null;
        Task<QuerySnapshot> custTask = null;
        Task<QuerySnapshot> resTask = null;
        if (role == UserRole.ADMIN) {
            staffTask = db.collection("staff").get();
            custTask = db.collection("customers").get();
            resTask = db.collection("reservations").get();
            tasks.add(staffTask);
            tasks.add(custTask);
            tasks.add(resTask);
        }

        final Task<QuerySnapshot> fStaff = staffTask;
        final Task<QuerySnapshot> fCust = custTask;
        final Task<QuerySnapshot> fRes = resTask;

        Tasks.whenAllComplete(tasks)
                .addOnSuccessListener(done -> {
                    boolean anyFailed = !ordersTask.isSuccessful() && !menuTask.isSuccessful() && !tablesTask.isSuccessful();
                    AiKnowledgeSnapshot snap = new AiKnowledgeSnapshot(
                            role, name, System.currentTimeMillis(), anyFailed,
                            anyFailed ? "Firestore offline or unavailable." : ""
                    );

                    if (ordersTask.isSuccessful() && ordersTask.getResult() != null) {
                        for (DocumentSnapshot d : ordersTask.getResult().getDocuments()) {
                            Map<String, Object> m = d.getData();
                            if (m == null) continue;
                            Map<String, Integer> itemMap = new HashMap<>();
                            Object rawItems = m.get("items");
                            if (rawItems instanceof Map) {
                                for (Map.Entry<?, ?> e : ((Map<?, ?>) rawItems).entrySet()) {
                                    itemMap.put(String.valueOf(e.getKey()), toInt(e.getValue(), 1));
                                }
                            }
                            // Staff only receives operational totals = 0 (financials stripped at tool boundary)
                            double safeTotal = (role == UserRole.ADMIN) ? toDouble(m.get("total"), 0.0) : 0.0;
                            snap.orders.add(new AiKnowledgeSnapshot.OrderRecord(
                                    toInt(m.get("orderNumber"), 0),
                                    toStr(m.get("tableName"), "Walk-in"),
                                    toStr(m.get("status"), "Pending"),
                                    role == UserRole.ADMIN ? toStr(m.get("paymentStatus"), "Pending") : "Hidden",
                                    safeTotal,
                                    toLong(m.get("createdAt"), 0L),
                                    itemMap
                            ));
                        }
                    }

                    if (menuTask.isSuccessful() && menuTask.getResult() != null) {
                        for (DocumentSnapshot d : menuTask.getResult().getDocuments()) {
                            Map<String, Object> m = d.getData();
                            if (m == null) continue;
                            snap.menuItems.add(new AiKnowledgeSnapshot.MenuRecord(
                                    toStr(m.get("name"), ""),
                                    toStr(m.get("category"), "Coffee"),
                                    toDouble(m.get("price"), 0.0),
                                    toBool(m.get("available"), true) && toBool(m.get("active"), true),
                                    toStr(m.get("description"), "")
                            ));
                        }
                    }

                    if (tablesTask.isSuccessful() && tablesTask.getResult() != null) {
                        for (DocumentSnapshot d : tablesTask.getResult().getDocuments()) {
                            Map<String, Object> m = d.getData();
                            if (m == null) continue;
                            String tName = toStr(m.get("name"), d.getId());
                            snap.tables.add(new AiKnowledgeSnapshot.TableRecord(
                                    tName,
                                    toInt(m.get("seats"), 4),
                                    toStr(m.get("status"), "Available"),
                                    toStr(m.get("location"), "Indoor"),
                                    toInt(m.get("detected_people_count"), 0)
                            ));
                        }
                    }

                    if (invTask.isSuccessful() && invTask.getResult() != null) {
                        for (DocumentSnapshot d : invTask.getResult().getDocuments()) {
                            Map<String, Object> m = d.getData();
                            if (m == null) continue;
                            snap.inventoryItems.add(new AiKnowledgeSnapshot.InventoryRecord(
                                    toStr(m.get("name"), ""),
                                    toDouble(m.get("quantity"), 0.0),
                                    toDouble(m.get("minimumStock"), 0.0),
                                    toStr(m.get("unit"), "units")
                            ));
                        }
                    }

                    if (shortTask.isSuccessful() && shortTask.getResult() != null) {
                        for (DocumentSnapshot d : shortTask.getResult().getDocuments()) {
                            Map<String, Object> m = d.getData();
                            if (m == null) continue;
                            snap.shortageReports.add(new AiKnowledgeSnapshot.ShortageRecord(
                                    toStr(m.get("itemName"), ""),
                                    toStr(m.get("status"), "Pending"),
                                    toDouble(m.get("requestedQuantity"), 0.0),
                                    toStr(m.get("unit"), "units")
                            ));
                        }
                    }

                    if (shiftsTask.isSuccessful() && shiftsTask.getResult() != null) {
                        for (DocumentSnapshot d : shiftsTask.getResult().getDocuments()) {
                            Map<String, Object> m = d.getData();
                            if (m == null) continue;
                            snap.myShifts.add(new AiKnowledgeSnapshot.ShiftRecord(
                                    toStr(m.get("staffName"), name),
                                    toStr(m.get("shiftName"), "Morning"),
                                    toStr(m.get("status"), "Active"),
                                    toLong(m.get("clockInAt"), 0L),
                                    toLong(m.get("clockOutAt"), 0L)
                            ));
                        }
                    }

                    if (role == UserRole.ADMIN) {
                        if (fStaff != null && fStaff.isSuccessful() && fStaff.getResult() != null) {
                            for (DocumentSnapshot d : fStaff.getResult().getDocuments()) {
                                Map<String, Object> m = d.getData();
                                if (m == null) continue;
                                snap.staffMembers.add(new AiKnowledgeSnapshot.StaffRecord(
                                        toStr(m.get("name"), ""),
                                        toStr(m.get("email"), ""),
                                        toStr(m.get("role"), "Café Staff"),
                                        toStr(m.get("shift"), "Morning"),
                                        toBool(m.get("active"), true),
                                        toBool(m.get("approved"), true)
                                ));
                            }
                        }
                        if (fCust != null && fCust.isSuccessful() && fCust.getResult() != null) {
                            snap.loyaltyCustomerCount = fCust.getResult().size();
                            int pts = 0;
                            for (DocumentSnapshot d : fCust.getResult().getDocuments()) {
                                pts += toInt(d.get("points"), 0);
                            }
                            snap.loyaltyTotalPoints = pts;
                        }
                        if (fRes != null && fRes.isSuccessful() && fRes.getResult() != null) {
                            int activeRes = 0;
                            for (DocumentSnapshot d : fRes.getResult().getDocuments()) {
                                String st = toStr(d.get("status"), "");
                                if (!"Cancelled".equalsIgnoreCase(st) && !"Completed".equalsIgnoreCase(st)) {
                                    activeRes++;
                                }
                            }
                            snap.activeReservationCount = activeRes;
                        }
                    }

                    cachedSnapshot = snap;
                    cachedRole = role;
                    cachedUid = uid;
                    callback.onResult(snap);
                })
                .addOnFailureListener(e -> callback.onResult(new AiKnowledgeSnapshot(
                        role, name, System.currentTimeMillis(), true,
                        e.getMessage() != null ? e.getMessage() : "Unable to reach Firestore."
                )));
    }

    private static String toStr(Object o, String def) {
        return o == null ? def : String.valueOf(o);
    }

    private static int toInt(Object o, int def) {
        if (o instanceof Number) return ((Number) o).intValue();
        try { return o == null ? def : Integer.parseInt(String.valueOf(o)); } catch (Exception e) { return def; }
    }

    private static long toLong(Object o, long def) {
        if (o instanceof Number) return ((Number) o).longValue();
        try { return o == null ? def : Long.parseLong(String.valueOf(o)); } catch (Exception e) { return def; }
    }

    private static double toDouble(Object o, double def) {
        if (o instanceof Number) return ((Number) o).doubleValue();
        try { return o == null ? def : Double.parseDouble(String.valueOf(o)); } catch (Exception e) { return def; }
    }

    private static boolean toBool(Object o, boolean def) {
        if (o instanceof Boolean) return (Boolean) o;
        return def;
    }
}
