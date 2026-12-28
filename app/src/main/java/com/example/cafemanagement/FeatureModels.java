package com.example.cafemanagement;

public final class FeatureModels {

    private FeatureModels() {}

    public static class Customer {
        public String id;
        public String name;
        public String phone;
        public int points;
        public double totalSpent;
        public int visits;
        public long createdAt;

        public Customer(String id, String name, String phone, int points,
                        double totalSpent, int visits, long createdAt) {
            this.id = id;
            this.name = name;
            this.phone = phone;
            this.points = points;
            this.totalSpent = totalSpent;
            this.visits = visits;
            this.createdAt = createdAt;
        }
    }

    public static class ShiftRecord {
        public String id;
        public String staffUid;
        public String staffName;
        public String staffRole;
        public String shiftName;
        public long clockInAt;
        public long clockOutAt;
        public String status;

        public ShiftRecord(String id, String staffUid, String staffName, String staffRole,
                           String shiftName, long clockInAt, long clockOutAt, String status) {
            this.id = id;
            this.staffUid = staffUid;
            this.staffName = staffName;
            this.staffRole = staffRole;
            this.shiftName = shiftName;
            this.clockInAt = clockInAt;
            this.clockOutAt = clockOutAt;
            this.status = status;
        }
    }
}
