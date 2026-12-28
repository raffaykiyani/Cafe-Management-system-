
package com.example.cafemanagement;

import java.util.ArrayList;
import java.util.Locale;

public class TableData {

    public static final ArrayList<CafeTable> tables = new ArrayList<>();
    public static final ArrayList<Reservation> reservations = new ArrayList<>();

    private static boolean initialized = false;

    // Table model
    public static class CafeTable {

        public String id;
        public String name;
        public int seats;
        public String status;
        public String location;

        // Computer Vision & Occupancy Telemetry (optional / backward-compatible)
        public String occupancySource = "manual";
        public int detectedPeopleCount = 0;
        public long occupancyStartedAt = 0L;
        public long lastOccupancyUpdate = 0L;
        public String cameraStatus = "Offline";
        public String cameraId = "";
        public String zoneId = "";
        public double detectionConfidence = 0.0;
        public boolean manualOverride = false;

        public CafeTable(String name, int seats, String status, String location) {
            this.name = name;
            this.seats = seats;
            this.status = status;
            this.location = location;
        }
    }

    // Reservation model
    public static class Reservation {

        public String id;
        public String tableId;
        public String tableName;
        public String customerName;
        public int guests;
        public String date;
        public String startTime;
        public String endTime;
        public String status;

        public Reservation(
                String tableName,
                String customerName,
                int guests,
                String date,
                String startTime,
                String endTime
        ) {
            this.tableName = tableName;
            this.customerName = customerName;
            this.guests = guests;
            this.date = date;
            this.startTime = startTime;
            this.endTime = endTime;
            this.status = "Reserved";
        }
    }

    // Load sample tables only once
    public static void initialize() {

        if (initialized) {
            return;
        }

        for (int i = 1; i <= 12; i++) {

            String name = String.format(
                    Locale.getDefault(),
                    "Table %02d",
                    i
            );

            String status = i <= 8 ? "Available" : "Occupied";

            tables.add(new CafeTable(
                    name,
                    4,
                    status,
                    "Indoor"
            ));
        }

        initialized = true;
    }

    // Check duplicate table names
    public static boolean tableExists(String name) {

        for (CafeTable table : tables) {

            if (table.name.equalsIgnoreCase(name.trim())) {
                return true;
            }
        }

        return false;
    }

    // Check reservation time overlap
    public static boolean hasReservationConflict(
            String tableName,
            String date,
            String startTime,
            String endTime
    ) {

        int newStart = timeToMinutes(startTime);
        int newEnd = timeToMinutes(endTime);

        for (Reservation reservation : reservations) {

            if (!reservation.status.equals("Cancelled")
                    && reservation.tableName.equalsIgnoreCase(tableName)
                    && reservation.date.equals(date)) {

                int existingStart = timeToMinutes(reservation.startTime);
                int existingEnd = timeToMinutes(reservation.endTime);

                boolean overlaps =
                        newStart < existingEnd
                                && existingStart < newEnd;

                if (overlaps) {
                    return true;
                }
            }
        }

        return false;
    }
    public static boolean hasActiveReservation(String tableName) {

        for (Reservation reservation : reservations) {

            if (reservation.tableName.equalsIgnoreCase(tableName)
                    && !reservation.status.equals("Cancelled")) {

                return true;
            }
        }

        return false;
    }
    // Convert HH:mm into minutes
    public static int timeToMinutes(String time) {

        String[] parts = time.split(":");

        int hours = Integer.parseInt(parts[0]);
        int minutes = Integer.parseInt(parts[1]);

        return hours * 60 + minutes;
    }
}
