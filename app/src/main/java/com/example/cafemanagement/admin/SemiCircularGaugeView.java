package com.example.cafemanagement.admin;

import android.animation.ValueAnimator;
import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.RectF;
import android.os.SystemClock;
import android.text.TextPaint;
import android.util.AttributeSet;
import android.view.View;
import android.view.animation.DecelerateInterpolator;

import androidx.annotation.Nullable;

import com.example.cafemanagement.motion.MotionPrefs;

/**
 * Semi-circular / arc progress gauge for the Cafe House Dark Spatial OS.
 * Supports smooth throttled sweep animation and glowing tip marker.
 */
public class SemiCircularGaugeView extends View {

    private static final long MIN_ANIM_INTERVAL_MS = 650L;

    private final Paint trackPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint arcPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint tipGlowPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint tipDotPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final TextPaint valuePaint = new TextPaint(Paint.ANTI_ALIAS_FLAG);
    private final TextPaint labelPaint = new TextPaint(Paint.ANTI_ALIAS_FLAG);

    private float[] segmentFractions = new float[]{0.62f, 0.24f, 0.14f};
    private int[] segmentColors = new int[]{
            Color.parseColor("#C88A4B"),
            Color.parseColor("#4E8D6A"),
            Color.parseColor("#D97724")
    };
    private String centerValue = "62%";
    private String centerLabel = "OCCUPIED";
    private float strokeDp = 9f;

    private float animProgress = 1f;
    private float lastAnimatedTotal = -1f;
    private long lastAnimStartMs = 0L;
    private ValueAnimator sweepAnimator;

    public SemiCircularGaugeView(Context context) {
        super(context);
        init();
    }

    public SemiCircularGaugeView(Context context, @Nullable AttributeSet attrs) {
        super(context, attrs);
        init();
    }

    private void init() {
        float d = getResources().getDisplayMetrics().density;
        trackPaint.setStyle(Paint.Style.STROKE);
        trackPaint.setStrokeCap(Paint.Cap.ROUND);
        trackPaint.setColor(Color.parseColor("#2B201B"));
        trackPaint.setStrokeWidth(strokeDp * d);

        arcPaint.setStyle(Paint.Style.STROKE);
        arcPaint.setStrokeCap(Paint.Cap.ROUND);
        arcPaint.setStrokeWidth(strokeDp * d);

        tipGlowPaint.setStyle(Paint.Style.FILL);
        tipDotPaint.setStyle(Paint.Style.FILL);
        tipDotPaint.setColor(Color.parseColor("#FFF4E6"));

        valuePaint.setColor(Color.parseColor("#E8DFD5"));
        valuePaint.setTextAlign(Paint.Align.CENTER);
        valuePaint.setFakeBoldText(true);
        valuePaint.setTextSize(17f * d);
        valuePaint.setFontFeatureSettings("tnum");

        labelPaint.setColor(Color.parseColor("#9E8E82"));
        labelPaint.setTextAlign(Paint.Align.CENTER);
        labelPaint.setTextSize(9f * d);
        labelPaint.setFakeBoldText(true);
    }

    public void setGauge(float fraction, String valueText, String labelText, int accentColor) {
        float clamped = Math.max(0f, Math.min(1f, fraction));
        this.segmentFractions = new float[]{clamped};
        this.segmentColors = new int[]{accentColor};
        this.centerValue = valueText;
        this.centerLabel = labelText;
        triggerThrottledSweep(clamped);
    }

    public void setSegments(float[] fractions, int[] colors, String valueText, String labelText) {
        this.segmentFractions = fractions != null ? fractions : new float[]{0f};
        this.segmentColors = colors != null ? colors : new int[]{Color.parseColor("#C88A4B")};
        this.centerValue = valueText;
        this.centerLabel = labelText;
        float sum = 0f;
        for (float f : this.segmentFractions) sum += f;
        triggerThrottledSweep(sum);
    }

    private void triggerThrottledSweep(float totalFraction) {
        long now = SystemClock.uptimeMillis();
        boolean changedEnough = Math.abs(totalFraction - lastAnimatedTotal) >= 0.02f;
        boolean cooldownPassed = (now - lastAnimStartMs) >= MIN_ANIM_INTERVAL_MS;

        if (MotionPrefs.shouldReduceMotion(getContext()) || !changedEnough || !cooldownPassed) {
            if (sweepAnimator == null || !sweepAnimator.isRunning()) {
                animProgress = 1f;
            }
            invalidate();
            return;
        }

        lastAnimatedTotal = totalFraction;
        lastAnimStartMs = now;
        if (sweepAnimator != null) {
            sweepAnimator.cancel();
        }
        sweepAnimator = ValueAnimator.ofFloat(0.15f, 1f);
        sweepAnimator.setDuration(420L);
        sweepAnimator.setInterpolator(new DecelerateInterpolator());
        sweepAnimator.addUpdateListener(a -> {
            animProgress = (float) a.getAnimatedValue();
            invalidate();
        });
        sweepAnimator.start();
    }

    public void setCompact(boolean compact) {
        float d = getResources().getDisplayMetrics().density;
        strokeDp = compact ? 6.5f : 9.5f;
        trackPaint.setStrokeWidth(strokeDp * d);
        arcPaint.setStrokeWidth(strokeDp * d);
        valuePaint.setTextSize((compact ? 14f : 18f) * d);
        labelPaint.setTextSize((compact ? 8f : 9.5f) * d);
        invalidate();
    }

    @Override
    protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);
        int w = getWidth();
        int h = getHeight();
        if (w <= 0 || h <= 0) return;

        float d = getResources().getDisplayMetrics().density;
        float pad = strokeDp * d;
        float diameter = Math.min(w - pad * 2f, (h - pad) * 1.85f);
        float left = (w - diameter) / 2f;
        float top = pad * 0.8f;
        RectF oval = new RectF(left, top, left + diameter, top + diameter);

        canvas.drawArc(oval, 180f, 180f, false, trackPaint);

        float startAngle = 180f;
        float tipAngle = 180f;
        int tipColor = segmentColors.length > 0 ? segmentColors[0] : Color.parseColor("#C88A4B");
        boolean hasTip = false;

        for (int i = 0; i < segmentFractions.length; i++) {
            float sweep = Math.max(0f, segmentFractions[i]) * 180f * animProgress;
            if (sweep <= 0.5f) continue;
            int col = segmentColors[i % segmentColors.length];
            arcPaint.setColor(col);
            float drawSweep = Math.min(sweep, 360f - startAngle);
            canvas.drawArc(oval, startAngle, drawSweep, false, arcPaint);
            startAngle += drawSweep;
            tipAngle = startAngle;
            tipColor = col;
            hasTip = true;
        }

        if (hasTip) {
            double rad = Math.toRadians(tipAngle);
            float radius = diameter / 2f;
            float acx = oval.centerX() + (float) (radius * Math.cos(rad));
            float acy = oval.centerY() + (float) (radius * Math.sin(rad));
            tipGlowPaint.setColor(Color.argb(95, Color.red(tipColor), Color.green(tipColor), Color.blue(tipColor)));
            canvas.drawCircle(acx, acy, strokeDp * 0.95f * d, tipGlowPaint);
            canvas.drawCircle(acx, acy, strokeDp * 0.34f * d, tipDotPaint);
        }

        float cx = w / 2f;
        float cy = top + diameter * 0.44f;
        canvas.drawText(centerValue != null ? centerValue : "", cx, cy, valuePaint);
        if (centerLabel != null && !centerLabel.isEmpty()) {
            canvas.drawText(centerLabel, cx, cy + 13f * d, labelPaint);
        }
    }

    @Override
    protected void onDetachedFromWindow() {
        if (sweepAnimator != null) {
            sweepAnimator.cancel();
            sweepAnimator = null;
        }
        super.onDetachedFromWindow();
    }
}
