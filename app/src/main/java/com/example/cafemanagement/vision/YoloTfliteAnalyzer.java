package com.example.cafemanagement.vision;

import android.content.Context;
import android.content.res.AssetFileDescriptor;
import android.graphics.Bitmap;
import android.graphics.Matrix;
import android.graphics.RectF;
import android.util.Log;

import androidx.annotation.NonNull;
import androidx.camera.core.ImageProxy;

import org.tensorflow.lite.Interpreter;
import org.tensorflow.lite.Tensor;

import java.io.BufferedReader;
import java.io.FileInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.MappedByteBuffer;
import java.nio.channels.FileChannel;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * On-device YOLOv8 TensorFlow Lite inference engine & table-zone mapper.
 *
 * Replaces the legacy Python modules:
 * - computer_vision/occupancy/person_detector.py
 * - computer_vision/occupancy/table_zone_manager.py
 * - computer_vision/occupancy/occupancy_engine.py
 *
 * All inference runs on the caller's single background ExecutorService thread.
 */
public class YoloTfliteAnalyzer {

    private static final String TAG = "YoloTfliteAnalyzer";

    public static class Detection {
        public final int classId;
        public final String label;
        public final float confidence;
        public final RectF normalizedBox; // [0..1] in upright image coordinates

        public Detection(int classId, String label, float confidence, RectF normalizedBox) {
            this.classId = classId;
            this.label = label;
            this.confidence = confidence;
            this.normalizedBox = normalizedBox;
        }
    }

    public static class ZoneResult {
        public final String tableId;
        public final String tableName;
        public final RectF normalizedZone;
        public final int peopleCount;
        public final float maxConfidence;
        public final String computedStatus; // "Occupied" or "Available"

        public ZoneResult(
                String tableId,
                String tableName,
                RectF normalizedZone,
                int peopleCount,
                float maxConfidence,
                String computedStatus
        ) {
            this.tableId = tableId;
            this.tableName = tableName;
            this.normalizedZone = normalizedZone;
            this.peopleCount = peopleCount;
            this.maxConfidence = maxConfidence;
            this.computedStatus = computedStatus;
        }
    }

    public static class FrameAnalysisResult {
        public final List<Detection> detections;
        public final List<ZoneResult> zoneResults;
        public final Map<String, Integer> detectedItems; // Smart Order & Inventory counts
        public final int totalPeople;
        public final int occupiedTables;
        public final int availableTables;
        public final int frameWidth;
        public final int frameHeight;
        public final long inferenceTimeMs;

        public FrameAnalysisResult(
                List<Detection> detections,
                List<ZoneResult> zoneResults,
                Map<String, Integer> detectedItems,
                int totalPeople,
                int occupiedTables,
                int availableTables,
                int frameWidth,
                int frameHeight,
                long inferenceTimeMs
        ) {
            this.detections = detections;
            this.zoneResults = zoneResults;
            this.detectedItems = detectedItems;
            this.totalPeople = totalPeople;
            this.occupiedTables = occupiedTables;
            this.availableTables = availableTables;
            this.frameWidth = frameWidth;
            this.frameHeight = frameHeight;
            this.inferenceTimeMs = inferenceTimeMs;
        }
    }

    private final VisionZoneConfig config;
    private volatile List<VisionZoneConfig.TableZone> activeZones;
    private final List<String> labels = new ArrayList<>();
    private Interpreter interpreter;

    private int inputWidth = 640;
    private int inputHeight = 640;
    private boolean isInputNchw = false;
    private int[] outputShape = new int[]{1, 84, 8400};
    private ByteBuffer inputBuffer;
    private int[] pixelBuffer;
    private float[][][] reusableOutput;
    private String modelStatus = "INITIALIZING";
    private String lastError = "";

    public YoloTfliteAnalyzer(@NonNull Context context, @NonNull VisionZoneConfig config) {
        this.config = config;
        this.activeZones = new ArrayList<>(config.zones);
        loadLabels(context, config.labelsFile);
        loadModel(context, config.modelFile);
    }

    /**
     * Dynamically updates the active table ROI zones (e.g., synced from Firestore tables).
     */
    public void updateZones(@NonNull List<VisionZoneConfig.TableZone> newZones) {
        this.activeZones = new ArrayList<>(newZones);
    }

    public int getActiveZoneCount() {
        return activeZones.size();
    }

    private void loadLabels(Context context, String labelsFile) {
        labels.clear();
        try (InputStream is = context.getAssets().open(labelsFile);
             BufferedReader reader = new BufferedReader(new InputStreamReader(is, StandardCharsets.UTF_8))) {
            String line;
            while ((line = reader.readLine()) != null) {
                String trimmed = line.trim();
                if (!trimmed.isEmpty()) {
                    labels.add(trimmed);
                }
            }
        } catch (IOException e) {
            Log.w(TAG, "Failed to load labels.txt, falling back to 'person'", e);
            labels.add("person");
        }
    }

    private void loadModel(Context context, String modelFile) {
        try {
            MappedByteBuffer modelBuffer = loadMappedFile(context, modelFile);
            Interpreter.Options options = new Interpreter.Options();
            options.setNumThreads(4);
            options.setUseXNNPACK(true);
            interpreter = new Interpreter(modelBuffer, options);

            Tensor inputTensor = interpreter.getInputTensor(0);
            int[] inShape = inputTensor.shape(); // [1, H, W, 3] (NHWC) or [1, 3, H, W] (NCHW)
            if (inShape.length == 4) {
                if (inShape[1] == 3 && inShape[3] != 3) {
                    isInputNchw = true;
                    inputHeight = inShape[2];
                    inputWidth = inShape[3];
                } else {
                    isInputNchw = false;
                    inputHeight = inShape[1];
                    inputWidth = inShape[2];
                }
            }
            inputBuffer = ByteBuffer.allocateDirect(4 * inputWidth * inputHeight * 3);
            inputBuffer.order(ByteOrder.nativeOrder());
            pixelBuffer = new int[inputWidth * inputHeight];

            Tensor outputTensor = interpreter.getOutputTensor(0);
            outputShape = outputTensor.shape();
            if (outputShape.length == 3) {
                reusableOutput = new float[1][outputShape[1]][outputShape[2]];
            }

            modelStatus = "READY";
            lastError = "";
            Log.i(TAG, "Loaded TFLite model " + modelFile
                    + " input=" + inputWidth + "x" + inputHeight
                    + " nchw=" + isInputNchw);
        } catch (Exception e) {
            interpreter = null;
            modelStatus = "MISSING_MODEL";
            lastError = "Place " + modelFile + " in app/src/main/assets/ (" + e.getMessage() + ")";
            Log.w(TAG, lastError);
        }
    }

    private MappedByteBuffer loadMappedFile(Context context, String assetPath) throws IOException {
        try (AssetFileDescriptor afd = context.getAssets().openFd(assetPath);
             FileInputStream fis = new FileInputStream(afd.getFileDescriptor());
             FileChannel channel = fis.getChannel()) {
            return channel.map(FileChannel.MapMode.READ_ONLY, afd.getStartOffset(), afd.getDeclaredLength());
        }
    }

    public String getModelStatus() {
        return modelStatus;
    }

    public String getLastError() {
        return lastError;
    }

    public boolean isModelReady() {
        return interpreter != null;
    }

    /**
     * Converts a CameraX ImageProxy to an upright Bitmap, runs TFLite inference,
     * applies NMS, and maps person detections to table ROI zones.
     */
    public FrameAnalysisResult analyze(@NonNull ImageProxy imageProxy) {
        long startMs = System.currentTimeMillis();
        int rawW = imageProxy.getWidth();
        int rawH = imageProxy.getHeight();

        if (interpreter == null || inputBuffer == null) {
            return buildEmptyResult(rawW, rawH, System.currentTimeMillis() - startMs);
        }

        Bitmap rawBitmap = imageProxy.toBitmap();
        int rotation = imageProxy.getImageInfo().getRotationDegrees();
        Bitmap uprightBitmap = rotateBitmapIfNeeded(rawBitmap, rotation);
        int uprightW = uprightBitmap.getWidth();
        int uprightH = uprightBitmap.getHeight();

        Bitmap resized = Bitmap.createScaledBitmap(uprightBitmap, inputWidth, inputHeight, true);
        if (uprightBitmap != rawBitmap) {
            uprightBitmap.recycle();
        }
        rawBitmap.recycle();

        fillInputBuffer(resized);
        resized.recycle();

        List<Detection> detections = runInferenceAndNms();
        return mapToZonesAndItems(detections, uprightW, uprightH, System.currentTimeMillis() - startMs);
    }

    private Bitmap rotateBitmapIfNeeded(Bitmap src, int rotationDegrees) {
        if (rotationDegrees == 0) return src;
        Matrix matrix = new Matrix();
        matrix.postRotate(rotationDegrees);
        return Bitmap.createBitmap(src, 0, 0, src.getWidth(), src.getHeight(), matrix, true);
    }

    private void fillInputBuffer(Bitmap bitmap) {
        inputBuffer.rewind();
        int totalPixels = inputWidth * inputHeight;
        if (pixelBuffer == null || pixelBuffer.length != totalPixels) {
            pixelBuffer = new int[totalPixels];
        }
        int[] pixels = pixelBuffer;
        bitmap.getPixels(pixels, 0, inputWidth, 0, 0, inputWidth, inputHeight);
        if (isInputNchw) {
            // Planar NCHW: all R, then all G, then all B
            for (int i = 0; i < totalPixels; i++) {
                inputBuffer.putFloat(((pixels[i] >> 16) & 0xFF) / 255.0f);
            }
            for (int i = 0; i < totalPixels; i++) {
                inputBuffer.putFloat(((pixels[i] >> 8) & 0xFF) / 255.0f);
            }
            for (int i = 0; i < totalPixels; i++) {
                inputBuffer.putFloat((pixels[i] & 0xFF) / 255.0f);
            }
        } else {
            // Interleaved NHWC: R, G, B per pixel
            for (int pixel : pixels) {
                inputBuffer.putFloat(((pixel >> 16) & 0xFF) / 255.0f); // R
                inputBuffer.putFloat(((pixel >> 8) & 0xFF) / 255.0f);  // G
                inputBuffer.putFloat((pixel & 0xFF) / 255.0f);         // B
            }
        }
    }

    private List<Detection> runInferenceAndNms() {
        if (outputShape.length != 3) {
            return Collections.emptyList();
        }
        int dim1 = outputShape[1];
        int dim2 = outputShape[2];

        if (reusableOutput == null || reusableOutput[0].length != dim1 || reusableOutput[0][0].length != dim2) {
            reusableOutput = new float[1][dim1][dim2];
        }
        float[][][] output = reusableOutput;
        interpreter.run(inputBuffer, output);

        // Ultralytics YOLOv8 TFLite typically exports [1, 4 + numClasses, numBoxes]
        boolean channelsFirst = dim1 < dim2;
        int numChannels = channelsFirst ? dim1 : dim2;
        int numBoxes = channelsFirst ? dim2 : dim1;
        int numClasses = Math.max(1, numChannels - 4);

        List<Detection> candidates = new ArrayList<>();
        for (int i = 0; i < numBoxes; i++) {
            float cx = channelsFirst ? output[0][0][i] : output[0][i][0];
            float cy = channelsFirst ? output[0][1][i] : output[0][i][1];
            float w = channelsFirst ? output[0][2][i] : output[0][i][2];
            float h = channelsFirst ? output[0][3][i] : output[0][i][3];

            int bestClass = -1;
            float bestScore = 0f;
            for (int c = 0; c < numClasses; c++) {
                float score = channelsFirst ? output[0][4 + c][i] : output[0][i][4 + c];
                if (score > bestScore) {
                    bestScore = score;
                    bestClass = c;
                }
            }

            float minConf = (bestClass == 0) ? Math.min(config.confidenceThreshold, 0.32f) : config.confidenceThreshold;
            if (bestClass < 0 || bestScore < minConf) {
                continue;
            }

            // Normalize coordinates if model outputs pixel space [0..inputWidth/inputHeight]
            if (cx > 1.5f || cy > 1.5f || w > 1.5f || h > 1.5f) {
                cx /= inputWidth;
                cy /= inputHeight;
                w /= inputWidth;
                h /= inputHeight;
            }

            float x1 = Math.max(0f, Math.min(1f, cx - w / 2f));
            float y1 = Math.max(0f, Math.min(1f, cy - h / 2f));
            float x2 = Math.max(0f, Math.min(1f, cx + w / 2f));
            float y2 = Math.max(0f, Math.min(1f, cy + h / 2f));
            if (x2 <= x1 || y2 <= y1) continue;

            String label = bestClass < labels.size() ? labels.get(bestClass) : ("class_" + bestClass);
            candidates.add(new Detection(bestClass, label, bestScore, new RectF(x1, y1, x2, y2)));
        }

        return applyNms(candidates, config.iouThreshold);
    }

    private List<Detection> applyNms(List<Detection> detections, float iouThreshold) {
        Collections.sort(detections, (a, b) -> Float.compare(b.confidence, a.confidence));
        List<Detection> selected = new ArrayList<>();
        boolean[] suppressed = new boolean[detections.size()];

        for (int i = 0; i < detections.size(); i++) {
            if (suppressed[i]) continue;
            Detection a = detections.get(i);
            selected.add(a);
            for (int j = i + 1; j < detections.size(); j++) {
                if (suppressed[j]) continue;
                Detection b = detections.get(j);
                if (a.classId == b.classId && computeIou(a.normalizedBox, b.normalizedBox) > iouThreshold) {
                    suppressed[j] = true;
                }
            }
        }
        return selected;
    }

    private FrameAnalysisResult mapToZonesAndItems(
            List<Detection> detections,
            int frameW,
            int frameH,
            long elapsedMs
    ) {
        int totalPeople = 0;
        List<Detection> personBoxes = new ArrayList<>();
        Map<String, Integer> itemCounts = new HashMap<>();

        for (Detection d : detections) {
            String lbl = d.label.toLowerCase(Locale.ROOT);
            if ("person".equals(lbl)) {
                totalPeople++;
                personBoxes.add(d);
            } else if (config.orderInventoryClasses.isEmpty() || config.orderInventoryClasses.contains(lbl)) {
                Integer prev = itemCounts.get(lbl);
                itemCounts.put(lbl, (prev == null ? 0 : prev) + 1);
            }
        }

        List<VisionZoneConfig.TableZone> currentZones = activeZones;
        List<ZoneResult> zoneResults = new ArrayList<>();
        int occupied = 0;
        int available = 0;

        for (VisionZoneConfig.TableZone zone : currentZones) {
            int count = 0;
            float maxConf = 0f;

            for (Detection person : personBoxes) {
                float cx = person.normalizedBox.centerX();
                float cy = person.normalizedBox.centerY();
                boolean centerInside = zone.normalizedRect.contains(cx, cy);
                float iou = computeIou(person.normalizedBox, zone.normalizedRect);
                if (centerInside || iou >= zone.minIou) {
                    count++;
                    if (person.confidence > maxConf) {
                        maxConf = person.confidence;
                    }
                }
            }

            String status = count > 0 ? "Occupied" : "Available";
            if (count > 0) {
                occupied++;
            } else {
                available++;
            }
            zoneResults.add(new ZoneResult(
                    zone.tableId,
                    zone.tableName,
                    zone.normalizedRect,
                    count,
                    maxConf,
                    status
            ));
        }

        return new FrameAnalysisResult(
                detections,
                zoneResults,
                itemCounts,
                totalPeople,
                occupied,
                available,
                frameW,
                frameH,
                elapsedMs
        );
    }

    private FrameAnalysisResult buildEmptyResult(int w, int h, long elapsedMs) {
        List<ZoneResult> zoneResults = new ArrayList<>();
        for (VisionZoneConfig.TableZone z : activeZones) {
            zoneResults.add(new ZoneResult(z.tableId, z.tableName, z.normalizedRect, 0, 0f, "Available"));
        }
        return new FrameAnalysisResult(
                Collections.emptyList(),
                zoneResults,
                Collections.emptyMap(),
                0,
                0,
                zoneResults.size(),
                w,
                h,
                elapsedMs
        );
    }

    private static float computeIou(RectF a, RectF b) {
        float interLeft = Math.max(a.left, b.left);
        float interTop = Math.max(a.top, b.top);
        float interRight = Math.min(a.right, b.right);
        float interBottom = Math.min(a.bottom, b.bottom);
        if (interRight <= interLeft || interBottom <= interTop) {
            return 0f;
        }
        float interArea = (interRight - interLeft) * (interBottom - interTop);
        float unionArea = (a.width() * a.height()) + (b.width() * b.height()) - interArea;
        return unionArea > 0f ? interArea / unionArea : 0f;
    }

    public void close() {
        if (interpreter != null) {
            interpreter.close();
            interpreter = null;
        }
    }
}
