
package com.example.cafemanagement;

import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.RectF;
import android.os.Bundle;
import android.view.Gravity;
import android.view.View;
import android.widget.FrameLayout;
import android.widget.PopupMenu;
import android.widget.TextView;
import android.widget.Toast;

import androidx.appcompat.app.AppCompatActivity;

import com.example.cafemanagement.api.ApiClient;

import org.json.JSONArray;
import org.json.JSONObject;

import java.text.SimpleDateFormat;
import java.util.List;
import java.util.ArrayList;
import java.util.Calendar;
import java.util.Collections;
import java.util.Comparator;
import java.util.Date;
import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;

public class StaffReportsActivity extends AppCompatActivity {

    private TextView txtReportDate;
    private TextView btnReportDate;

    private TextView txtTotalOrders;
    private TextView txtCompletedOrders;
    private TextView txtPendingOrders;
    private TextView txtReadyOrders;

    private FrameLayout dailySalesContainer;
    private FrameLayout orderActivityContainer;
    private FrameLayout bestSellingContainer;
    private FrameLayout orderStatusContainer;

    private TextView txtAIReportSummary;
    private TextView btnGenerateAIReport;

    private static final int COFFEE = Color.rgb(53, 24, 13);
    private static final int BROWN = Color.rgb(166, 107, 53);
    private static final int MUTED = Color.rgb(128, 107, 91);
    private static final int GRID = Color.rgb(232, 215, 195);
    private static final int GREEN = Color.rgb(99, 139, 72);
    private static final int ORANGE = Color.rgb(196, 122, 40);

    private Calendar selectedStart;
    private Calendar selectedEnd;

    private boolean sevenDayReport = false;
    private String selectedPeriod = "Today";

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_staff_reports);

        getWindow().setStatusBarColor(COFFEE);
        getWindow().getDecorView().setSystemUiVisibility(0);

        initializeViews();
        initializeDateRange();
        setupNavigation();
        setupDateFilter();
        setupAIButton();

        updateReport();
    }

    private void initializeViews() {

        txtReportDate = findViewById(R.id.txtReportDate);
        btnReportDate = findViewById(R.id.btnReportDate);

        txtTotalOrders = findViewById(R.id.txtReportTotalOrders);
        txtCompletedOrders = findViewById(R.id.txtReportCompletedOrders);
        txtPendingOrders = findViewById(R.id.txtReportPendingOrders);
        txtReadyOrders = findViewById(R.id.txtReportReadyOrders);

        dailySalesContainer = findViewById(R.id.chartDailySalesContainer);
        orderActivityContainer = findViewById(R.id.chartOrderActivityContainer);
        bestSellingContainer = findViewById(R.id.chartBestSellingContainer);
        orderStatusContainer = findViewById(R.id.chartOrderStatusContainer);

        txtAIReportSummary = findViewById(R.id.txtAIReportSummary);
        btnGenerateAIReport = findViewById(R.id.btnGenerateAIReport);
    }

    private void initializeDateRange() {

        selectedStart = Calendar.getInstance();
        selectedEnd = Calendar.getInstance();

        setToStartOfDay(selectedStart);
        setToEndOfDay(selectedEnd);
    }

    private void setupNavigation() {

        View btnBack = findViewById(R.id.btnBackReports);

        btnBack.setOnClickListener(v -> finish());

        findViewById(R.id.navHome).setOnClickListener(v -> finish());

        findViewById(R.id.navOrders).setOnClickListener(v -> {
            startActivity(new android.content.Intent(
                    this, ManageOrdersActivity.class
            ));
            finish();
        });

        findViewById(R.id.navReports).setOnClickListener(v -> {
            // Already on Reports screen.
        });

        findViewById(R.id.navProfile).setOnClickListener(v -> {
            startActivity(new android.content.Intent(
                    this, StaffProfileActivity.class
            ));
            finish();
        });
    }

    private void setupDateFilter() {

        btnReportDate.setOnClickListener(v -> {

            PopupMenu popup = new PopupMenu(this, btnReportDate);

            popup.getMenu().add("Today");
            popup.getMenu().add("Yesterday");
            popup.getMenu().add("Last 7 Days");

            popup.setOnMenuItemClickListener(item -> {

                String choice = item.getTitle().toString();

                selectedPeriod = choice;

                if (choice.equals("Today")) {
                    setTodayRange();
                } else if (choice.equals("Yesterday")) {
                    setYesterdayRange();
                } else {
                    setLastSevenDaysRange();
                }

                updateReport();
                return true;
            });

            popup.show();
        });
    }

    private void setTodayRange() {

        selectedStart = Calendar.getInstance();
        selectedEnd = Calendar.getInstance();

        setToStartOfDay(selectedStart);
        setToEndOfDay(selectedEnd);

        sevenDayReport = false;
    }

    private void setYesterdayRange() {

        selectedStart = Calendar.getInstance();
        selectedStart.add(Calendar.DAY_OF_YEAR, -1);

        selectedEnd = (Calendar) selectedStart.clone();

        setToStartOfDay(selectedStart);
        setToEndOfDay(selectedEnd);

        sevenDayReport = false;
    }

    private void setLastSevenDaysRange() {

        selectedEnd = Calendar.getInstance();
        setToEndOfDay(selectedEnd);

        selectedStart = Calendar.getInstance();
        selectedStart.add(Calendar.DAY_OF_YEAR, -6);

        setToStartOfDay(selectedStart);

        sevenDayReport = true;
    }

    private void setToStartOfDay(Calendar calendar) {
        calendar.set(Calendar.HOUR_OF_DAY, 0);
        calendar.set(Calendar.MINUTE, 0);
        calendar.set(Calendar.SECOND, 0);
        calendar.set(Calendar.MILLISECOND, 0);
    }

    private void setToEndOfDay(Calendar calendar) {
        calendar.set(Calendar.HOUR_OF_DAY, 23);
        calendar.set(Calendar.MINUTE, 59);
        calendar.set(Calendar.SECOND, 59);
        calendar.set(Calendar.MILLISECOND, 999);
    }

    private boolean isInsideSelectedRange(long timestamp) {
        return timestamp >= selectedStart.getTimeInMillis()
                && timestamp <= selectedEnd.getTimeInMillis();
    }

    private boolean isCancelled(OrderData.CafeOrder order) {
        return order == null
                || OrderData.CANCELLED.equals(order.status);
    }

    // ---------------------------------------------------------
    // MAIN REPORT UPDATE
    // ---------------------------------------------------------

    private void updateReport() {

        updateDateLabels();
        updateSummaryCards();
        updateDailySalesChart();
        updateOrderActivityChart();
        updateBestSellingChart();
        updateOrderStatusChart();
    }

    private void updateDateLabels() {

        if (sevenDayReport) {
            txtReportDate.setText("Last 7 Days");
        } else if (selectedPeriod.equals("Yesterday")) {
            txtReportDate.setText("Yesterday's Report");
        } else {
            txtReportDate.setText("Today's Report");
        }

        btnReportDate.setText(selectedPeriod + "  ▾");
    }

    private void updateSummaryCards() {

        int total = 0;
        int completed = 0;
        int pending = 0;
        int ready = 0;

        for (OrderData.CafeOrder order : OrderData.orders) {

            if (isCancelled(order)) {
                continue;
            }

            if (!isInsideSelectedRange(order.createdAt)) {
                continue;
            }

            total++;

            if (OrderData.COMPLETED.equals(order.status)) {
                completed++;
            } else if (OrderData.PENDING.equals(order.status)) {
                pending++;
            } else if (OrderData.READY.equals(order.status)) {
                ready++;
            }
        }

        txtTotalOrders.setText(String.valueOf(total));
        txtCompletedOrders.setText(String.valueOf(completed));
        txtPendingOrders.setText(String.valueOf(pending));
        txtReadyOrders.setText(String.valueOf(ready));
    }

    // ---------------------------------------------------------
    // DAILY SALES CHART
    // Only paid, non-cancelled orders are counted.
    // ---------------------------------------------------------

    private void updateDailySalesChart() {

        ArrayList<String> labels = new ArrayList<>();
        ArrayList<Float> values = new ArrayList<>();

        int bucketCount = sevenDayReport ? 7 : 8;

        if (sevenDayReport) {

            Calendar day = (Calendar) selectedStart.clone();

            for (int i = 0; i < 7; i++) {

                labels.add(new SimpleDateFormat(
                        "EEE",
                        Locale.getDefault()
                ).format(day.getTime()));

                values.add(0f);
                day.add(Calendar.DAY_OF_YEAR, 1);
            }

        } else {

            for (int i = 0; i < 8; i++) {
                labels.add(String.format(Locale.getDefault(),
                        "%02d:00", i * 3));
                values.add(0f);
            }
        }

        for (OrderData.CafeOrder order : OrderData.orders) {

            if (isCancelled(order)) {
                continue;
            }

            if (!OrderData.PAID.equals(order.paymentStatus)) {
                continue;
            }

            if (!isInsideSelectedRange(order.paidAt)) {
                continue;
            }

            int bucket;

            if (sevenDayReport) {

                Calendar paidDay = Calendar.getInstance();
                paidDay.setTimeInMillis(order.paidAt);

                bucket = daysBetween(
                        selectedStart,
                        paidDay
                );

            } else {

                Calendar paidTime = Calendar.getInstance();
                paidTime.setTimeInMillis(order.paidAt);

                bucket = paidTime.get(Calendar.HOUR_OF_DAY) / 3;
            }

            if (bucket >= 0 && bucket < bucketCount) {
                values.set(
                        bucket,
                        values.get(bucket) + (float) order.total
                );
            }
        }

        addChart(
                dailySalesContainer,
                labels,
                values,
                false,
                "Rs.",
                BROWN
        );
    }

    // ---------------------------------------------------------
    // ORDER ACTIVITY CHART
    // Based on order creation time.
    // ---------------------------------------------------------

    private void updateOrderActivityChart() {

        ArrayList<String> labels = new ArrayList<>();
        ArrayList<Float> values = new ArrayList<>();

        int bucketCount = sevenDayReport ? 7 : 8;

        if (sevenDayReport) {

            Calendar day = (Calendar) selectedStart.clone();

            for (int i = 0; i < 7; i++) {

                labels.add(new SimpleDateFormat(
                        "EEE",
                        Locale.getDefault()
                ).format(day.getTime()));

                values.add(0f);
                day.add(Calendar.DAY_OF_YEAR, 1);
            }

        } else {

            for (int i = 0; i < 8; i++) {
                labels.add(String.format(Locale.getDefault(),
                        "%02d:00", i * 3));
                values.add(0f);
            }
        }

        for (OrderData.CafeOrder order : OrderData.orders) {

            if (isCancelled(order)) {
                continue;
            }

            if (!isInsideSelectedRange(order.createdAt)) {
                continue;
            }

            int bucket;

            if (sevenDayReport) {

                Calendar createdDay = Calendar.getInstance();
                createdDay.setTimeInMillis(order.createdAt);

                bucket = daysBetween(
                        selectedStart,
                        createdDay
                );

            } else {

                Calendar createdTime = Calendar.getInstance();
                createdTime.setTimeInMillis(order.createdAt);

                bucket = createdTime.get(Calendar.HOUR_OF_DAY) / 3;
            }

            if (bucket >= 0 && bucket < bucketCount) {
                values.set(
                        bucket,
                        values.get(bucket) + 1f
                );
            }
        }

        addChart(
                orderActivityContainer,
                labels,
                values,
                false,
                "orders",
                GREEN
        );
    }

    // ---------------------------------------------------------
    // BEST SELLING ITEMS
    // Uses actual quantities from CafeOrder.items.
    // ---------------------------------------------------------

    private void updateBestSellingChart() {

        Map<String, Integer> itemCounts = new LinkedHashMap<>();

        for (OrderData.CafeOrder order : OrderData.orders) {

            if (isCancelled(order)) {
                continue;
            }

            if (!isInsideSelectedRange(order.createdAt)) {
                continue;
            }

            if (order.items == null) {
                continue;
            }

            for (Map.Entry<String, Integer> entry
                    : order.items.entrySet()) {

                String itemName = entry.getKey();
                Integer quantity = entry.getValue();

                if (itemName == null || quantity == null || quantity <= 0) {
                    continue;
                }

                int current = itemCounts.containsKey(itemName)
                        ? itemCounts.get(itemName) : 0;

                itemCounts.put(itemName, current + quantity);
            }
        }

        ArrayList<Map.Entry<String, Integer>> sortedItems =
                new ArrayList<>(itemCounts.entrySet());

        Collections.sort(sortedItems,
                (a, b) -> Integer.compare(b.getValue(), a.getValue()));

        ArrayList<String> labels = new ArrayList<>();
        ArrayList<Float> values = new ArrayList<>();

        int limit = Math.min(5, sortedItems.size());

        for (int i = 0; i < limit; i++) {

            Map.Entry<String, Integer> entry = sortedItems.get(i);

            labels.add(entry.getKey());
            values.add(entry.getValue().floatValue());
        }

        addChart(
                bestSellingContainer,
                labels,
                values,
                true,
                "items",
                BROWN
        );
    }

    // ---------------------------------------------------------
    // ORDER STATUS CHART
    // Cancelled orders are excluded.
    // ---------------------------------------------------------

    private void updateOrderStatusChart() {

        String[] statuses = {
                OrderData.PENDING,
                OrderData.PREPARING,
                OrderData.READY,
                OrderData.COMPLETED
        };

        ArrayList<String> labels = new ArrayList<>();
        ArrayList<Float> values = new ArrayList<>();

        for (String status : statuses) {

            int count = 0;

            for (OrderData.CafeOrder order : OrderData.orders) {

                if (isCancelled(order)) {
                    continue;
                }

                if (!isInsideSelectedRange(order.createdAt)) {
                    continue;
                }

                if (status.equals(order.status)) {
                    count++;
                }
            }

            labels.add(status);
            values.add((float) count);
        }

        addChart(
                orderStatusContainer,
                labels,
                values,
                true,
                "orders",
                ORANGE
        );
    }

    // ---------------------------------------------------------
    // CHART CREATION
    // ---------------------------------------------------------

    private void addChart(
            FrameLayout container,
            ArrayList<String> labels,
            ArrayList<Float> values,
            boolean horizontal,
            String suffix,
            int barColor
    ) {

        container.removeAllViews();

        ReportChartView chart = new ReportChartView(
                this,
                labels,
                values,
                horizontal,
                suffix,
                barColor
        );

        container.addView(
                chart,
                new FrameLayout.LayoutParams(
                        FrameLayout.LayoutParams.MATCH_PARENT,
                        FrameLayout.LayoutParams.MATCH_PARENT
                )
        );
    }

    // ---------------------------------------------------------
    // AI INSIGHTS PLACEHOLDER
    // ---------------------------------------------------------

    private void setupAIButton() {

        txtAIReportSummary.setText(
                "Tap Generate AI Insights to analyze sales, peak hours, " +
                        "best sellers, and low-stock alerts from your live backend."
        );

        btnGenerateAIReport.setOnClickListener(v -> {
            String apiPeriod = sevenDayReport
                    ? "last_7_days"
                    : ("Yesterday".equals(selectedPeriod) ? "yesterday" : "today");

            txtAIReportSummary.setText("Analyzing café performance...");

            ApiClient.generateAiReportSummary(apiPeriod, new ApiClient.Callback<JSONObject>() {
                @Override
                public void onSuccess(JSONObject result) {
                    if (isFinishing() || isDestroyed()) return;
                    StringBuilder text = new StringBuilder();
                    text.append(result.optString("summary", "Analysis complete."));

                    JSONArray recs = result.optJSONArray("recommendations");
                    if (recs != null && recs.length() > 0) {
                        text.append("\n\nRecommendations:");
                        for (int i = 0; i < recs.length(); i++) {
                            text.append("\n• ").append(recs.optString(i));
                        }
                    }
                    txtAIReportSummary.setText(text.toString());
                }

                @Override
                public void onError(String message) {
                    if (isFinishing() || isDestroyed()) return;
                    txtAIReportSummary.setText(
                            "Could not reach report analysis backend: " + message
                    );
                    Toast.makeText(
                            StaffReportsActivity.this,
                            "Backend unreachable: " + message,
                            Toast.LENGTH_SHORT
                    ).show();
                }
            });
        });
    }

    // ---------------------------------------------------------
    // DATE HELPERS
    // ---------------------------------------------------------

    private int daysBetween(Calendar start, Calendar end) {

        Calendar first = (Calendar) start.clone();
        Calendar second = (Calendar) end.clone();

        setToStartOfDay(first);
        setToStartOfDay(second);

        long difference = second.getTimeInMillis()
                - first.getTimeInMillis();

        return (int) (difference / (24L * 60L * 60L * 1000L));
    }

    @Override
    protected void onResume() {
        super.onResume();

        if (txtTotalOrders != null) {
            updateReport();
            ApiClient.syncAllOrders(new ApiClient.Callback<List<OrderData.CafeOrder>>() {
                @Override
                public void onSuccess(List<OrderData.CafeOrder> result) {
                    if (!isFinishing() && !isDestroyed()) {
                        updateReport();
                    }
                }

                @Override
                public void onError(String message) {
                }
            });
        }
    }

    // =========================================================
    // CUSTOM NATIVE ANDROID CHART VIEW
    // No external chart library required.
    // =========================================================

    private static class ReportChartView extends View {

        private final ArrayList<String> labels;
        private final ArrayList<Float> values;

        private final boolean horizontal;
        private final String suffix;
        private final int barColor;

        private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);

        public ReportChartView(
                android.content.Context context,
                ArrayList<String> labels,
                ArrayList<Float> values,
                boolean horizontal,
                String suffix,
                int barColor
        ) {

            super(context);

            this.labels = new ArrayList<>(labels);
            this.values = new ArrayList<>(values);
            this.horizontal = horizontal;
            this.suffix = suffix;
            this.barColor = barColor;
        }

        @Override
        protected void onDraw(Canvas canvas) {

            super.onDraw(canvas);

            float width = getWidth();
            float height = getHeight();

            if (labels.isEmpty()) {
                drawEmptyMessage(canvas, width, height);
                return;
            }

            if (horizontal) {
                drawHorizontalChart(canvas, width, height);
            } else {
                drawVerticalChart(canvas, width, height);
            }
        }

        private void drawEmptyMessage(
                Canvas canvas,
                float width,
                float height
        ) {

            paint.setColor(MUTED);
            paint.setTextSize(13f);
            paint.setTextAlign(Paint.Align.CENTER);

            canvas.drawText(
                    "No report data available",
                    width / 2f,
                    height / 2f,
                    paint
            );
        }

        private void drawVerticalChart(
                Canvas canvas,
                float width,
                float height
        ) {

            float left = 12f;
            float right = width - 12f;
            float top = 12f;
            float bottom = height - 38f;

            float maxValue = 0f;

            for (float value : values) {
                maxValue = Math.max(maxValue, value);
            }

            if (maxValue <= 0) {
                maxValue = 1;
            }

            // Horizontal grid lines.
            paint.setColor(GRID);
            paint.setStrokeWidth(1f);

            for (int i = 0; i <= 4; i++) {

                float y = top + (bottom - top) * i / 4f;

                canvas.drawLine(
                        left,
                        y,
                        right,
                        y,
                        paint
                );
            }

            int count = labels.size();

            float slotWidth = (right - left) / count;
            float barWidth = Math.min(25f, slotWidth * 0.48f);

            for (int i = 0; i < count; i++) {

                float value = values.get(i);

                float barHeight = (value / maxValue)
                        * (bottom - top - 8f);

                float centerX = left + slotWidth * i
                        + slotWidth / 2f;

                float barTop = bottom - barHeight;

                paint.setColor(barColor);
                paint.setStyle(Paint.Style.FILL);

                RectF rect = new RectF(
                        centerX - barWidth / 2f,
                        barTop,
                        centerX + barWidth / 2f,
                        bottom
                );

                canvas.drawRoundRect(
                        rect,
                        7f,
                        7f,
                        paint
                );

                paint.setColor(COFFEE);
                paint.setTextSize(9f);
                paint.setTextAlign(Paint.Align.CENTER);

                String valueText = formatValue(value);

                canvas.drawText(
                        valueText,
                        centerX,
                        Math.max(top + 10f, barTop - 5f),
                        paint
                );

                paint.setColor(MUTED);
                paint.setTextSize(8f);

                String label = labels.get(i);

                canvas.drawText(
                        shorten(label, 7),
                        centerX,
                        bottom + 17f,
                        paint
                );
            }
        }

        private void drawHorizontalChart(
                Canvas canvas,
                float width,
                float height
        ) {

            float left = Math.min(width * 0.38f, 125f);
            float right = width - 45f;
            float top = 12f;
            float rowHeight = Math.max(
                    30f,
                    (height - 18f) / labels.size()
            );

            float maxValue = 0f;

            for (float value : values) {
                maxValue = Math.max(maxValue, value);
            }

            if (maxValue <= 0) {
                maxValue = 1;
            }

            for (int i = 0; i < labels.size(); i++) {

                float centerY = top + rowHeight * i
                        + rowHeight / 2f;

                String label = shorten(labels.get(i), 15);

                paint.setColor(MUTED);
                paint.setTextSize(10f);
                paint.setTextAlign(Paint.Align.LEFT);

                canvas.drawText(
                        label,
                        2f,
                        centerY + 4f,
                        paint
                );

                float availableWidth = right - left;

                paint.setColor(GRID);

                RectF background = new RectF(
                        left,
                        centerY - 6f,
                        right,
                        centerY + 6f
                );

                canvas.drawRoundRect(
                        background,
                        6f,
                        6f,
                        paint
                );

                float barWidth = (values.get(i) / maxValue)
                        * availableWidth;

                if (barWidth > 0) {

                    paint.setColor(barColor);

                    RectF bar = new RectF(
                            left,
                            centerY - 6f,
                            left + barWidth,
                            centerY + 6f
                    );

                    canvas.drawRoundRect(
                            bar,
                            6f,
                            6f,
                            paint
                    );
                }

                paint.setColor(COFFEE);
                paint.setTextSize(10f);
                paint.setTextAlign(Paint.Align.RIGHT);

                canvas.drawText(
                        formatValue(values.get(i)),
                        width - 2f,
                        centerY + 4f,
                        paint
                );
            }
        }

        private String formatValue(float value) {

            if (value == (int) value) {
                return String.valueOf((int) value);
            }

            return String.format(Locale.getDefault(),
                    "%.1f", value);
        }

        private String shorten(String value, int maxLength) {

            if (value == null) {
                return "";
            }

            if (value.length() <= maxLength) {
                return value;
            }

            return value.substring(0, maxLength - 1) + "…";
        }
    }
}
