package com.example.cafemanagement.ai;

import com.example.cafemanagement.ai.SemanticQueryPlanner.Intent;
import com.example.cafemanagement.ai.SemanticQueryPlanner.QueryPlan;
import com.example.cafemanagement.ai.SemanticQueryPlanner.TimeRange;

import java.util.ArrayList;
import java.util.Calendar;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.TimeZone;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Pure Java compositional reasoning engine:
 * - Enforces strict Admin vs Staff RBAC
 * - Computes exact Firestore aggregations in Asia/Karachi
 * - Evaluates what-if / operational math
 * - Drafts shift handovers, restock requests, guest apologies, and prep checklists
 * - Answers general cafe SOP/troubleshooting questions cleanly
 */
public final class ReasoningAndDraftingEngine {

    public static final class AiResponse {
        public final String answer;
        public final String dataScopeUsed;
        public final boolean rbacDenied;

        public AiResponse(String answer, String dataScopeUsed, boolean rbacDenied) {
            this.answer = answer;
            this.dataScopeUsed = dataScopeUsed;
            this.rbacDenied = rbacDenied;
        }
    }

    private static final TimeZone PKT = TimeZone.getTimeZone("Asia/Karachi");
    private static final Pattern NUMBER_PATTERN = Pattern.compile("(\\d+(?:\\.\\d+)?)");

    public AiResponse reason(QueryPlan plan, AiKnowledgeSnapshot snap, LocalModelAdapter localModel) {
        UserRole role = snap.roleScope;
        Set<String> scopeTags = new LinkedHashSet<>();

        // 1. Strict RBAC Enforcement
        if (role == UserRole.STAFF) {
            if (plan.intents.contains(Intent.REVENUE_ANALYTICS)
                    || plan.intents.contains(Intent.FORECAST_REPORT)
                    || plan.intents.contains(Intent.STAFF_ROSTER)
                    || plan.intents.contains(Intent.LOYALTY_ANALYTICS)) {
                return new AiResponse(
                        "Access Restricted (Staff Role): Financial revenue, Z-reports, 30-day forecasts, staff rosters/emails, and loyalty point totals require Administrator access.\n\n"
                                + "As Staff, I can help you with:\n"
                                + "• Active order & Barista/Kitchen station queues\n"
                                + "• Table occupancy & availability (e.g. Table 4)\n"
                                + "• Your own shift/attendance status & handover drafts\n"
                                + "• Menu prep, allergens, and SOP guidance",
                        "RBAC Guard · Role: Staff (Admin-only scope blocked)",
                        true
                );
            }
        }

        if (snap.offlineOrError && snap.isCompletelyEmpty()
                && !plan.intents.contains(Intent.MATH_WHAT_IF)
                && !plan.intents.contains(Intent.GENERAL_CAFE_QA)) {
            return new AiResponse(
                    "Unable to reach Cloud Firestore right now (" + snap.errorMessage + "). "
                            + "Please verify connectivity and tap Refresh/Retry, or ask a general cafe/math question.",
                    "Firestore Offline / Unavailable",
                    false
            );
        }

        List<String> sections = new ArrayList<>();

        if (plan.intents.contains(Intent.REVENUE_ANALYTICS)) {
            sections.add(buildRevenueSection(plan, snap, scopeTags));
        }
        if (plan.intents.contains(Intent.FORECAST_REPORT)) {
            sections.add(buildForecastSection(snap, scopeTags));
        }
        if (plan.intents.contains(Intent.STAFF_ROSTER)) {
            sections.add(buildStaffRosterSection(snap, scopeTags));
        }
        if (plan.intents.contains(Intent.LOYALTY_ANALYTICS)) {
            sections.add(buildLoyaltySection(snap, scopeTags));
        }
        if (plan.intents.contains(Intent.ORDER_STATUS) || plan.intents.contains(Intent.STATION_QUEUE)) {
            sections.add(buildOrdersAndQueueSection(plan, snap, scopeTags));
        }
        if (plan.intents.contains(Intent.TABLE_OCCUPANCY)) {
            sections.add(buildTableSection(plan, snap, scopeTags));
        }
        if (plan.intents.contains(Intent.INVENTORY_STOCK) || plan.intents.contains(Intent.SHORTAGE_REPORTS)) {
            sections.add(buildInventorySection(snap, scopeTags));
        }
        if (plan.intents.contains(Intent.MY_SHIFT)) {
            sections.add(buildMyShiftSection(snap, scopeTags));
        }
        if (plan.intents.contains(Intent.MENU_PREP_INFO)) {
            sections.add(buildMenuPrepSection(plan, snap, scopeTags));
        }
        if (plan.intents.contains(Intent.MATH_WHAT_IF)) {
            sections.add(buildMathSection(plan, snap, scopeTags));
        }
        if (plan.intents.contains(Intent.DRAFTING)) {
            sections.add(buildDraftSection(plan, snap, scopeTags));
        }
        if (sections.isEmpty() || plan.intents.contains(Intent.GENERAL_CAFE_QA)) {
            String general = buildGeneralCafeAnswer(plan, snap, scopeTags);
            if (!general.isEmpty()) sections.add(general);
        }

        if (localModel != null && localModel.isAvailable() && !sections.isEmpty()) {
            String polished = localModel.generate(
                    "Cafe House AI Assistant (" + role.name() + ")",
                    String.join("\n", sections),
                    plan.rawQuery
            );
            if (polished != null && !polished.trim().isEmpty()) {
                return new AiResponse(polished.trim(), String.join(" · ", scopeTags), false);
            }
        }

        if (scopeTags.isEmpty()) scopeTags.add("General Cafe Knowledge");
        return new AiResponse(
                String.join("\n\n", sections),
                "Role: " + role.name() + " · " + String.join(" · ", scopeTags),
                false
        );
    }

    private String buildRevenueSection(QueryPlan plan, AiKnowledgeSnapshot snap, Set<String> scope) {
        scope.add("Orders (" + plan.timeRange.label + ")");
        long[] win = windowBounds(plan.timeRange);
        int count = 0;
        int paidCount = 0;
        double paidRev = 0.0;
        for (AiKnowledgeSnapshot.OrderRecord o : snap.orders) {
            if (o.createdAtMs < win[0] || o.createdAtMs > win[1]) continue;
            if ("Cancelled".equalsIgnoreCase(o.status)) continue;
            count++;
            if ("Paid".equalsIgnoreCase(o.paymentStatus)) {
                paidCount++;
                paidRev += o.total;
            }
        }
        if (count == 0) {
            return "Sales (" + plan.timeRange.label + ", PKT): No active orders recorded in this window (Rs. 0 paid revenue).";
        }
        double aov = paidCount > 0 ? paidRev / paidCount : 0.0;
        return String.format(Locale.US,
                "Sales (%s, Asia/Karachi):\n• Paid Revenue: Rs. %.0f (%d paid / %d non-cancelled orders)\n• Average Order Value: Rs. %.0f",
                plan.timeRange.label, paidRev, paidCount, count, aov);
    }

    private String buildForecastSection(AiKnowledgeSnapshot snap, Set<String> scope) {
        scope.add("30-Day Orders & Inventory");
        long[] win = windowBounds(TimeRange.LAST_30_DAYS);
        int orders30 = 0;
        double rev30 = 0.0;
        for (AiKnowledgeSnapshot.OrderRecord o : snap.orders) {
            if (o.createdAtMs >= win[0] && !"Cancelled".equalsIgnoreCase(o.status)) {
                orders30++;
                if ("Paid".equalsIgnoreCase(o.paymentStatus)) rev30 += o.total;
            }
        }
        double avgOrders = orders30 / 30.0;
        return String.format(Locale.US,
                "Forecast Snapshot (30-Day History):\n• Avg Daily Orders: %.1f (Projected tomorrow: %d)\n• 30-Day Paid Revenue: Rs. %.0f\n• Active Reservations: %d",
                avgOrders, Math.max(1, (int) Math.round(avgOrders)), rev30, snap.activeReservationCount);
    }

    private String buildStaffRosterSection(AiKnowledgeSnapshot snap, Set<String> scope) {
        scope.add("Staff Roster (" + snap.staffMembers.size() + ")");
        if (snap.staffMembers.isEmpty()) return "Staff Roster: No staff records found in Firestore.";
        int active = 0, pending = 0;
        StringBuilder sb = new StringBuilder("Staff Roster (" + snap.staffMembers.size() + " accounts):\n");
        for (AiKnowledgeSnapshot.StaffRecord s : snap.staffMembers) {
            if (!s.approved) pending++;
            else if (s.active) active++;
            sb.append("• ").append(s.name).append(" (").append(s.role).append(", ").append(s.shift)
              .append(") — ").append(!s.approved ? "Pending Approval" : (s.active ? "Active" : "Inactive")).append("\n");
        }
        sb.append("Summary: ").append(active).append(" active, ").append(pending).append(" pending approval.");
        return sb.toString().trim();
    }

    private String buildLoyaltySection(AiKnowledgeSnapshot snap, Set<String> scope) {
        scope.add("Customer Loyalty");
        return String.format(Locale.US,
                "Customer Loyalty Summary:\n• Registered Members: %d\n• Total Outstanding Points: %d pts",
                snap.loyaltyCustomerCount, snap.loyaltyTotalPoints);
    }

    private String buildOrdersAndQueueSection(QueryPlan plan, AiKnowledgeSnapshot snap, Set<String> scope) {
        scope.add("Live Orders");
        long[] win = windowBounds(plan.timeRange);
        int pending = 0, preparing = 0, ready = 0, completed = 0;
        List<String> matchingLines = new ArrayList<>();
        Map<String, Integer> itemCounts = new java.util.HashMap<>();

        for (AiKnowledgeSnapshot.OrderRecord o : snap.orders) {
            boolean inWindow = plan.timeRange == TimeRange.ALL_TIME || (o.createdAtMs >= win[0] && o.createdAtMs <= win[1]);
            if (!inWindow) continue;
            if (!plan.tableFilter.isEmpty() && !o.tableName.equalsIgnoreCase(plan.tableFilter)) continue;

            boolean matchesStation = plan.stationFilter.isEmpty() || matchesStation(o, plan.stationFilter);
            if (!matchesStation) continue;

            if ("Pending".equalsIgnoreCase(o.status)) pending++;
            else if ("Preparing".equalsIgnoreCase(o.status)) preparing++;
            else if ("Ready".equalsIgnoreCase(o.status)) ready++;
            else if ("Completed".equalsIgnoreCase(o.status)) completed++;

            if (!"Completed".equalsIgnoreCase(o.status) && !"Cancelled".equalsIgnoreCase(o.status) && matchingLines.size() < 5) {
                matchingLines.add("#" + o.orderNumber + " (" + o.tableName + ") — " + o.status);
            }
            if (!"Cancelled".equalsIgnoreCase(o.status)) {
                for (Map.Entry<String, Integer> e : o.items.entrySet()) {
                    itemCounts.put(e.getKey(), itemCounts.getOrDefault(e.getKey(), 0) + e.getValue());
                }
            }
        }

        String header = (!plan.stationFilter.isEmpty() ? plan.stationFilter + " Queue" : "Orders")
                + (!plan.tableFilter.isEmpty() ? " for " + plan.tableFilter : "")
                + " (" + plan.timeRange.label + "):";

        if (pending + preparing + ready + completed == 0) {
            return header + " No matching orders in this window.";
        }

        StringBuilder sb = new StringBuilder(header).append("\n")
                .append("• Pending: ").append(pending)
                .append(" | Preparing: ").append(preparing)
                .append(" | Ready: ").append(ready)
                .append(" | Completed: ").append(completed);

        if (!matchingLines.isEmpty()) {
            sb.append("\nActive Tickets:\n• ").append(String.join("\n• ", matchingLines));
        }
        if (!itemCounts.isEmpty()) {
            String topItem = "";
            int topQty = 0;
            for (Map.Entry<String, Integer> e : itemCounts.entrySet()) {
                if (e.getValue() > topQty) { topQty = e.getValue(); topItem = e.getKey(); }
            }
            if (!topItem.isEmpty()) {
                sb.append("\nMost Ordered Item: ").append(topItem).append(" (").append(topQty).append(" sold)");
            }
        }
        return sb.toString();
    }

    private String buildTableSection(QueryPlan plan, AiKnowledgeSnapshot snap, Set<String> scope) {
        scope.add("Tables (" + snap.tables.size() + ")");
        if (snap.tables.isEmpty()) return "Tables: No table records available.";

        if (!plan.tableFilter.isEmpty()) {
            for (AiKnowledgeSnapshot.TableRecord t : snap.tables) {
                if (t.name.equalsIgnoreCase(plan.tableFilter)) {
                    return t.name + " Status: " + t.status + " (" + t.seats + " seats, " + t.location
                            + ", " + t.detectedPeople + " detected people).";
                }
            }
            return plan.tableFilter + " was not found in the current table list.";
        }

        int avail = 0, occ = 0, res = 0, clean = 0, other = 0;
        for (AiKnowledgeSnapshot.TableRecord t : snap.tables) {
            if ("Available".equalsIgnoreCase(t.status)) avail++;
            else if ("Occupied".equalsIgnoreCase(t.status)) occ++;
            else if ("Reserved".equalsIgnoreCase(t.status)) res++;
            else if ("Cleaning".equalsIgnoreCase(t.status)) clean++;
            else other++;
        }
        return String.format(Locale.US,
                "Table Occupancy (%d total):\n• Available: %d | Occupied: %d | Reserved: %d | Cleaning: %d | Other: %d",
                snap.tables.size(), avail, occ, res, clean, other);
    }

    private String buildInventorySection(AiKnowledgeSnapshot snap, Set<String> scope) {
        scope.add("Inventory & Shortages");
        List<String> low = new ArrayList<>();
        for (AiKnowledgeSnapshot.InventoryRecord inv : snap.inventoryItems) {
            if (inv.isLowStock()) {
                low.add(String.format(Locale.US, "%s (%.1f / min %.1f %s)", inv.name, inv.quantity, inv.minimumStock, inv.unit));
            }
        }
        int pendingShortages = 0;
        for (AiKnowledgeSnapshot.ShortageRecord s : snap.shortageReports) {
            if (!"Resolved".equalsIgnoreCase(s.status)) pendingShortages++;
        }
        if (low.isEmpty() && pendingShortages == 0) {
            return "Inventory Health: All " + snap.inventoryItems.size() + " tracked items are above minimum stock, with 0 open shortage reports.";
        }
        StringBuilder sb = new StringBuilder("Inventory & Restock Status:\n");
        if (!low.isEmpty()) {
            sb.append("• Low Stock (").append(low.size()).append("): ").append(String.join(", ", low)).append("\n");
        }
        sb.append("• Open Shortage Reports: ").append(pendingShortages);
        return sb.toString().trim();
    }

    private String buildMyShiftSection(AiKnowledgeSnapshot snap, Set<String> scope) {
        scope.add("My Shift Logs");
        if (snap.myShifts.isEmpty()) {
            return "My Attendance (" + snap.currentUserName + "): No shift logs recorded yet. Use Staff Attendance to clock in.";
        }
        AiKnowledgeSnapshot.ShiftRecord latest = snap.myShifts.get(0);
        return "My Attendance (" + snap.currentUserName + "):\n• Latest Shift: " + latest.shiftName
                + " [" + latest.status + "]\n• Total Logged Shifts: " + snap.myShifts.size();
    }

    private String buildMenuPrepSection(QueryPlan plan, AiKnowledgeSnapshot snap, Set<String> scope) {
        scope.add("Menu Catalog (" + snap.menuItems.size() + ")");
        if (!plan.matchedMenuItem.isEmpty()) {
            for (AiKnowledgeSnapshot.MenuRecord m : snap.menuItems) {
                if (m.name.equalsIgnoreCase(plan.matchedMenuItem)) {
                    String dairyHint = (m.name.toLowerCase(Locale.ROOT).contains("latte")
                            || m.name.toLowerCase(Locale.ROOT).contains("cappuccino")
                            || m.name.toLowerCase(Locale.ROOT).contains("mocha"))
                            ? "Contains dairy milk by default (offer oat/almond substitute if requested)."
                            : "Verify customer allergen notes before prep.";
                    return m.name + " (" + m.category + ") — Rs. " + String.format(Locale.US, "%.0f", m.price)
                            + " • " + (m.available ? "Available" : "Unavailable")
                            + "\nPrep / Notes: " + (m.description.isEmpty() ? dairyHint : m.description + " · " + dairyHint);
                }
            }
        }
        return "Menu Catalog: " + snap.menuItems.size() + " items loaded. Mention any item name (e.g. Cappuccino, Espresso) for price, availability, and allergen notes.";
    }

    private String buildMathSection(QueryPlan plan, AiKnowledgeSnapshot snap, Set<String> scope) {
        scope.add("Operational Math");
        List<Double> nums = new ArrayList<>();
        Matcher m = NUMBER_PATTERN.matcher(plan.normalizedQuery);
        while (m.find()) {
            try { nums.add(Double.parseDouble(m.group(1))); } catch (Exception ignored) {}
        }

        // What-if menu item math (e.g. "if we sell 10 more Cappuccino")
        if (!plan.matchedMenuItem.isEmpty() && !nums.isEmpty()) {
            for (AiKnowledgeSnapshot.MenuRecord mr : snap.menuItems) {
                if (mr.name.equalsIgnoreCase(plan.matchedMenuItem)) {
                    double qty = nums.get(0);
                    double est = qty * mr.price;
                    return String.format(Locale.US,
                            "What-If Calculation (%s @ Rs. %.0f):\n• %.0f units × Rs. %.0f = Rs. %.0f",
                            mr.name, mr.price, qty, mr.price, est);
                }
            }
        }

        if (nums.size() >= 2) {
            double a = nums.get(0), b = nums.get(1);
            if (plan.normalizedQuery.contains("%") || plan.normalizedQuery.contains("discount")) {
                double disc = b * (a / 100.0);
                return String.format(Locale.US, "Calculation: %.1f%% of %.2f = %.2f (Net after discount: %.2f)", a, b, disc, b - disc);
            }
            if (plan.normalizedQuery.contains("+") || plan.normalizedQuery.contains("plus")) {
                return String.format(Locale.US, "Calculation: %.2f + %.2f = %.2f", a, b, a + b);
            }
            if (plan.normalizedQuery.contains("-") || plan.normalizedQuery.contains("minus")) {
                return String.format(Locale.US, "Calculation: %.2f - %.2f = %.2f", a, b, a - b);
            }
            if (plan.normalizedQuery.contains("/") && b != 0) {
                return String.format(Locale.US, "Calculation: %.2f / %.2f = %.2f", a, b, a / b);
            }
            return String.format(Locale.US, "Calculation: %.2f × %.2f = %.2f", a, b, a * b);
        }
        return "Operational Math: Provide two numbers (or a quantity + menu item name) and I will compute exact totals, discounts, or projections.";
    }

    private String buildDraftSection(QueryPlan plan, AiKnowledgeSnapshot snap, Set<String> scope) {
        scope.add("Drafting Assistant");
        String q = plan.normalizedQuery;
        if (q.contains("apology") || q.contains("guest") || q.contains("wait") || q.contains("delay")) {
            return "Guest Apology Draft:\n\"Thank you for your patience at Cafe House. Your order is currently being prioritized by our barista/kitchen team and will be served fresh shortly. Please let us know if we can offer you water while you wait.\"";
        }
        if (q.contains("restock") || q.contains("inventory") || q.contains("shortage")) {
            return "Restock Request Draft:\n" + buildInventorySection(snap, scope)
                    + "\n\nSuggested Note: \"Requesting replenishment for the low-stock items above prior to the next rush window.\"";
        }
        // Default: Shift Handover Note
        int openOrders = 0;
        for (AiKnowledgeSnapshot.OrderRecord o : snap.orders) {
            if (!"Completed".equalsIgnoreCase(o.status) && !"Cancelled".equalsIgnoreCase(o.status)) openOrders++;
        }
        return "Shift Handover Draft (" + snap.currentUserName + "):\n"
                + "• Active Orders in Queue: " + openOrders + "\n"
                + "• Tables Tracked: " + snap.tables.size() + "\n"
                + "• Action Items: Verify espresso hopper & milk stock before next shift.";
    }

    private String buildGeneralCafeAnswer(QueryPlan plan, AiKnowledgeSnapshot snap, Set<String> scope) {
        scope.add("General Cafe Guidance");
        String q = plan.normalizedQuery;
        if (q.contains("camera") || q.contains("offline") || q.contains("yolo") || q.contains("ip")) {
            return "Camera Troubleshooting: Ensure your smartphone IP Webcam and laptop are on the same Wi-Fi subnet, verify the `/video` stream URL in `computer_vision/.env`, and run `main.py --mode occupancy --firebase`.";
        }
        if (q.contains("espresso") || q.contains("bitter") || q.contains("sour") || q.contains("milk") || q.contains("foam")) {
            return "Barista SOP Tip: Target 18g dose → 36g yield in 25–30s at 93°C. Steam milk to 60–65°C with a glossy microfoam vortex before pouring.";
        }
        return "I'm ready to help with live " + (snap.roleScope == UserRole.ADMIN ? "sales, forecasts, staff, inventory, tables, and orders" : "order queues, table status, your shift, menu prep, and handover drafts")
                + ". Ask any question in natural language, or ask me to draft a note or calculate an estimate.";
    }

    private static boolean matchesStation(AiKnowledgeSnapshot.OrderRecord o, String station) {
        for (String name : o.items.keySet()) {
            String n = name.toLowerCase(Locale.ROOT);
            boolean isDrink = n.contains("coffee") || n.contains("cappuccino") || n.contains("latte")
                    || n.contains("espresso") || n.contains("tea") || n.contains("chai")
                    || n.contains("juice") || n.contains("shake");
            if ("Barista".equalsIgnoreCase(station) && isDrink) return true;
            if ("Kitchen".equalsIgnoreCase(station) && !isDrink) return true;
        }
        return false;
    }

    private static long[] windowBounds(TimeRange range) {
        Calendar cal = Calendar.getInstance(PKT);
        cal.set(Calendar.HOUR_OF_DAY, 0);
        cal.set(Calendar.MINUTE, 0);
        cal.set(Calendar.SECOND, 0);
        cal.set(Calendar.MILLISECOND, 0);
        long todayStart = cal.getTimeInMillis();
        long now = System.currentTimeMillis();
        switch (range) {
            case YESTERDAY:
                return new long[]{todayStart - 86_400_000L, todayStart - 1L};
            case THIS_WEEK:
                return new long[]{todayStart - 6L * 86_400_000L, now};
            case THIS_MONTH:
                cal.set(Calendar.DAY_OF_MONTH, 1);
                return new long[]{cal.getTimeInMillis(), now};
            case LAST_30_DAYS:
                return new long[]{todayStart - 29L * 86_400_000L, now};
            case ALL_TIME:
                return new long[]{0L, Long.MAX_VALUE};
            default:
                return new long[]{todayStart, now};
        }
    }
}
