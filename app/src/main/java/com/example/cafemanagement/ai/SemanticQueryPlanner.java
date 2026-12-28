package com.example.cafemanagement.ai;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Deque;
import java.util.EnumSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Typo-tolerant query planner with dynamic Firestore vocabulary matching,
 * time-range extraction, multi-intent classification, and 6-turn context tracking.
 */
public final class SemanticQueryPlanner {

    public enum Intent {
        REVENUE_ANALYTICS,
        FORECAST_REPORT,
        STAFF_ROSTER,
        LOYALTY_ANALYTICS,
        ORDER_STATUS,
        STATION_QUEUE,
        TABLE_OCCUPANCY,
        INVENTORY_STOCK,
        SHORTAGE_REPORTS,
        MY_SHIFT,
        MENU_PREP_INFO,
        MATH_WHAT_IF,
        DRAFTING,
        GENERAL_CAFE_QA
    }

    public enum TimeRange {
        TODAY("Today"),
        YESTERDAY("Yesterday"),
        THIS_WEEK("This Week"),
        THIS_MONTH("This Month"),
        LAST_30_DAYS("Last 30 Days"),
        ALL_TIME("All Recorded");

        public final String label;
        TimeRange(String label) { this.label = label; }
    }

    public static final class ConversationContext {
        public final Deque<String> recentTurns = new ArrayDeque<>();
        public String activeTable = "";
        public String activeStation = "";
        public TimeRange activeTimeRange = TimeRange.TODAY;
        public Intent lastIntent = Intent.GENERAL_CAFE_QA;

        public void recordTurn(String userText, QueryPlan plan) {
            if (recentTurns.size() >= 6) {
                recentTurns.removeFirst();
            }
            recentTurns.addLast(userText);
            if (!plan.tableFilter.isEmpty()) activeTable = plan.tableFilter;
            if (!plan.stationFilter.isEmpty()) activeStation = plan.stationFilter;
            if (plan.explicitTimeRange) activeTimeRange = plan.timeRange;
            if (!plan.intents.isEmpty()) lastIntent = plan.intents.iterator().next();
        }

        public void clear() {
            recentTurns.clear();
            activeTable = "";
            activeStation = "";
            activeTimeRange = TimeRange.TODAY;
            lastIntent = Intent.GENERAL_CAFE_QA;
        }
    }

    public static final class QueryPlan {
        public final String rawQuery;
        public final String normalizedQuery;
        public final List<String> tokens;
        public final Set<Intent> intents = EnumSet.noneOf(Intent.class);
        public final TimeRange timeRange;
        public final boolean explicitTimeRange;
        public final String tableFilter;
        public final String stationFilter;
        public final String matchedMenuItem;
        public final boolean isFollowUp;

        public QueryPlan(String rawQuery, String normalizedQuery, List<String> tokens,
                         TimeRange timeRange, boolean explicitTimeRange,
                         String tableFilter, String stationFilter,
                         String matchedMenuItem, boolean isFollowUp) {
            this.rawQuery = rawQuery;
            this.normalizedQuery = normalizedQuery;
            this.tokens = tokens;
            this.timeRange = timeRange;
            this.explicitTimeRange = explicitTimeRange;
            this.tableFilter = tableFilter;
            this.stationFilter = stationFilter;
            this.matchedMenuItem = matchedMenuItem;
            this.isFollowUp = isFollowUp;
        }
    }

    private static final Pattern TABLE_PATTERN = Pattern.compile("\\b(?:table|tbl|t)\\s*0*(\\d+)\\b");
    private static final Pattern MATH_PATTERN = Pattern.compile(
            ".*(?:\\d+.*(?:\\+|\\-|\\*|/|%|plus|minus|times|multiply|discount)|(?:if we sell|what if|how much).*\\d+).*"
    );

    public QueryPlan plan(String rawQuery, AiKnowledgeSnapshot snapshot, ConversationContext ctx) {
        String clean = rawQuery == null ? "" : rawQuery.trim();
        String norm = clean.toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9%+\\-*/.\\s]", " ").replaceAll("\\s+", " ").trim();
        List<String> tokens = norm.isEmpty() ? new ArrayList<>() : Arrays.asList(norm.split(" "));

        boolean isFollowUp = containsAny(norm, "what about", "how about", "and ", "there", "that table", "for it", "same for");

        TimeRange tr = TimeRange.TODAY;
        boolean explicitTime = false;
        if (containsAny(norm, "yesterday")) { tr = TimeRange.YESTERDAY; explicitTime = true; }
        else if (containsAny(norm, "this week", "weekly", "last 7", "past 7")) { tr = TimeRange.THIS_WEEK; explicitTime = true; }
        else if (containsAny(norm, "this month", "monthly")) { tr = TimeRange.THIS_MONTH; explicitTime = true; }
        else if (containsAny(norm, "30 day", "last month")) { tr = TimeRange.LAST_30_DAYS; explicitTime = true; }
        else if (containsAny(norm, "all time", "overall", "total history", "ever")) { tr = TimeRange.ALL_TIME; explicitTime = true; }
        else if (containsAny(norm, "today", "now", "current")) { tr = TimeRange.TODAY; explicitTime = true; }
        else if (isFollowUp && ctx != null) { tr = ctx.activeTimeRange; }

        String tableFilter = "";
        Matcher tm = TABLE_PATTERN.matcher(norm);
        if (tm.find()) {
            int num = Integer.parseInt(tm.group(1));
            tableFilter = String.format(Locale.US, "Table %02d", num);
        } else if (isFollowUp && ctx != null && !ctx.activeTable.isEmpty()) {
            tableFilter = ctx.activeTable;
        }

        String stationFilter = "";
        if (fuzzyContains(tokens, "barista") || fuzzyContains(tokens, "coffee") || fuzzyContains(tokens, "drink") || fuzzyContains(tokens, "espresso")) {
            if (containsAny(norm, "queue", "station", "order", "prep", "barista")) stationFilter = "Barista";
        }
        if (fuzzyContains(tokens, "kitchen") || fuzzyContains(tokens, "food") || fuzzyContains(tokens, "cook")) {
            if (containsAny(norm, "queue", "station", "order", "prep", "kitchen")) stationFilter = "Kitchen";
        }
        if (stationFilter.isEmpty() && isFollowUp && ctx != null) {
            stationFilter = ctx.activeStation;
        }

        String matchedMenu = findBestMenuMatch(norm, tokens, snapshot);

        QueryPlan plan = new QueryPlan(clean, norm, tokens, tr, explicitTime, tableFilter, stationFilter, matchedMenu, isFollowUp);

        // Multi-intent detection with typo tolerance
        if (fuzzyContainsAny(tokens, "revenue", "sales", "earning", "earnings", "income", "profit", "money", "turnover", "payroll", "salary", "z-report", "closing")) {
            plan.intents.add(Intent.REVENUE_ANALYTICS);
        }
        if (fuzzyContainsAny(tokens, "forecast", "predict", "projection", "trend", "tomorrow", "busiest")) {
            plan.intents.add(Intent.FORECAST_REPORT);
        }
        if (fuzzyContainsAny(tokens, "staff", "employee", "employees", "roster", "emails", "salary", "payroll", "approved", "inactive")) {
            if (!fuzzyContainsAny(tokens, "my", "own", "clock", "attendance")) {
                plan.intents.add(Intent.STAFF_ROSTER);
            }
        }
        if (fuzzyContainsAny(tokens, "loyalty", "customer", "customers", "points", "member", "members")) {
            plan.intents.add(Intent.LOYALTY_ANALYTICS);
        }
        if (fuzzyContainsAny(tokens, "order", "orders", "pending", "preparing", "ready", "completed", "ticket", "tickets", "selling", "popular", "best")) {
            plan.intents.add(Intent.ORDER_STATUS);
        }
        if (!stationFilter.isEmpty() || fuzzyContainsAny(tokens, "queue", "barista", "kitchen", "station")) {
            plan.intents.add(Intent.STATION_QUEUE);
        }
        if (!tableFilter.isEmpty() || fuzzyContainsAny(tokens, "table", "tables", "occupied", "available", "seat", "seats", "occupancy", "reserved", "cleaning")) {
            plan.intents.add(Intent.TABLE_OCCUPANCY);
        }
        if (fuzzyContainsAny(tokens, "inventory", "stock", "restock", "supply", "supplies", "low", "milk", "beans", "syrup", "cups")) {
            plan.intents.add(Intent.INVENTORY_STOCK);
        }
        if (fuzzyContainsAny(tokens, "shortage", "shortages", "missing", "alert", "alerts")) {
            plan.intents.add(Intent.SHORTAGE_REPORTS);
        }
        if (fuzzyContainsAny(tokens, "shift", "attendance", "clock", "clocked", "hours") && fuzzyContainsAny(tokens, "my", "i", "me", "own", "shift")) {
            plan.intents.add(Intent.MY_SHIFT);
        }
        if (!matchedMenu.isEmpty() || fuzzyContainsAny(tokens, "recipe", "allergen", "allergens", "dairy", "gluten", "sop", "prep", "menu", "price", "calories")) {
            plan.intents.add(Intent.MENU_PREP_INFO);
        }
        if (MATH_PATTERN.matcher(norm).matches() || containsAny(norm, "what if", "calculate", "how much would", "discount", "margin")) {
            plan.intents.add(Intent.MATH_WHAT_IF);
        }
        if (fuzzyContainsAny(tokens, "draft", "write", "compose", "message", "note", "apology", "handover", "checklist", "request")) {
            plan.intents.add(Intent.DRAFTING);
        }

        if (plan.intents.isEmpty() && isFollowUp && ctx != null && ctx.lastIntent != null) {
            plan.intents.add(ctx.lastIntent);
        }
        if (plan.intents.isEmpty()) {
            plan.intents.add(Intent.GENERAL_CAFE_QA);
        }
        return plan;
    }

    private static String findBestMenuMatch(String norm, List<String> tokens, AiKnowledgeSnapshot snapshot) {
        if (snapshot == null || snapshot.menuItems.isEmpty()) return "";
        String bestName = "";
        int bestScore = 0;
        for (AiKnowledgeSnapshot.MenuRecord m : snapshot.menuItems) {
            String mn = m.name.toLowerCase(Locale.ROOT);
            if (norm.contains(mn)) return m.name;
            int score = 0;
            for (String mTok : mn.split("\\s+")) {
                if (mTok.length() >= 3 && fuzzyContains(tokens, mTok)) score++;
            }
            if (score > bestScore) {
                bestScore = score;
                bestName = m.name;
            }
        }
        return bestScore > 0 ? bestName : "";
    }

    private static boolean containsAny(String hay, String... needles) {
        for (String n : needles) {
            if (hay.contains(n)) return true;
        }
        return false;
    }

    private static boolean fuzzyContainsAny(List<String> tokens, String... targets) {
        for (String t : targets) {
            if (fuzzyContains(tokens, t)) return true;
        }
        return false;
    }

    public static boolean fuzzyContains(List<String> tokens, String target) {
        for (String tok : tokens) {
            if (tok.equals(target)) return true;
            if (target.length() >= 4 && tok.length() >= 4 && levenshtein(tok, target) <= (target.length() >= 7 ? 2 : 1)) {
                return true;
            }
        }
        return false;
    }

    public static int levenshtein(String a, String b) {
        int[] dp = new int[b.length() + 1];
        for (int j = 0; j <= b.length(); j++) dp[j] = j;
        for (int i = 1; i <= a.length(); i++) {
            int prev = i - 1;
            dp[0] = i;
            for (int j = 1; j <= b.length(); j++) {
                int temp = dp[j];
                int cost = a.charAt(i - 1) == b.charAt(j - 1) ? 0 : 1;
                dp[j] = Math.min(Math.min(dp[j] + 1, dp[j - 1] + 1), prev + cost);
                prev = temp;
            }
        }
        return dp[b.length()];
    }
}
