package com.example.cafemanagement.vision;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.DashPathEffect;
import android.graphics.Paint;
import android.graphics.RectF;
import android.os.SystemClock;
import android.util.AttributeSet;
import android.view.View;

import androidx.annotation.Nullable;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * Transparent overlay drawn on top of CameraX PreviewView to visualize:
 * 1. Normalized Table Zone ROIs (subtle dashed guide when Available, solid amber when Occupied)
 * 2. YOLOv8 detected bounding boxes with short temporal grace hold to prevent flicker
 */
public class VisionOverlayView extends View {

    private static final long DETECTION_GRACE_HOLD_MS = 1800L;

    private final List<YoloTfliteAnalyzer.ZoneResult> zones = new ArrayList<>();
    private final List<YoloTfliteAnalyzer.Detection> detections = new ArrayList<>();
    private long lastNonEmptyDetectionsMs = 0L;

    private final Paint zonePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint zoneIdlePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint zoneFillPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint boxPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint textBgPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint textPaint = new Paint(Paint.ANTI_ALIAS_FLAG);

    public VisionOverlayView(Context context) {
        super(context);
        init();
    }

    public VisionOverlayView(Context context, @Nullable AttributeSet attrs) {
        super(context, attrs);
        init();
    }

    private void init() {
        float d = getResources().getDisplayMetrics().density;

        zonePaint.setStyle(Paint.Style.STROKE);
        zonePaint.setStrokeWidth(2f * d);

        zoneIdlePaint.setStyle(Paint.Style.STROKE);
        zoneIdlePaint.setStrokeWidth(1.3f * d);
        zoneIdlePaint.setColor(Color.argb(120, 78, 141, 106));
        zoneIdlePaint.setPathEffect(new DashPathEffect(new float[]{8f * d, 6f * d}, 0));

        zoneFillPaint.setStyle(Paint.Style.FILL);

        boxPaint.setStyle(Paint.Style.STROKE);
        boxPaint.setStrokeWidth(2.4f * d);

        textBgPaint.setStyle(Paint.Style.FILL);
        textBgPaint.setColor(Color.argb(220, 27, 20, 17));

        textPaint.setColor(Color.parseColor("#E8DFD5"));
        textPaint.setTextSize(11f * d);
        textPaint.setFakeBoldText(true);
    }

    public void updateResults(@Nullable YoloTfliteAnalyzer.FrameAnalysisResult result) {
        zones.clear();
        if (result == null) {
            detections.clear();
            lastNonEmptyDetectionsMs = 0L;
            postInvalidate();
            return;
        }

        zones.addAll(result.zoneResults);
        long now = SystemClock.uptimeMillis();
        if (result.detections != null && !result.detections.isEmpty()) {
            detections.clear();
            detections.addAll(result.detections);
            lastNonEmptyDetectionsMs = now;
        } else if ((now - lastNonEmptyDetectionsMs) > DETECTION_GRACE_HOLD_MS) {
            detections.clear();
        }
        postInvalidate();
    }

    @Override
    protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);
        int w = getWidth();
        int h = getHeight();
        if (w <= 0 || h <= 0) return;

        float d = getResources().getDisplayMetrics().density;

        // 1. Draw Table ROI Zones (dashed subtle guide when idle, solid amber when occupied)
        for (YoloTfliteAnalyzer.ZoneResult z : zones) {
            boolean occupied = "Occupied".equalsIgnoreCase(z.computedStatus);
            RectF r = new RectF(
                    z.normalizedZone.left * w,
                    z.normalizedZone.top * h,
                    z.normalizedZone.right * w,
                    z.normalizedZone.bottom * h
            );

            if (occupied) {
                int color = Color.parseColor("#D97724");
                zonePaint.setColor(color);
                zoneFillPaint.setColor(Color.argb(38, Color.red(color), Color.green(color), Color.blue(color)));
                canvas.drawRect(r, zoneFillPaint);
                canvas.drawRect(r, zonePaint);
            } else {
                canvas.drawRect(r, zoneIdlePaint);
            }

            String label = z.tableName + " (" + z.peopleCount + ")";
            float tw = textPaint.measureText(label);
            float pad = 4f * d;
            canvas.drawRect(r.left, r.top, r.left + tw + pad * 2, r.top + 16f * d, textBgPaint);
            canvas.drawText(label, r.left + pad, r.top + 12f * d, textPaint);
        }

        // 2. Draw YOLOv8 Detections
        for (YoloTfliteAnalyzer.Detection det : detections) {
            boolean isPerson = "person".equalsIgnoreCase(det.label);
            boxPaint.setColor(isPerson ? Color.parseColor("#C88A4B") : Color.parseColor("#4E8D6A"));

            RectF r = new RectF(
                    det.normalizedBox.left * w,
                    det.normalizedBox.top * h,
                    det.normalizedBox.right * w,
                    det.normalizedBox.bottom * h
            );
            canvas.drawRect(r, boxPaint);

            String label = String.format(Locale.US, "%s %.0f%%", det.label, det.confidence * 100f);
            float tw = textPaint.measureText(label);
            float pad = 4f * d;
            float top = Math.max(0f, r.top - 16f * d);
            canvas.drawRect(r.left, top, r.left + tw + pad * 2, top + 16f * d, textBgPaint);
            canvas.drawText(label, r.left + pad, top + 12f * d, textPaint);
        }
    }
}
