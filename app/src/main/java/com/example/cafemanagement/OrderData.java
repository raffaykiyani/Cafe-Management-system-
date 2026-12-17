
package com.example.cafemanagement;

import java.util.ArrayList;
import java.util.Calendar;
import java.util.LinkedHashMap;
import java.util.Map;

public class OrderData {

    public static final ArrayList<CafeOrder> orders = new ArrayList<>();

    // Order statuses
    public static final String PENDING = "Pending";
    public static final String PREPARING = "Preparing";
    public static final String READY = "Ready";
    public static final String COMPLETED = "Completed";
    public static final String CANCELLED = "Cancelled";

    // Payment statuses
    public static final String UNPAID = "Unpaid";
    public static final String PAID = "Paid";

    // Payment methods
    public static final String CASH = "Cash";
    public static final String CARD = "Card";
    public static final String MOBILE_WALLET = "Mobile Wallet";


    public static class CafeOrder {

        public String id;
        public int orderNumber;

        public String tableName;

        // Item names and quantities
        public Map<String, Integer> items;

        // Snapshot of each item's unit price when the order is placed
        public Map<String, Integer> itemPrices;

        public double total;

        public String status;

        public long createdAt;

        // Payment information
        public String paymentStatus;
        public String paymentMethod;
        public long paidAt;


        // Existing constructor retained for compatibility
        public CafeOrder(
                String tableName,
                Map<String, Integer> items,
                double total
        ) {
            this(tableName, items, total, new LinkedHashMap<>());
        }


        // New constructor with item price snapshots
        public CafeOrder(
                String tableName,
                Map<String, Integer> items,
                double total,
                Map<String, Integer> itemPrices
        ) {

            this.tableName = tableName;

            this.items = new LinkedHashMap<>(items);

            this.itemPrices = new LinkedHashMap<>(itemPrices);

            this.total = total;

            this.status = PENDING;

            this.createdAt = System.currentTimeMillis();

            // New orders are unpaid by default
            this.paymentStatus = UNPAID;

            this.paymentMethod = "";

            this.paidAt = 0;
        }
    }


    // Update order status
    public static void updateOrderStatus(
            CafeOrder order,
            String newStatus
    ) {
        if (order == null) {
            return;
        }

        order.status = newStatus;
    }


    // Count orders by status
    public static int getStatusCount(String status) {

        int count = 0;

        for (CafeOrder order : orders) {

            if (order.status.equals(status)) {
                count++;
            }
        }

        return count;
    }


    // Count orders created today
    public static int getTodayOrderCount() {

        int count = 0;

        long startOfToday = getStartOfToday();

        for (CafeOrder order : orders) {

            if (order.createdAt >= startOfToday) {
                count++;
            }
        }

        return count;
    }


    // Count today's unpaid orders
    public static int getTodayUnpaidCount() {

        int count = 0;

        long startOfToday = getStartOfToday();

        for (CafeOrder order : orders) {

            if (order.createdAt >= startOfToday
                    && UNPAID.equals(order.paymentStatus)
                    && !CANCELLED.equals(order.status)) {

                count++;
            }
        }

        return count;
    }


    // Count orders paid today
    public static int getTodayPaidCount() {

        int count = 0;

        long startOfToday = getStartOfToday();

        for (CafeOrder order : orders) {

            if (order.paidAt >= startOfToday
                    && PAID.equals(order.paymentStatus)) {

                count++;
            }
        }

        return count;
    }


    // Calculate revenue collected today
    public static double getTodayRevenue() {

        double revenue = 0;

        long startOfToday = getStartOfToday();

        for (CafeOrder order : orders) {

            if (order.paidAt >= startOfToday
                    && PAID.equals(order.paymentStatus)
                    && !CANCELLED.equals(order.status)) {

                revenue += order.total;
            }
        }

        return revenue;
    }


    // Record an actual customer payment
    public static boolean recordPayment(
            CafeOrder order,
            String method
    ) {

        if (order == null) {
            return false;
        }

        if (CANCELLED.equals(order.status)) {
            return false;
        }

        if (PAID.equals(order.paymentStatus)) {
            return false;
        }

        if (!CASH.equals(method)
                && !CARD.equals(method)
                && !MOBILE_WALLET.equals(method)) {

            return false;
        }

        order.paymentStatus = PAID;
        order.paymentMethod = method;
        order.paidAt = System.currentTimeMillis();

        return true;
    }


    // Get the start of the current day
    private static long getStartOfToday() {

        Calendar calendar = Calendar.getInstance();

        calendar.set(Calendar.HOUR_OF_DAY, 0);
        calendar.set(Calendar.MINUTE, 0);
        calendar.set(Calendar.SECOND, 0);
        calendar.set(Calendar.MILLISECOND, 0);

        return calendar.getTimeInMillis();
    }
}
