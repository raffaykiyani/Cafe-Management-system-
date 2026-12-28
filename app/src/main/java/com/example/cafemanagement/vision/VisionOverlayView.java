package com.example.cafemanagement.vision;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.RectF;
import android.util.AttributeSet;
import android.view.View;

import androidx.annotation.Nullable;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * Transparent overlay drawn on top of CameraX PreviewView to visualize:
 * 1. Normalized Table Zone ROIs (green = Available, red = Occupied)
 * 2. YOLOv8 detected bounding boxes (person + smart order/inventory items)
 */
public class VisionOverlayView extends View {

    private final List<YoloTfliteAnalyzer.ZoneResult> zones = new ArrayList<>();
    private final List<YoloTfliteAnalyzer.Detection> detections = new ArrayList<>();

    private final Paint zonePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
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

        zoneFillPaint.setStyle(Paint.Style.FILL);

        boxPaint.setStyle(Paint.Style.STROKE);
        boxPaint.setStrokeWidth(2f * d);

        textBgPaint.setStyle(Paint.Style.FILL);
        textBgPaint.setColor(Color.argb(220, 27, 20, 17));

        textPaint.setColor(Color.parseColor("#E8DFD5"));
        textPaint.setTextSize(11f * d);
        textPaint.setFakeBoldText(true);
    }

    public void updateResults(@Nullable YoloTfliteAnalyzer.FrameAnalysisResult result) {
        zones.clear();
        detections.clear();
        if (result != null) {
            zones.addAll(result.zoneResults);
            detections.addAll(result.detections);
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

        // 1. Draw Table ROI Zones
        for (YoloTfliteAnalyzer.ZoneResult z : zones) {
            boolean occupied = "Occupied".equalsIgnoreCase(z.computedStatus);
            int color = occupied ? Color.parseColor("#D97724") : Color.parseColor("#4E8D6A");
            zonePaint.setColor(color);
            zoneFillPaint.setColor(Color.argb(38, Color.red(color), Color.green(color), Color.blue(color)));

            RectF r = new RectF(
                    z.normalizedZone.left * w,
                    z.normalizedZone.top * h,
                    z.normalizedZone.right * w,
                    z.normalizedZone.bottom * h
            );
            canvas.drawRect(r, zoneFillPaint);
            canvas.drawRect(r, zonePaint);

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
