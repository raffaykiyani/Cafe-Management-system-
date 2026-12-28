package com.example.cafemanagement;

public final class VisionModels {

    private VisionModels() {}

    public static class CameraStatusInfo {
        public final String cameraId;
        public final String label;
        public final String type;
        public final String status;
        public final boolean online;
        public final int width;
        public final int height;
        public final double inferenceFps;
        public final String modelStatus;
        public final long lastFrameAtMs;
        public final String lastError;
        public final long updatedAtMs;

        public CameraStatusInfo(
                String cameraId,
                String label,
                String type,
                String status,
                boolean online,
                int width,
                int height,
                double inferenceFps,
                String modelStatus,
                long lastFrameAtMs,
                String lastError,
                long updatedAtMs
        ) {
            this.cameraId = cameraId;
            this.label = label;
            this.type = type;
            this.status = status;
            this.online = online;
            this.width = width;
            this.height = height;
            this.inferenceFps = inferenceFps;
            this.modelStatus = modelStatus;
            this.lastFrameAtMs = lastFrameAtMs;
            this.lastError = lastError;
            this.updatedAtMs = updatedAtMs;
        }
    }

    public static class DetectionLog {
        public final String id;
        public final String tableId;
        public final String tableName;
        public final String previousStatus;
        public final String newStatus;
        public final int detectedPeopleCount;
        public final String detectionSource;
        public final long timestampMs;

        public DetectionLog(
                String id,
                String tableId,
                String tableName,
                String previousStatus,
                String newStatus,
                int detectedPeopleCount,
                String detectionSource,
                long timestampMs
        ) {
            this.id = id;
            this.tableId = tableId;
            this.tableName = tableName;
            this.previousStatus = previousStatus;
            this.newStatus = newStatus;
            this.detectedPeopleCount = detectedPeopleCount;
            this.detectionSource = detectionSource;
            this.timestampMs = timestampMs;
        }
    }
}
