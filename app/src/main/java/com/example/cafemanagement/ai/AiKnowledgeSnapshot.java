package com.example.cafemanagement.ai;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;

/**
 * Role-scoped snapshot of live Firestore data used by SemanticQueryPlanner and ReasoningAndDraftingEngine.
 * Pure Java POJOs so JVM unit tests run without Android or Firebase dependencies.
 */
public final class AiKnowledgeSnapshot {

    public static final class OrderRecord {
        public final int orderNumber;
        public final String tableName;
        public final String status;
        public final String paymentStatus;
        public final double total;
        public final long createdAtMs;
        public final Map<String, Integer> items;

        public OrderRecord(int orderNumber, String tableName, String status, String paymentStatus,
                           double total, long createdAtMs, Map<String, Integer> items) {
            this.orderNumber = orderNumber;
            this.tableName = tableName == null ? "" : tableName;
            this.status = status == null ? "" : status;
            this.paymentStatus = paymentStatus == null ? "" : paymentStatus;
            this.total = total;
            this.createdAtMs = createdAtMs;
            this.items = items == null ? Collections.emptyMap() : items;
        }
    }

    public static final class MenuRecord {
        public final String name;
        public final String category;
        public final double price;
        public final boolean available;
        public final String description;

        public MenuRecord(String name, String category, double price, boolean available, String description) {
            this.name = name == null ? "" : name;
            this.category = category == null ? "" : category;
            this.price = price;
            this.available = available;
            this.description = description == null ? "" : description;
        }
    }

    public static final class TableRecord {
        public final String name;
        public final int seats;
        public final String status;
        public final String location;
        public final int detectedPeople;

        public TableRecord(String name, int seats, String status, String location, int detectedPeople) {
            this.name = name == null ? "" : name;
            this.seats = seats;
            this.status = status == null ? "Available" : status;
            this.location = location == null ? "Indoor" : location;
            this.detectedPeople = detectedPeople;
        }
    }

    public static final class InventoryRecord {
        public final String name;
        public final double quantity;
        public final double minimumStock;
        public final String unit;

        public InventoryRecord(String name, double quantity, double minimumStock, String unit) {
            this.name = name == null ? "" : name;
            this.quantity = quantity;
            this.minimumStock = minimumStock;
            this.unit = unit == null ? "units" : unit;
        }

        public boolean isLowStock() {
            return quantity <= minimumStock;
        }
    }

    public static final class ShortageRecord {
        public final String itemName;
        public final String status;
        public final double requestedQuantity;
        public final String unit;

        public ShortageRecord(String itemName, String status, double requestedQuantity, String unit) {
            this.itemName = itemName == null ? "" : itemName;
            this.status = status == null ? "Pending" : status;
            this.requestedQuantity = requestedQuantity;
            this.unit = unit == null ? "units" : unit;
        }
    }

    public static final class StaffRecord {
        public final String name;
        public final String email;
        public final String role;
        public final String shift;
        public final boolean active;
        public final boolean approved;

        public StaffRecord(String name, String email, String role, String shift, boolean active, boolean approved) {
            this.name = name == null ? "" : name;
            this.email = email == null ? "" : email;
            this.role = role == null ? "" : role;
            this.shift = shift == null ? "" : shift;
            this.active = active;
            this.approved = approved;
        }
    }

    public static final class ShiftRecord {
        public final String staffName;
        public final String shiftName;
        public final String status;
        public final long clockInAtMs;
        public final long clockOutAtMs;

        public ShiftRecord(String staffName, String shiftName, String status, long clockInAtMs, long clockOutAtMs) {
            this.staffName = staffName == null ? "" : staffName;
            this.shiftName = shiftName == null ? "" : shiftName;
            this.status = status == null ? "" : status;
            this.clockInAtMs = clockInAtMs;
            this.clockOutAtMs = clockOutAtMs;
        }
    }

    public final UserRole roleScope;
    public final String currentUserName;
    public final long fetchedAtMs;
    public final boolean offlineOrError;
    public final String errorMessage;

    public final List<OrderRecord> orders = new ArrayList<>();
    public final List<MenuRecord> menuItems = new ArrayList<>();
    public final List<TableRecord> tables = new ArrayList<>();
    public final List<InventoryRecord> inventoryItems = new ArrayList<>();
    public final List<ShortageRecord> shortageReports = new ArrayList<>();
    public final List<StaffRecord> staffMembers = new ArrayList<>();
    public final List<ShiftRecord> myShifts = new ArrayList<>();
    public int loyaltyCustomerCount = 0;
    public int loyaltyTotalPoints = 0;
    public int activeReservationCount = 0;

    public AiKnowledgeSnapshot(UserRole roleScope, String currentUserName, long fetchedAtMs,
                               boolean offlineOrError, String errorMessage) {
        this.roleScope = roleScope;
        this.currentUserName = currentUserName == null ? "" : currentUserName;
        this.fetchedAtMs = fetchedAtMs;
        this.offlineOrError = offlineOrError;
        this.errorMessage = errorMessage == null ? "" : errorMessage;
    }

    public boolean isCompletelyEmpty() {
        return orders.isEmpty() && menuItems.isEmpty() && tables.isEmpty()
                && inventoryItems.isEmpty() && shortageReports.isEmpty();
    }
}
