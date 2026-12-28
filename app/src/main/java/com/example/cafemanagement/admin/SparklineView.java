package com.example.cafemanagement.admin;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.Shader;
import android.util.AttributeSet;
import android.view.View;

import androidx.annotation.Nullable;

import java.util.Arrays;
import java.util.List;

/**
 * Compact dark-theme sparkline for the 2x2 Cafe Overview Orders tile.
 */
public class SparklineView extends View {

    private final Paint linePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint fillPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Path linePath = new Path();
    private final Path fillPath = new Path();
    private List<Float> points = Arrays.asList(3f, 5f, 4f, 8f, 6f, 10f, 9f);

    public SparklineView(Context context) {
        super(context);
        init();
    }

    public SparklineView(Context context, @Nullable AttributeSet attrs) {
        super(context, attrs);
        init();
    }

    private void init() {
        float d = getResources().getDisplayMetrics().density;
        linePaint.setStyle(Paint.Style.STROKE);
        linePaint.setStrokeWidth(2f * d);
        linePaint.setStrokeCap(Paint.Cap.ROUND);
        linePaint.setColor(Color.parseColor("#C88A4B"));
        fillPaint.setStyle(Paint.Style.FILL);
    }

    public void setPoints(List<Float> pts) {
        if (pts != null && pts.size() >= 2) {
            this.points = pts;
            invalidate();
        }
    }

    @Override
    protected void onSizeChanged(int w, int h, int oldw, int oldh) {
        super.onSizeChanged(w, h, oldw, oldh);
        if (h > 0) {
            fillPaint.setShader(new LinearGradient(
                    0, 0, 0, h,
                    Color.argb(90, 200, 138, 75),
                    Color.argb(0, 200, 138, 75),
                    Shader.TileMode.CLAMP
            ));
        }
    }

    @Override
    protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);
        int w = getWidth();
        int h = getHeight();
        if (w <= 0 || h <= 0 || points.size() < 2) return;

        float min = Float.MAX_VALUE;
        float max = Float.MIN_VALUE;
        for (float v : points) {
            if (v < min) min = v;
            if (v > max) max = v;
        }
        float range = Math.max(1f, max - min);
        float padY = 4f * getResources().getDisplayMetrics().density;
        float usableH = h - padY * 2f;

        linePath.reset();
        fillPath.reset();
        int n = points.size();
        for (int i = 0; i < n; i++) {
            float x = (i / (float) (n - 1)) * w;
            float y = padY + usableH * (1f - (points.get(i) - min) / range);
            if (i == 0) {
                linePath.moveTo(x, y);
                fillPath.moveTo(x, h);
                fillPath.lineTo(x, y);
            } else {
                float prevX = ((i - 1) / (float) (n - 1)) * w;
                float prevY = padY + usableH * (1f - (points.get(i - 1) - min) / range);
                float midX = (prevX + x) / 2f;
                linePath.cubicTo(midX, prevY, midX, y, x, y);
                fillPath.cubicTo(midX, prevY, midX, y, x, y);
            }
            if (i == n - 1) {
                fillPath.lineTo(x, h);
                fillPath.close();
            }
        }
        canvas.drawPath(fillPath, fillPaint);
        canvas.drawPath(linePath, linePaint);
    }

    @Override
    protected void onDetachedFromWindow() {
        fillPaint.setShader(null);
        super.onDetachedFromWindow();
    }
}
