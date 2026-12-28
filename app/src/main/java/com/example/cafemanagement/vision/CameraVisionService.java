package com.example.cafemanagement.vision;

import android.Manifest;
import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.content.pm.ServiceInfo;
import android.os.Binder;
import android.os.Build;
import android.os.Handler;
import android.os.IBinder;
import android.os.Looper;
import android.util.Log;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.camera.core.CameraSelector;
import androidx.camera.core.ImageAnalysis;
import androidx.camera.core.Preview;
import androidx.camera.lifecycle.ProcessCameraProvider;
import androidx.camera.view.PreviewView;
import androidx.core.app.NotificationCompat;
import androidx.core.app.ServiceCompat;
import androidx.core.content.ContextCompat;
import androidx.lifecycle.LifecycleService;

import com.example.cafemanagement.R;
import com.example.cafemanagement.TableOccupancyDashboardActivity;
import com.google.common.util.concurrent.ListenableFuture;
import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.firestore.DocumentSnapshot;
import com.google.firebase.firestore.FieldValue;
import com.google.firebase.firestore.FirebaseFirestore;
import com.google.firebase.firestore.ListenerRegistration;
import com.google.firebase.firestore.SetOptions;

import java.util.HashMap;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * Android Foreground Service running 100% on-device CameraX + YOLOv8 TFLite inference.
 *
 * Replaces the legacy desktop Python runtime (computer_vision/main.py) and IP camera
 * stream dependency completely. Syncs table occupancy, camera health, and detection logs
 * directly to Firebase Firestore.
 */
public class CameraVisionService extends LifecycleService {

    private static final String TAG = "CameraVisionService";
    private static final String CHANNEL_ID = "cafe_vision_channel";
    private static final String CHANNEL_NAME = "Cafe Vision Active";
    private static final int NOTIFICATION_ID = 4102;

    public static final String ACTION_START = "com.example.cafemanagement.vision.START";
    public static final String ACTION_STOP = "com.example.cafemanagement.vision.STOP";

    public static class VisionSnapshot {
        public final String cameraStatus;
        public final String modelStatus;
        public final String lastError;
        public final double fps;
        public final int totalPeople;
        public final int totalTables;
        public final int occupiedTables;
        public final int availableTables;
        public final YoloTfliteAnalyzer.FrameAnalysisResult lastResult;

        public VisionSnapshot(
                String cameraStatus,
                String modelStatus,
                String lastError,
                double fps,
                int totalPeople,
                int totalTables,
                int occupiedTables,
                int availableTables,
                YoloTfliteAnalyzer.FrameAnalysisResult lastResult
        ) {
            this.cameraStatus = cameraStatus;
            this.modelStatus = modelStatus;
            this.lastError = lastError;
            this.fps = fps;
            this.totalPeople = totalPeople;
            this.totalTables = totalTables;
            this.occupiedTables = occupiedTables;
            this.availableTables = availableTables;
            this.lastResult = lastResult;
        }
    }

    public interface VisionListener {
        void onVisionUpdate(VisionSnapshot snapshot);
    }

    public class VisionBinder extends Binder {
        public CameraVisionService getService() {
            return CameraVisionService.this;
        }
    }

    private final IBinder binder = new VisionBinder();
    private final Handler mainHandler = new Handler(Looper.getMainLooper());
    private final Object analyzerLock = new Object();

    private ExecutorService inferenceExecutor;
    private VisionZoneConfig config;
    private YoloTfliteAnalyzer analyzer;
    private ProcessCameraProvider cameraProvider;
    private Preview.SurfaceProvider attachedSurfaceProvider;

    private FirebaseFirestore firestore;
    private ListenerRegistration tableOverrideListener;
    private final Map<String, String> protectedTableStatuses = new HashMap<>();
    private final java.util.Set<String> knownTableIds = new java.util.HashSet<>();
    private final java.util.List<DocumentSnapshot> cachedTableDocs = new java.util.ArrayList<>();
    private volatile String targetTableId = null; // null = auto-select 1st Firestore table; "ALL" = all tables grid
    private final Map<String, String> lastWrittenTableStatus = new HashMap<>();
    private final Map<String, Integer> lastWrittenPeopleCount = new HashMap<>();

    private VisionListener listener;
    private volatile boolean isRunning = false;
    private volatile long lastInferenceAtMs = 0L;
    private volatile long lastFirestoreTableSyncMs = 0L;
    private volatile long lastFirestoreCamSyncMs = 0L;
    private volatile double smoothedFps = 0.0;
    private volatile String cameraStatus = "STARTING";
    private volatile String runtimeError = "";
    private volatile VisionSnapshot latestSnapshot;

    @Override
    public void onCreate() {
        super.onCreate();
        createNotificationChannel();
        inferenceExecutor = Executors.newSingleThreadExecutor();
        config = VisionZoneConfig.loadFromAssets(this);
        analyzer = new YoloTfliteAnalyzer(this, config);
        firestore = FirebaseFirestore.getInstance();
        startTableOverrideListener();

        latestSnapshot = new VisionSnapshot(
                cameraStatus,
                analyzer.getModelStatus(),
                analyzer.getLastError(),
                0.0,
                0,
                config.zones.size(),
                0,
                config.zones.size(),
                null
        );
    }

    @Override
    public int onStartCommand(@Nullable Intent intent, int flags, int startId) {
        super.onStartCommand(intent, flags, startId);
        String action = intent != null ? intent.getAction() : ACTION_START;
        if (ACTION_STOP.equals(action)) {
            stopVision();
            return START_NOT_STICKY;
        }

        if (!hasCameraPermission()) {
            cameraStatus = "NO_PERMISSION";
            publishSnapshot(null);
            stopSelf();
            return START_NOT_STICKY;
        }

        startForegroundNotification("Starting on-device Cafe Vision...");
        if (!isRunning) {
            isRunning = true;
            startCamera();
        }
        return START_STICKY;
    }

    @Nullable
    @Override
    public IBinder onBind(@NonNull Intent intent) {
        super.onBind(intent);
        return binder;
    }

    public void setVisionListener(@Nullable VisionListener listener) {
        this.listener = listener;
        if (listener != null && latestSnapshot != null) {
            mainHandler.post(() -> listener.onVisionUpdate(latestSnapshot));
        }
    }

    public boolean isRunning() {
        return isRunning;
    }

    /**
     * Stops camera capture, removes the foreground notification, and requests service shutdown.
     * Safe to call even while an Activity is bound.
     */
    public void stopVision() {
        isRunning = false;
        cameraStatus = "OFFLINE";
        listener = null;
        attachedSurfaceProvider = null;
        if (Looper.myLooper() == Looper.getMainLooper()) {
            if (cameraProvider != null) {
                try {
                    cameraProvider.unbindAll();
                } catch (Exception ignored) {}
            }
        } else {
            mainHandler.post(() -> {
                if (cameraProvider != null) {
                    try {
                        cameraProvider.unbindAll();
                    } catch (Exception ignored) {}
                }
            });
        }
        ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_REMOVE);
        stopSelf();
    }

    public VisionSnapshot getLatestSnapshot() {
        return latestSnapshot;
    }

    /**
     * Attaches a PreviewView from the visible Activity without interrupting ImageAnalysis.
     */
    public void attachPreview(@Nullable PreviewView previewView) {
        this.attachedSurfaceProvider = previewView != null ? previewView.getSurfaceProvider() : null;
        if (cameraProvider != null && isRunning) {
            mainHandler.post(this::bindCameraUseCases);
        }
    }

    public void detachPreview() {
        this.attachedSurfaceProvider = null;
        if (cameraProvider != null && isRunning) {
            mainHandler.post(this::bindCameraUseCases);
        }
    }

    /**
     * Sets which Firestore table this camera is monitoring (e.g. a specific table doc ID,
     * or "ALL" for multi-table overhead grid). Defaults to the first table in Firestore (1 zone).
     */
    public void setTargetTableId(@Nullable String tableId) {
        this.targetTableId = tableId;
        rebuildZonesFromCache();
    }

    @Nullable
    public String getTargetTableId() {
        return targetTableId;
    }

    private boolean hasCameraPermission() {
        return ContextCompat.checkSelfPermission(this, Manifest.permission.CAMERA)
                == PackageManager.PERMISSION_GRANTED;
    }

    private void createNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            NotificationChannel channel = new NotificationChannel(
                    CHANNEL_ID,
                    CHANNEL_NAME,
                    NotificationManager.IMPORTANCE_LOW
            );
            channel.setDescription("On-device YOLOv8 camera monitoring for table occupancy and smart order recognition");
            NotificationManager nm = getSystemService(NotificationManager.class);
            if (nm != null) {
                nm.createNotificationChannel(channel);
            }
        }
    }

    private void startForegroundNotification(String contentText) {
        Notification notification = buildNotification(contentText);
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            ServiceCompat.startForeground(
                    this,
                    NOTIFICATION_ID,
                    notification,
                    ServiceInfo.FOREGROUND_SERVICE_TYPE_CAMERA
            );
        } else {
            startForeground(NOTIFICATION_ID, notification);
        }
    }

    private Notification buildNotification(String contentText) {
        Intent openIntent = new Intent(this, TableOccupancyDashboardActivity.class);
        openIntent.setFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP | Intent.FLAG_ACTIVITY_CLEAR_TOP);
        PendingIntent pendingIntent = PendingIntent.getActivity(
                this,
                0,
                openIntent,
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE
        );

        Intent stopIntent = new Intent(this, CameraVisionService.class);
        stopIntent.setAction(ACTION_STOP);
        PendingIntent stopPending = PendingIntent.getService(
                this,
                1,
                stopIntent,
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE
        );

        return new NotificationCompat.Builder(this, CHANNEL_ID)
                .setContentTitle(CHANNEL_NAME)
                .setContentText(contentText)
                .setSmallIcon(R.drawable.ic_table)
                .setOngoing(true)
                .setOnlyAlertOnce(true)
                .setContentIntent(pendingIntent)
                .addAction(0, "Stop", stopPending)
                .build();
    }

    private void updateNotification(String text) {
        NotificationManager nm = getSystemService(NotificationManager.class);
        if (nm != null && isRunning) {
            nm.notify(NOTIFICATION_ID, buildNotification(text));
        }
    }

    private void startCamera() {
        ListenableFuture<ProcessCameraProvider> future = ProcessCameraProvider.getInstance(this);
        future.addListener(() -> {
            try {
                cameraProvider = future.get();
                cameraStatus = "ONLINE";
                publishSnapshot(null);
                bindCameraUseCases();
            } catch (Exception e) {
                cameraStatus = "ERROR";
                Log.e(TAG, "Failed to initialize CameraX", e);
                publishSnapshot(null);
            }
        }, ContextCompat.getMainExecutor(this));
    }

    private void bindCameraUseCases() {
        if (cameraProvider == null || !isRunning) return;
        cameraProvider.unbindAll();

        CameraSelector cameraSelector = CameraSelector.DEFAULT_BACK_CAMERA;

        ImageAnalysis imageAnalysis = new ImageAnalysis.Builder()
                .setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST)
                .build();

        imageAnalysis.setAnalyzer(inferenceExecutor, imageProxy -> {
            try {
                long now = System.currentTimeMillis();
                if (!isRunning || (now - lastInferenceAtMs) < config.targetInferenceIntervalMs) {
                    return;
                }
                long delta = now - lastInferenceAtMs;
                lastInferenceAtMs = now;
                if (delta > 0 && delta < 5000) {
                    double instantFps = 1000.0 / delta;
                    smoothedFps = smoothedFps == 0.0 ? instantFps : (smoothedFps * 0.7 + instantFps * 0.3);
                }

                YoloTfliteAnalyzer.FrameAnalysisResult result;
                synchronized (analyzerLock) {
                    YoloTfliteAnalyzer currentAnalyzer = analyzer;
                    if (!isRunning || currentAnalyzer == null) {
                        return;
                    }
                    result = currentAnalyzer.analyze(imageProxy);
                }
                if (!isRunning) return;
                runtimeError = "";
                publishSnapshot(result);
                syncToFirestoreIfDue(result, now);
            } catch (Throwable t) {
                runtimeError = "Inference error: " + t.getMessage();
                Log.e(TAG, "Frame analysis error", t);
                publishSnapshot(null);
            } finally {
                imageProxy.close();
            }
        });

        try {
            if (attachedSurfaceProvider != null) {
                Preview preview = new Preview.Builder().build();
                preview.setSurfaceProvider(attachedSurfaceProvider);
                cameraProvider.bindToLifecycle(this, cameraSelector, preview, imageAnalysis);
            } else {
                cameraProvider.bindToLifecycle(this, cameraSelector, imageAnalysis);
            }
        } catch (Exception e) {
            cameraStatus = "BIND_ERROR";
            Log.e(TAG, "CameraX bindToLifecycle failed", e);
            publishSnapshot(null);
        }
    }

    private void publishSnapshot(@Nullable YoloTfliteAnalyzer.FrameAnalysisResult result) {
        YoloTfliteAnalyzer currentAnalyzer = analyzer;
        int people = result != null ? result.totalPeople : 0;
        int total = currentAnalyzer != null ? currentAnalyzer.getActiveZoneCount() : config.zones.size();
        int occ = result != null ? result.occupiedTables : 0;
        int avail = result != null ? result.availableTables : total;

        String modelSt = currentAnalyzer != null ? currentAnalyzer.getModelStatus() : "STOPPED";
        String analyzerErr = currentAnalyzer != null ? currentAnalyzer.getLastError() : "";
        String err = (runtimeError != null && !runtimeError.isEmpty())
                ? runtimeError
                : analyzerErr;
        VisionSnapshot snap = new VisionSnapshot(
                cameraStatus,
                modelSt,
                err,
                smoothedFps,
                people,
                total,
                occ,
                avail,
                result
        );
        latestSnapshot = snap;

        if (listener != null) {
            mainHandler.post(() -> {
                if (listener != null) {
                    listener.onVisionUpdate(snap);
                }
            });
        }
    }

    private void startTableOverrideListener() {
        if (FirebaseAuth.getInstance().getCurrentUser() == null) return;
        tableOverrideListener = firestore.collection("tables").addSnapshotListener((snap, err) -> {
            if (err != null || snap == null) return;
            protectedTableStatuses.clear();
            knownTableIds.clear();
            cachedTableDocs.clear();

            java.util.List<DocumentSnapshot> docs = new java.util.ArrayList<>(snap.getDocuments());
            java.util.Collections.sort(docs, (a, b) -> {
                String na = a.getString("name");
                String nb = b.getString("name");
                if (na == null) na = a.getId();
                if (nb == null) nb = b.getId();
                return na.compareToIgnoreCase(nb);
            });

            for (DocumentSnapshot d : docs) {
                knownTableIds.add(d.getId());
                cachedTableDocs.add(d);
                String st = d.getString("status");
                Boolean manual = d.getBoolean("manual_override");
                if (Boolean.TRUE.equals(manual) || "Reserved".equals(st) || "Cleaning".equals(st)) {
                    protectedTableStatuses.put(d.getId(), st != null ? st : "Reserved");
                }
            }
            rebuildZonesFromCache();
        });
    }

    private void rebuildZonesFromCache() {
        if (cachedTableDocs.isEmpty()) {
            if (analyzer != null) {
                analyzer.updateZones(java.util.Collections.emptyList());
            }
            if (isRunning) publishSnapshot(null);
            return;
        }

        java.util.List<DocumentSnapshot> activeDocs = new java.util.ArrayList<>();
        if ("ALL".equals(targetTableId)) {
            activeDocs.addAll(cachedTableDocs);
        } else {
            DocumentSnapshot selected = null;
            if (targetTableId != null) {
                for (DocumentSnapshot d : cachedTableDocs) {
                    if (d.getId().equals(targetTableId)) {
                        selected = d;
                        break;
                    }
                }
            }
            if (selected == null) {
                selected = cachedTableDocs.get(0);
                targetTableId = selected.getId();
            }
            activeDocs.add(selected);
        }

        int n = activeDocs.size();
        int cols = n <= 1 ? 1 : (int) Math.ceil(Math.sqrt(n));
        int rows = n <= 1 ? 1 : (int) Math.ceil(n / (double) cols);
        java.util.List<VisionZoneConfig.TableZone> syncedZones = new java.util.ArrayList<>();

        for (int i = 0; i < n; i++) {
            DocumentSnapshot d = activeDocs.get(i);
            String tid = d.getId();
            String tname = d.getString("name");
            if (tname == null || tname.trim().isEmpty()) {
                tname = tid;
            }

            Double rx1 = d.getDouble("roi_x1");
            Double ry1 = d.getDouble("roi_y1");
            Double rx2 = d.getDouble("roi_x2");
            Double ry2 = d.getDouble("roi_y2");

            float x1, y1, x2, y2;
            float minIou = 0.10f;
            if (rx1 != null && ry1 != null && rx2 != null && ry2 != null) {
                x1 = rx1.floatValue();
                y1 = ry1.floatValue();
                x2 = rx2.floatValue();
                y2 = ry2.floatValue();
            } else if (n == 1) {
                x1 = 0.10f;
                y1 = 0.15f;
                x2 = 0.90f;
                y2 = 0.85f;
            } else {
                int r = i / cols;
                int c = i % cols;
                float padX = 0.05f;
                float padY = 0.10f;
                float usableW = 0.90f;
                float usableH = 0.78f;
                float cellW = usableW / cols;
                float cellH = usableH / rows;
                float gap = 0.03f;
                x1 = padX + c * cellW + gap / 2f;
                y1 = padY + r * cellH + gap / 2f;
                x2 = padX + (c + 1) * cellW - gap / 2f;
                y2 = padY + (r + 1) * cellH - gap / 2f;
            }
            syncedZones.add(new VisionZoneConfig.TableZone(tid, tname, x1, y1, x2, y2, minIou));
        }

        if (analyzer != null) {
            analyzer.updateZones(syncedZones);
        }
        if (isRunning) {
            publishSnapshot(null);
        }
    }

    private void syncToFirestoreIfDue(YoloTfliteAnalyzer.FrameAnalysisResult result, long nowMs) {
        if (FirebaseAuth.getInstance().getCurrentUser() == null) return;

        // 1. Sync table occupancy on state/count change or periodic heartbeat
        boolean tableHeartbeatDue = (nowMs - lastFirestoreTableSyncMs) >= config.firestoreSyncIntervalMs;
        boolean anyChanged = false;
        for (YoloTfliteAnalyzer.ZoneResult zr : result.zoneResults) {
            String prevStatus = lastWrittenTableStatus.get(zr.tableId);
            Integer prevPeople = lastWrittenPeopleCount.get(zr.tableId);
            if (!zr.computedStatus.equals(prevStatus) || prevPeople == null || prevPeople != zr.peopleCount) {
                anyChanged = true;
                break;
            }
        }

        if (anyChanged || tableHeartbeatDue) {
            lastFirestoreTableSyncMs = nowMs;
            for (YoloTfliteAnalyzer.ZoneResult zr : result.zoneResults) {
                String prevStatus = lastWrittenTableStatus.get(zr.tableId);
                Integer prevPeople = lastWrittenPeopleCount.get(zr.tableId);
                boolean changed = !zr.computedStatus.equals(prevStatus)
                        || prevPeople == null
                        || prevPeople != zr.peopleCount;
                if (!changed && !tableHeartbeatDue) continue;

                Map<String, Object> payload = new HashMap<>();
                payload.put("occupancy_status", zr.computedStatus);
                payload.put("detected_people_count", zr.peopleCount);
                payload.put("detection_source", "on_device_tflite");
                payload.put("camera_status", cameraStatus);
                payload.put("camera_id", config.cameraId);
                payload.put("zone_id", zr.tableId);
                payload.put("detection_confidence", Math.round(zr.maxConfidence * 1000.0) / 1000.0);
                payload.put("last_occupancy_update", FieldValue.serverTimestamp());
                payload.put("updatedAt", nowMs);

                if ("Occupied".equals(zr.computedStatus)) {
                    payload.put("occupancy_started_at", nowMs);
                }
                if (!result.detectedItems.isEmpty()) {
                    payload.put("detected_items", result.detectedItems);
                }
                if (!protectedTableStatuses.containsKey(zr.tableId)) {
                    payload.put("status", zr.computedStatus);
                }

                // Only sync to existing Firestore table docs so we never create phantom tables
                if (knownTableIds.contains(zr.tableId)) {
                    firestore.collection("tables").document(zr.tableId)
                            .set(payload, SetOptions.merge());
                }

                if (prevStatus != null && !prevStatus.equals(zr.computedStatus)) {
                    Map<String, Object> logDoc = new HashMap<>();
                    logDoc.put("table_id", zr.tableId);
                    logDoc.put("table_name", zr.tableName);
                    logDoc.put("previous_status", prevStatus);
                    logDoc.put("new_status", zr.computedStatus);
                    logDoc.put("detected_people_count", zr.peopleCount);
                    logDoc.put("detection_source", "on_device_tflite");
                    logDoc.put("timestamp", FieldValue.serverTimestamp());
                    logDoc.put("timestamp_ms", nowMs);
                    firestore.collection("vision_detection_logs").add(logDoc);
                }

                lastWrittenTableStatus.put(zr.tableId, zr.computedStatus);
                lastWrittenPeopleCount.put(zr.tableId, zr.peopleCount);
            }

            int zoneTotal = analyzer != null ? analyzer.getActiveZoneCount() : config.zones.size();
            updateNotification(String.format(
                    Locale.US,
                    "FPS: %.1f | People: %d | Occ: %d/%d",
                    smoothedFps,
                    result.totalPeople,
                    result.occupiedTables,
                    zoneTotal
            ));
        }

        // 2. Throttled camera health heartbeat (every 15 seconds)
        if ((nowMs - lastFirestoreCamSyncMs) >= 15000L) {
            lastFirestoreCamSyncMs = nowMs;
            Map<String, Object> camDoc = new HashMap<>();
            camDoc.put("camera_id", config.cameraId);
            camDoc.put("label", config.label);
            camDoc.put("type", "android_camerax");
            camDoc.put("status", cameraStatus);
            camDoc.put("online", "ONLINE".equals(cameraStatus));
            camDoc.put("width", result.frameWidth);
            camDoc.put("height", result.frameHeight);
            camDoc.put("inference_fps", Math.round(smoothedFps * 100.0) / 100.0);
            camDoc.put("model_status", analyzer.getModelStatus());
            camDoc.put("last_frame_at_ms", nowMs);
            camDoc.put("last_error", analyzer.getLastError());
            camDoc.put("detected_items", result.detectedItems);
            camDoc.put("updated_at", FieldValue.serverTimestamp());
            camDoc.put("updated_at_ms", nowMs);

            firestore.collection("vision_camera_status")
                    .document(config.cameraId)
                    .set(camDoc, SetOptions.merge())
                    .addOnFailureListener(e -> Log.d(TAG, "Camera status sync skipped: " + e.getMessage()));
        }
    }

    @Override
    public void onDestroy() {
        isRunning = false;
        listener = null;
        attachedSurfaceProvider = null;
        if (tableOverrideListener != null) {
            tableOverrideListener.remove();
            tableOverrideListener = null;
        }
        if (cameraProvider != null) {
            try {
                cameraProvider.unbindAll();
            } catch (Exception ignored) {}
            cameraProvider = null;
        }
        if (inferenceExecutor != null) {
            inferenceExecutor.shutdownNow();
            try {
                inferenceExecutor.awaitTermination(500, java.util.concurrent.TimeUnit.MILLISECONDS);
            } catch (InterruptedException ignored) {
                Thread.currentThread().interrupt();
            }
            inferenceExecutor = null;
        }
        synchronized (analyzerLock) {
            if (analyzer != null) {
                try {
                    analyzer.close();
                } catch (Exception ignored) {}
                analyzer = null;
            }
        }
        ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_REMOVE);
        super.onDestroy();
    }
}
