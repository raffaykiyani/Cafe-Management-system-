package com.example.cafemanagement.admin;

public final class AdminModels {

    private AdminModels() {}

    public static class StaffMember {
        public String uid;
        public String name;
        public String email;
        public String role;
        public String phone;
        public String shift;
        public boolean active;
        public boolean approved;
        public long createdAt;

        public StaffMember(
                String uid,
                String name,
                String email,
                String role,
                String phone,
                String shift,
                boolean active,
                boolean approved,
                long createdAt
        ) {
            this.uid = uid;
            this.name = name;
            this.email = email;
            this.role = role;
            this.phone = phone;
            this.shift = shift;
            this.active = active;
            this.approved = approved;
            this.createdAt = createdAt;
        }
    }

    public static class ShortageReport {
        public String id;
        public String itemName;
        public double currentQuantity;
        public String unit;
        public double requestedQuantity;
        public String notes;
        public String status;
        public String reportedBy;
        public String resolutionNotes;
        public long createdAt;
        public long resolvedAt;

        public ShortageReport(
                String id,
                String itemName,
                double currentQuantity,
                String unit,
                double requestedQuantity,
                String notes,
                String status,
                String reportedBy,
                String resolutionNotes,
                long createdAt,
                long resolvedAt
        ) {
            this.id = id;
            this.itemName = itemName;
            this.currentQuantity = currentQuantity;
            this.unit = unit;
            this.requestedQuantity = requestedQuantity;
            this.notes = notes;
            this.status = status;
            this.reportedBy = reportedBy;
            this.resolutionNotes = resolutionNotes;
            this.createdAt = createdAt;
            this.resolvedAt = resolvedAt;
        }
    }

    public static class AiChatMessage {
        public String text;
        public boolean isUser;
        public boolean isNotice;
        public long timestamp;
        public String dataScope;

        public AiChatMessage(String text, boolean isUser, boolean isNotice, long timestamp) {
            this(text, isUser, isNotice, timestamp, "");
        }

        public AiChatMessage(String text, boolean isUser, boolean isNotice, long timestamp, String dataScope) {
            this.text = text;
            this.isUser = isUser;
            this.isNotice = isNotice;
            this.timestamp = timestamp;
            this.dataScope = dataScope != null ? dataScope : "";
        }
    }
}
