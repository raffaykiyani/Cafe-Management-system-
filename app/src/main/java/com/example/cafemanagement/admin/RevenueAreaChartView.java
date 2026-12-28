package com.example.cafemanagement.admin;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;
import android.graphics.Shader;
import android.util.AttributeSet;
import android.view.MotionEvent;
import android.view.View;

import androidx.annotation.Nullable;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * Smooth espresso-and-caramel area-line chart with interactive touch tooltips
 * and a clean zero-state graphic when revenue is Rs. 0.
 */
public class RevenueAreaChartView extends View {

    private final List<String> labels = new ArrayList<>();
    private final List<Double> values = new ArrayList<>();
    private final List<Float> pointX = new ArrayList<>();
    private final List<Float> pointY = new ArrayList<>();

    private final Paint linePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint fillPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint gridPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint labelPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint dotPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint dotRingPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint tooltipBgPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint tooltipTextPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint emptyCirclePaint = new Paint(Paint.ANTI_ALIAS_FLAG);

    private final Path linePath = new Path();
    private final Path fillPath = new Path();
    private final RectF tooltipRect = new RectF();

    private int selectedIndex = -1;

    public RevenueAreaChartView(Context context) {
        super(context);
        init(context);
    }

    public RevenueAreaChartView(Context context, @Nullable AttributeSet attrs) {
        super(context, attrs);
        init(context);
    }

    public RevenueAreaChartView(Context context, @Nullable AttributeSet attrs, int defStyleAttr) {
        super(context, attrs, defStyleAttr);
        init(context);
    }

    private void init(Context context) {
        float d = context.getResources().getDisplayMetrics().density;

        linePaint.setColor(Color.parseColor("#C88A4B"));
        linePaint.setStyle(Paint.Style.STROKE);
        linePaint.setStrokeWidth(2.5f * d);
        linePaint.setStrokeCap(Paint.Cap.ROUND);

        fillPaint.setStyle(Paint.Style.FILL);

        gridPaint.setColor(Color.parseColor("#3A2B24"));
        gridPaint.setStrokeWidth(1f * d);

        labelPaint.setColor(Color.parseColor("#9E8E82"));
        labelPaint.setTextSize(10.5f * d);
        labelPaint.setTextAlign(Paint.Align.CENTER);

        dotPaint.setColor(Color.parseColor("#C88A4B"));
        dotPaint.setStyle(Paint.Style.FILL);

        dotRingPaint.setColor(Color.parseColor("#1B1411"));
        dotRingPaint.setStyle(Paint.Style.FILL);

        tooltipBgPaint.setColor(Color.parseColor("#C88A4B"));
        tooltipBgPaint.setStyle(Paint.Style.FILL);

        tooltipTextPaint.setColor(Color.parseColor("#0D0A09"));
        tooltipTextPaint.setTextSize(11f * d);
        tooltipTextPaint.setTextAlign(Paint.Align.CENTER);

        emptyCirclePaint.setColor(Color.parseColor("#3A2B24"));
        emptyCirclePaint.setStyle(Paint.Style.STROKE);
        emptyCirclePaint.setStrokeWidth(1.5f * d);
    }

    public void setData(List<String> newLabels, List<Double> newValues) {
        labels.clear();
        values.clear();
        if (newLabels != null) labels.addAll(newLabels);
        if (newValues != null) values.addAll(newValues);
        selectedIndex = -1;
        invalidate();
    }

    @Override
    public boolean onTouchEvent(MotionEvent event) {
        if (pointX.isEmpty()) return super.onTouchEvent(event);
        int action = event.getActionMasked();
        if (action == MotionEvent.ACTION_DOWN || action == MotionEvent.ACTION_MOVE) {
            float touchX = event.getX();
            int nearest = 0;
            float minDist = Float.MAX_VALUE;
            for (int i = 0; i < pointX.size(); i++) {
                float dist = Math.abs(pointX.get(i) - touchX);
                if (dist < minDist) {
                    minDist = dist;
                    nearest = i;
                }
            }
            if (selectedIndex != nearest) {
                selectedIndex = nearest;
                invalidate();
            }
            return true;
        }
        return super.onTouchEvent(event);
    }

    @Override
    protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);
        float d = getResources().getDisplayMetrics().density;
        int count = Math.min(labels.size(), values.size());

        double maxVal = 0;
        double sumVal = 0;
        for (int i = 0; i < count; i++) {
            double v = Math.max(0, values.get(i));
            sumVal += v;
            if (v > maxVal) maxVal = v;
        }

        float topPad = 28f * d;
        float bottomPad = 26f * d;
        float sidePad = 16f * d;
        float chartH = Math.max(1f, getHeight() - topPad - bottomPad);
        float chartW = Math.max(1f, getWidth() - 2 * sidePad);
        float baseY = topPad + chartH;

        // Subtle horizontal gridlines
        canvas.drawLine(sidePad, baseY, getWidth() - sidePad, baseY, gridPaint);
        canvas.drawLine(sidePad, topPad + chartH * 0.5f, getWidth() - sidePad, topPad + chartH * 0.5f, gridPaint);
        canvas.drawLine(sidePad, topPad, getWidth() - sidePad, topPad, gridPaint);

        if (count == 0 || sumVal <= 0) {
            float cx = getWidth() / 2f;
            float cy = topPad + chartH * 0.45f;
            canvas.drawCircle(cx, cy, 18f * d, emptyCirclePaint);
            canvas.drawText("Rs. 0", cx, cy + 4f * d, labelPaint);
            canvas.drawText("No paid revenue recorded in this period", cx, cy + 32f * d, labelPaint);
            // Still draw X-axis labels if available
            if (count > 0) {
                float step = count > 1 ? chartW / (count - 1) : 0;
                for (int i = 0; i < count; i++) {
                    float lx = count == 1 ? getWidth() / 2f : sidePad + i * step;
                    canvas.drawText(labels.get(i), lx, baseY + 17f * d, labelPaint);
                }
            }
            return;
        }

        pointX.clear();
        pointY.clear();
        float step = count > 1 ? chartW / (count - 1) : 0;
        for (int i = 0; i < count; i++) {
            float x = count == 1 ? getWidth() / 2f : sidePad + i * step;
            float ratio = (float) (Math.max(0, values.get(i)) / maxVal);
            float y = baseY - (ratio * chartH * 0.9f);
            pointX.add(x);
            pointY.add(y);
        }

        linePath.reset();
        fillPath.reset();
        linePath.moveTo(pointX.get(0), pointY.get(0));
        fillPath.moveTo(pointX.get(0), baseY);
        fillPath.lineTo(pointX.get(0), pointY.get(0));

        for (int i = 0; i < count - 1; i++) {
            float x1 = pointX.get(i);
            float y1 = pointY.get(i);
            float x2 = pointX.get(i + 1);
            float y2 = pointY.get(i + 1);
            float cx = (x1 + x2) / 2f;
            linePath.cubicTo(cx, y1, cx, y2, x2, y2);
            fillPath.cubicTo(cx, y1, cx, y2, x2, y2);
        }

        fillPath.lineTo(pointX.get(count - 1), baseY);
        fillPath.close();

        fillPaint.setShader(new LinearGradient(
                0, topPad, 0, baseY,
                Color.argb(95, 180, 123, 68),
                Color.argb(8, 180, 123, 68),
                Shader.TileMode.CLAMP
        ));
        canvas.drawPath(fillPath, fillPaint);
        canvas.drawPath(linePath, linePaint);

        for (int i = 0; i < count; i++) {
            float x = pointX.get(i);
            float y = pointY.get(i);
            canvas.drawCircle(x, y, 4.5f * d, dotRingPaint);
            canvas.drawCircle(x, y, 3f * d, dotPaint);
            canvas.drawText(labels.get(i), x, baseY + 17f * d, labelPaint);
        }

        if (selectedIndex >= 0 && selectedIndex < count) {
            float sx = pointX.get(selectedIndex);
            float sy = pointY.get(selectedIndex);
            canvas.drawLine(sx, topPad, sx, baseY, gridPaint);
            canvas.drawCircle(sx, sy, 6f * d, dotRingPaint);
            canvas.drawCircle(sx, sy, 4.5f * d, linePaint);

            String tip = labels.get(selectedIndex) + " • Rs. "
                    + String.format(Locale.US, "%.0f", values.get(selectedIndex));
            float tipW = tooltipTextPaint.measureText(tip) + 20f * d;
            float tipH = 22f * d;
            float left = Math.max(sidePad, Math.min(getWidth() - sidePad - tipW, sx - tipW / 2f));
            float top = Math.max(2f * d, sy - tipH - 10f * d);
            tooltipRect.set(left, top, left + tipW, top + tipH);
            canvas.drawRoundRect(tooltipRect, 8f * d, 8f * d, tooltipBgPaint);
            canvas.drawText(tip, tooltipRect.centerX(), tooltipRect.centerY() + 4f * d, tooltipTextPaint);
        }
    }
}
