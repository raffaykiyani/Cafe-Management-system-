package com.example.cafemanagement.vision;

import android.content.Context;
import android.graphics.RectF;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.BufferedReader;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * Loads on-device camera, model, and normalized table ROI zone configuration
 * from {@code app/src/main/assets/camera_config.json}.
 *
 * Replaces the legacy Python config files:
 * - computer_vision/config/camera_config.json
 * - computer_vision/config/table_zones.json
 * - computer_vision/config/model_config.json
 */
public class VisionZoneConfig {

    public static class TableZone {
        public final String tableId;
        public final String tableName;
        public final RectF normalizedRect; // (x1, y1, x2, y2) in [0..1]
        public final float minIou;

        public TableZone(String tableId, String tableName, float x1, float y1, float x2, float y2, float minIou) {
            this.tableId = tableId;
            this.tableName = tableName;
            this.normalizedRect = new RectF(
                    Math.max(0f, Math.min(1f, x1)),
                    Math.max(0f, Math.min(1f, y1)),
                    Math.max(0f, Math.min(1f, x2)),
                    Math.max(0f, Math.min(1f, y2))
            );
            this.minIou = minIou;
        }
    }

    public final String cameraId;
    public final String label;
    public final String modelFile;
    public final String labelsFile;
    public final float confidenceThreshold;
    public final float iouThreshold;
    public final long targetInferenceIntervalMs;
    public final long firestoreSyncIntervalMs;
    public final Set<String> orderInventoryClasses;
    public final List<TableZone> zones;

    private VisionZoneConfig(
            String cameraId,
            String label,
            String modelFile,
            String labelsFile,
            float confidenceThreshold,
            float iouThreshold,
            long targetInferenceIntervalMs,
            long firestoreSyncIntervalMs,
            Set<String> orderInventoryClasses,
            List<TableZone> zones
    ) {
        this.cameraId = cameraId;
        this.label = label;
        this.modelFile = modelFile;
        this.labelsFile = labelsFile;
        this.confidenceThreshold = confidenceThreshold;
        this.iouThreshold = iouThreshold;
        this.targetInferenceIntervalMs = targetInferenceIntervalMs;
        this.firestoreSyncIntervalMs = firestoreSyncIntervalMs;
        this.orderInventoryClasses = orderInventoryClasses;
        this.zones = zones;
    }

    public static VisionZoneConfig loadFromAssets(Context context) {
        String cameraId = "cam_device_back";
        String label = "On-Device Mobile Camera";
        String modelFile = "yolov8n.tflite";
        String labelsFile = "labels.txt";
        float conf = 0.40f;
        float iou = 0.45f;
        long inferenceIntervalMs = 150L;
        long syncIntervalMs = 5000L;
        Set<String> itemClasses = new HashSet<>();
        List<TableZone> zones = new ArrayList<>();

        try (InputStream is = context.getAssets().open("camera_config.json");
             BufferedReader reader = new BufferedReader(new InputStreamReader(is, StandardCharsets.UTF_8))) {
            StringBuilder sb = new StringBuilder();
            String line;
            while ((line = reader.readLine()) != null) {
                sb.append(line);
            }
            JSONObject root = new JSONObject(sb.toString());
            cameraId = root.optString("camera_id", cameraId);
            label = root.optString("label", label);
            modelFile = root.optString("model_file", modelFile);
            labelsFile = root.optString("labels_file", labelsFile);
            conf = (float) root.optDouble("confidence_threshold", conf);
            iou = (float) root.optDouble("iou_threshold", iou);
            inferenceIntervalMs = root.optLong("target_inference_interval_ms", inferenceIntervalMs);
            syncIntervalMs = root.optLong("firestore_sync_interval_ms", syncIntervalMs);

            JSONArray classesArr = root.optJSONArray("order_inventory_classes");
            if (classesArr != null) {
                for (int i = 0; i < classesArr.length(); i++) {
                    String cls = classesArr.optString(i, "").trim().toLowerCase();
                    if (!cls.isEmpty()) {
                        itemClasses.add(cls);
                    }
                }
            }

            JSONArray zonesArr = root.optJSONArray("zones");
            if (zonesArr != null) {
                for (int i = 0; i < zonesArr.length(); i++) {
                    JSONObject z = zonesArr.optJSONObject(i);
                    if (z == null) continue;
                    String tid = z.optString("table_id", "table_" + (i + 1));
                    String tname = z.optString("table_name", tid);
                    float x1 = (float) z.optDouble("x1", 0.0);
                    float y1 = (float) z.optDouble("y1", 0.0);
                    float x2 = (float) z.optDouble("x2", 0.0);
                    float y2 = (float) z.optDouble("y2", 0.0);
                    float minIou = (float) z.optDouble("min_iou", 0.10);
                    zones.add(new TableZone(tid, tname, x1, y1, x2, y2, minIou));
                }
            }
        } catch (Exception ignored) {
            // Fall back to defaults if camera_config.json is missing or malformed
        }

        return new VisionZoneConfig(
                cameraId,
                label,
                modelFile,
                labelsFile,
                conf,
                iou,
                Math.max(100L, inferenceIntervalMs),
                Math.max(2000L, syncIntervalMs),
                itemClasses,
                zones
        );
    }
}
