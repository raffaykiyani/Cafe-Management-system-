package com.example.cafemanagement.admin;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.DashPathEffect;
import android.graphics.Paint;
import android.graphics.RadialGradient;
import android.graphics.RectF;
import android.graphics.Shader;
import android.text.TextPaint;
import android.text.TextUtils;
import android.util.AttributeSet;
import android.view.MotionEvent;
import android.view.View;

import androidx.annotation.Nullable;

import com.example.cafemanagement.TableData;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * Full-bleed interactive dark-roast spatial floor canvas for Cafe House Admin OS.
 * Renders architectural cafe zones (Espresso Bar Counter, Indoor Seating, Patio)
 * and interactive table/zone pins backed by live Firestore data.
 */
public class SpatialFloorMapView extends View {

    public static final String MODE_OCCUPANCY = "Occupancy";
    public static final String MODE_ORDERS = "Orders";
    public static final String MODE_STOCK = "Stock";
    public static final String MODE_LIVE_CAM = "Live Cam";

    public static class ZonePin {
        public final String id;
        public final String title;
        public final String status;
        public final String subtitle;
        public final int seats;
        public final int peopleCount;
        public final float normX;
        public final float normY;
        public final boolean isTable;
        public final RectF hitRect = new RectF();

        public ZonePin(
                String id,
                String title,
                String status,
                String subtitle,
                int seats,
                int peopleCount,
                float normX,
                float normY,
                boolean isTable
        ) {
            this.id = id;
            this.title = title;
            this.status = status;
            this.subtitle = subtitle;
            this.seats = seats;
            this.peopleCount = peopleCount;
            this.normX = normX;
            this.normY = normY;
            this.isTable = isTable;
        }
    }

    public interface OnZoneSelectedListener {
        void onZoneSelected(ZonePin pin);
    }

    private final List<ZonePin> pins = new ArrayList<>();
    private String activeMode = MODE_OCCUPANCY;
    private String selectedPinId = null;
    private String searchFilter = "";
    private float pulseFactor = 0.5f;
    private OnZoneSelectedListener listener;

    private final Paint bgPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint gridPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint zoneFloorPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint zoneBorderPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint pinBgPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint pinBorderPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint dotPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint glowPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final TextPaint zoneLabelPaint = new TextPaint(Paint.ANTI_ALIAS_FLAG);
    private final TextPaint pinTitlePaint = new TextPaint(Paint.ANTI_ALIAS_FLAG);
    private final TextPaint pinSubPaint = new TextPaint(Paint.ANTI_ALIAS_FLAG);

    public SpatialFloorMapView(Context context) {
        super(context);
        init();
    }

    public SpatialFloorMapView(Context context, @Nullable AttributeSet attrs) {
        super(context, attrs);
        init();
    }

    private void init() {
        float d = getResources().getDisplayMetrics().density;

        bgPaint.setColor(Color.parseColor("#0D0A09"));

        gridPaint.setColor(Color.parseColor("#1D1512"));
        gridPaint.setStrokeWidth(1f * d);

        zoneFloorPaint.setColor(Color.parseColor("#140F0D"));
        zoneFloorPaint.setStyle(Paint.Style.FILL);

        zoneBorderPaint.setColor(Color.parseColor("#2E221D"));
        zoneBorderPaint.setStyle(Paint.Style.STROKE);
        zoneBorderPaint.setStrokeWidth(1.2f * d);
        zoneBorderPaint.setPathEffect(new DashPathEffect(new float[]{6f * d, 5f * d}, 0));

        zoneLabelPaint.setColor(Color.parseColor("#6E5D52"));
        zoneLabelPaint.setTextSize(10f * d);
        zoneLabelPaint.setFakeBoldText(true);
        zoneLabelPaint.setLetterSpacing(0.14f);

        pinBgPaint.setStyle(Paint.Style.FILL);
        pinBorderPaint.setStyle(Paint.Style.STROKE);
        pinBorderPaint.setStrokeWidth(1.3f * d);

        pinTitlePaint.setColor(Color.parseColor("#E8DFD5"));
        pinTitlePaint.setTextSize(11.5f * d);
        pinTitlePaint.setFakeBoldText(true);

        pinSubPaint.setColor(Color.parseColor("#9E8E82"));
        pinSubPaint.setTextSize(9.5f * d);

        seedDefaultZones();
    }

    private void seedDefaultZones() {
        pins.clear();
        pins.add(new ZonePin("bar_counter", "Bar Counter", "Active", "Espresso Station", 6, 2, 0.24f, 0.28f, false));
        pins.add(new ZonePin("table_1", "Table 1", "Available", "Indoor · 4 seats", 4, 0, 0.52f, 0.34f, true));
        pins.add(new ZonePin("table_4", "Table 4", "Occupied", "Indoor · 2 guests", 4, 2, 0.38f, 0.54f, true));
        pins.add(new ZonePin("patio", "Patio", "Available", "Outdoor · 6 seats", 6, 0, 0.64f, 0.62f, false));
        selectedPinId = "table_4";
    }

    public void setTables(List<TableData.CafeTable> tables) {
        pins.clear();
        // Always include signature architectural anchor zones
        pins.add(new ZonePin("bar_counter", "Bar Counter", "Active", "Espresso & Brew Bar", 6, 2, 0.22f, 0.28f, false));

        if (tables == null || tables.isEmpty()) {
            pins.add(new ZonePin("table_1", "Table 1", "Available", "Indoor · 4 seats", 4, 0, 0.50f, 0.34f, true));
            pins.add(new ZonePin("table_4", "Table 4", "Occupied", "Indoor · 2 guests", 4, 2, 0.36f, 0.53f, true));
        } else {
            int maxPins = Math.min(tables.size(), 8);
            float[][] slots = {
                    {0.48f, 0.30f}, {0.68f, 0.32f},
                    {0.34f, 0.48f}, {0.54f, 0.48f},
                    {0.72f, 0.50f}, {0.32f, 0.66f},
                    {0.52f, 0.66f}, {0.70f, 0.68f}
            };
            for (int i = 0; i < maxPins; i++) {
                TableData.CafeTable t = tables.get(i);
                String name = (t.name != null && !t.name.trim().isEmpty()) ? t.name : ("Table " + (i + 1));
                String st = (t.status != null && !t.status.trim().isEmpty()) ? t.status : "Available";
                String sub = st + (t.detectedPeopleCount > 0 ? " · " + t.detectedPeopleCount + "p" : " · " + t.seats + "s");
                pins.add(new ZonePin(
                        t.id != null ? t.id : ("t_" + i),
                        name,
                        st,
                        sub,
                        t.seats,
                        t.detectedPeopleCount,
                        slots[i][0],
                        slots[i][1],
                        true
                ));
            }
        }
        pins.add(new ZonePin("patio", "Patio", "Available", "Terrace Seating", 6, 0, 0.46f, 0.80f, false));

        if (selectedPinId == null && !pins.isEmpty()) {
            selectedPinId = pins.get(Math.min(1, pins.size() - 1)).id;
        }
        invalidate();
    }

    public void setFilterMode(String mode) {
        this.activeMode = mode != null ? mode : MODE_OCCUPANCY;
        invalidate();
    }

    public void setSearchFilter(String query) {
        this.searchFilter = query != null ? query.trim().toLowerCase(Locale.ROOT) : "";
        invalidate();
    }

    public void setSelectedPinId(String id) {
        this.selectedPinId = id;
        invalidate();
    }

    public void setPulseFactor(float factor) {
        this.pulseFactor = Math.max(0f, Math.min(1f, factor));
        invalidate();
    }

    @Nullable
    public ZonePin getSelectedPin() {
        for (ZonePin p : pins) {
            if (p.id.equals(selectedPinId)) return p;
        }
        return pins.isEmpty() ? null : pins.get(0);
    }

    public void setOnZoneSelectedListener(OnZoneSelectedListener listener) {
        this.listener = listener;
    }

    @Override
    protected void onSizeChanged(int w, int h, int oldw, int oldh) {
        super.onSizeChanged(w, h, oldw, oldh);
        if (w > 0 && h > 0) {
            bgPaint.setShader(new RadialGradient(
                    w * 0.45f,
                    h * 0.48f,
                    Math.max(w, h) * 0.7f,
                    Color.parseColor("#1A1310"),
                    Color.parseColor("#0D0A09"),
                    Shader.TileMode.CLAMP
            ));
        }
    }

    @Override
    protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);
        int w = getWidth();
        int h = getHeight();
        if (w <= 0 || h <= 0) return;

        float d = getResources().getDisplayMetrics().density;

        // 1. Deep obsidian radial floor canvas
        canvas.drawRect(0, 0, w, h, bgPaint);

        // 2. Subtle architectural grid
        float step = 36f * d;
        for (float x = 0; x < w; x += step) {
            canvas.drawLine(x, 0, x, h, gridPaint);
        }
        for (float y = 0; y < h; y += step) {
            canvas.drawLine(0, y, w, y, gridPaint);
        }

        // 3. Architectural floor zones (Espresso Bar, Main Lounge, Patio)
        drawArchitecturalZone(canvas, w * 0.12f, h * 0.18f, w * 0.36f, h * 0.38f, "ESPRESSO BAR", d);
        drawArchitecturalZone(canvas, w * 0.25f, h * 0.24f, w * 0.80f, h * 0.72f, "MAIN ROASTERY LOUNGE", d);
        drawArchitecturalZone(canvas, w * 0.28f, h * 0.74f, w * 0.68f, h * 0.90f, "PATIO TERRACE", d);

        // 4. Interactive zone & table pins
        for (ZonePin pin : pins) {
            boolean matchesSearch = searchFilter.isEmpty()
                    || pin.title.toLowerCase(Locale.ROOT).contains(searchFilter)
                    || pin.status.toLowerCase(Locale.ROOT).contains(searchFilter);

            float cx = pin.normX * w;
            float cy = pin.normY * h;
            boolean selected = pin.id.equals(selectedPinId);

            int accentColor = colorForPin(pin);
            float pillW = 114f * d;
            float pillH = 40f * d;
            float left = Math.max(8f * d, Math.min(w - pillW - 8f * d, cx - pillW / 2f));
            float top = Math.max(8f * d, Math.min(h - pillH - 8f * d, cy - pillH / 2f));
            pin.hitRect.set(left, top, left + pillW, top + pillH);

            if (selected) {
                float expand = (4f + 5f * pulseFactor) * d;
                int glowAlpha = (int) (36 + 52 * pulseFactor);
                glowPaint.setColor(Color.argb(glowAlpha, Color.red(accentColor), Color.green(accentColor), Color.blue(accentColor)));
                canvas.drawRoundRect(
                        left - expand, top - expand,
                        pin.hitRect.right + expand, pin.hitRect.bottom + expand,
                        24f * d, 24f * d, glowPaint
                );
            }

            pinBgPaint.setColor(selected ? Color.parseColor("#2A1E18") : Color.parseColor("#E61B1411"));
            pinBgPaint.setAlpha(matchesSearch ? 235 : 95);
            pinBorderPaint.setColor(selected ? accentColor : Color.parseColor("#3A2B24"));
            pinBorderPaint.setStrokeWidth((selected ? 1.8f : 1.0f) * d);

            canvas.drawRoundRect(pin.hitRect, 20f * d, 20f * d, pinBgPaint);
            canvas.drawRoundRect(pin.hitRect, 20f * d, 20f * d, pinBorderPaint);

            dotPaint.setColor(accentColor);
            dotPaint.setAlpha(matchesSearch ? 255 : 100);
            canvas.drawCircle(left + 14f * d, top + pillH / 2f, 4.5f * d, dotPaint);

            float maxTextW = pillW - 30f * d;
            pinTitlePaint.setAlpha(matchesSearch ? 255 : 110);
            pinSubPaint.setAlpha(matchesSearch ? 255 : 95);

            String title = TextUtils.ellipsize(pin.title, pinTitlePaint, maxTextW, TextUtils.TruncateAt.END).toString();
            String sub = TextUtils.ellipsize(subtitleForMode(pin), pinSubPaint, maxTextW, TextUtils.TruncateAt.END).toString();

            canvas.drawText(title, left + 24f * d, top + 17f * d, pinTitlePaint);
            canvas.drawText(sub, left + 24f * d, top + 30f * d, pinSubPaint);
        }
    }

    private void drawArchitecturalZone(Canvas canvas, float l, float t, float r, float b, String label, float d) {
        RectF rect = new RectF(l, t, r, b);
        canvas.drawRoundRect(rect, 18f * d, 18f * d, zoneFloorPaint);
        canvas.drawRoundRect(rect, 18f * d, 18f * d, zoneBorderPaint);
        canvas.drawText(label, l + 12f * d, t + 16f * d, zoneLabelPaint);
    }

    private int colorForPin(ZonePin pin) {
        if (MODE_LIVE_CAM.equals(activeMode)) {
            return pin.peopleCount > 0 ? Color.parseColor("#C88A4B") : Color.parseColor("#4E8D6A");
        }
        if (MODE_STOCK.equals(activeMode)) {
            return pin.isTable ? Color.parseColor("#C88A4B") : Color.parseColor("#D97724");
        }
        String st = pin.status != null ? pin.status.trim() : "";
        switch (st) {
            case "Occupied":
                return Color.parseColor("#D97724");
            case "Reserved":
                return Color.parseColor("#C88A4B");
            case "Available":
            case "Active":
                return Color.parseColor("#4E8D6A");
            default:
                return Color.parseColor("#9E8E82");
        }
    }

    private String subtitleForMode(ZonePin pin) {
        switch (activeMode) {
            case MODE_ORDERS:
                return "Occupied".equalsIgnoreCase(pin.status) ? "Active Order" : pin.status;
            case MODE_STOCK:
                return pin.isTable ? "Tableware OK" : "Beans 84%";
            case MODE_LIVE_CAM:
                return pin.peopleCount > 0 ? pin.peopleCount + " detected" : "Clear ROI";
            default:
                return pin.subtitle;
        }
    }

    @Override
    public boolean onTouchEvent(MotionEvent event) {
        if (event.getAction() == MotionEvent.ACTION_UP) {
            float x = event.getX();
            float y = event.getY();
            for (ZonePin pin : pins) {
                if (pin.hitRect.contains(x, y)) {
                    selectedPinId = pin.id;
                    invalidate();
                    if (listener != null) {
                        listener.onZoneSelected(pin);
                    }
                    return true;
                }
            }
        }
        return true;
    }

    @Override
    protected void onDetachedFromWindow() {
        listener = null;
        bgPaint.setShader(null);
        super.onDetachedFromWindow();
    }
}
