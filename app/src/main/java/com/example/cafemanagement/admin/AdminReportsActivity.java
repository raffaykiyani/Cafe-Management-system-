package com.example.cafemanagement.admin;

import android.app.DatePickerDialog;
import android.content.Intent;
import android.graphics.Color;
import android.os.Bundle;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.TextView;
import android.widget.Toast;

import androidx.appcompat.app.AppCompatActivity;
import androidx.core.view.GravityCompat;
import androidx.drawerlayout.widget.DrawerLayout;

import com.example.cafemanagement.R;
import com.example.cafemanagement.api.ApiClient;
import com.google.android.material.navigation.NavigationView;

import org.json.JSONArray;
import org.json.JSONObject;

import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Calendar;
import java.util.Date;
import java.util.List;
import java.util.Locale;
import java.util.TimeZone;

public class AdminReportsActivity extends AppCompatActivity {

    private DrawerLayout drawerLayout;
    private ProgressBar progressBar;
    private TextView txtRange;
    private TextView txtRevenue;
    private TextView txtOrders;
    private TextView txtCompleted;
    private TextView txtCancelled;
    private TextView txtInventoryStats;
    private RevenueBarChartView chartView;

    private TextView tabDaily;
    private TextView tabWeekly;
    private TextView tabMonthly;
    private TextView tabCustom;

    private LinearLayout layoutBestItems;
    private LinearLayout layoutLowItems;
    private LinearLayout layoutStaffPerf;

    private String lastExportSummary = "";

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        if (!AdminNavHelper.ensureAdminOrRedirect(this)) return;

        setContentView(R.layout.activity_admin_reports);
        getWindow().setStatusBarColor(Color.parseColor("#35180D"));

        drawerLayout = findViewById(R.id.adminDrawerLayout);
        progressBar = findViewById(R.id.progressAdminReports);
        txtRange = findViewById(R.id.txtAdminReportRange);
        txtRevenue = findViewById(R.id.txtReportRevenue);
        txtOrders = findViewById(R.id.txtReportOrders);
        txtCompleted = findViewById(R.id.txtReportCompleted);
        txtCancelled = findViewById(R.id.txtReportCancelled);
        txtInventoryStats = findViewById(R.id.txtReportInventoryStats);
        chartView = findViewById(R.id.adminReportChart);

        tabDaily = findViewById(R.id.tabReportDaily);
        tabWeekly = findViewById(R.id.tabReportWeekly);
        tabMonthly = findViewById(R.id.tabReportMonthly);
        tabCustom = findViewById(R.id.tabReportCustom);

        layoutBestItems = findViewById(R.id.layoutReportBestItems);
        layoutLowItems = findViewById(R.id.layoutReportLowItems);
        layoutStaffPerf = findViewById(R.id.layoutReportStaffPerf);

        NavigationView navView = findViewById(R.id.adminNavigationView);
        AdminNavHelper.setupDrawer(this, drawerLayout, navView, R.id.nav_admin_reports);

        findViewById(R.id.btnReportsMenu).setOnClickListener(v ->
                drawerLayout.openDrawer(GravityCompat.START));

        findViewById(R.id.btnShareAdminReport).setOnClickListener(v -> exportReport());

        tabDaily.setOnClickListener(v -> loadPreset("daily"));
        tabWeekly.setOnClickListener(v -> loadPreset("weekly"));
        tabMonthly.setOnClickListener(v -> loadPreset("monthly"));
        tabCustom.setOnClickListener(v -> pickCustomDateRange());

        loadPreset("daily");
    }

    private void styleTabs(String active) {
        styleTab(tabDaily, "daily".equals(active));
        styleTab(tabWeekly, "weekly".equals(active));
        styleTab(tabMonthly, "monthly".equals(active));
        styleTab(tabCustom, "custom".equals(active));
    }

    private void styleTab(TextView tab, boolean selected) {
        if (selected) {
            tab.setBackgroundResource(R.drawable.bg_order_dark_button);
            tab.setTextColor(Color.parseColor("#FFF1DE"));
        } else {
            tab.setBackgroundResource(R.drawable.bg_order_filter);
            tab.setTextColor(Color.parseColor("#35180D"));
        }
    }

    private void loadPreset(String mode) {
        styleTabs(mode);
        TimeZone pkTz = TimeZone.getTimeZone("Asia/Karachi");
        Calendar start = Calendar.getInstance(pkTz);
        Calendar end = Calendar.getInstance(pkTz);
        end.set(Calendar.HOUR_OF_DAY, 23);
        end.set(Calendar.MINUTE, 59);
        end.set(Calendar.SECOND, 59);
        end.set(Calendar.MILLISECOND, 999);

        boolean multiDay = false;
        if ("weekly".equals(mode)) {
            start.add(Calendar.DAY_OF_YEAR, -6);
            multiDay = true;
            txtRange.setText("Last 7 Days (Asia/Karachi)");
        } else if ("monthly".equals(mode)) {
            start.add(Calendar.DAY_OF_YEAR, -29);
            multiDay = true;
            txtRange.setText("Last 30 Days (Asia/Karachi)");
        } else {
            txtRange.setText("Today (Asia/Karachi)");
        }
        start.set(Calendar.HOUR_OF_DAY, 0);
        start.set(Calendar.MINUTE, 0);
        start.set(Calendar.SECOND, 0);
        start.set(Calendar.MILLISECOND, 0);

        fetchRange(start.getTimeInMillis(), end.getTimeInMillis(), multiDay);
    }

    private void pickCustomDateRange() {
        Calendar now = Calendar.getInstance(TimeZone.getTimeZone("Asia/Karachi"));
        new DatePickerDialog(this, (view, y1, m1, d1) -> {
            Calendar start = Calendar.getInstance(TimeZone.getTimeZone("Asia/Karachi"));
            start.set(y1, m1, d1, 0, 0, 0);
            start.set(Calendar.MILLISECOND, 0);

            new DatePickerDialog(this, (view2, y2, m2, d2) -> {
                Calendar end = Calendar.getInstance(TimeZone.getTimeZone("Asia/Karachi"));
                end.set(y2, m2, d2, 23, 59, 59);
                end.set(Calendar.MILLISECOND, 999);

                if (end.getTimeInMillis() < start.getTimeInMillis()) {
                    Toast.makeText(this, "End date must be on or after start date.", Toast.LENGTH_SHORT).show();
                    return;
                }
                styleTabs("custom");
                SimpleDateFormat sdf = new SimpleDateFormat("dd MMM yyyy", Locale.US);
                sdf.setTimeZone(TimeZone.getTimeZone("Asia/Karachi"));
                txtRange.setText(sdf.format(new Date(start.getTimeInMillis()))
                        + " – " + sdf.format(new Date(end.getTimeInMillis())));
                boolean multiDay = (end.getTimeInMillis() - start.getTimeInMillis()) > 86_400_000L;
                fetchRange(start.getTimeInMillis(), end.getTimeInMillis(), multiDay);
            }, y1, m1, d1).show();
        }, now.get(Calendar.YEAR), now.get(Calendar.MONTH), now.get(Calendar.DAY_OF_MONTH)).show();
    }

    private void fetchRange(long startMs, long endMs, boolean multiDay) {
        progressBar.setVisibility(View.VISIBLE);
        ApiClient.fetchAdminReport(startMs, endMs, multiDay, new ApiClient.Callback<JSONObject>() {
            @Override
            public void onSuccess(JSONObject data) {
                if (isFinishing() || isDestroyed()) return;
                progressBar.setVisibility(View.GONE);
                bindReport(data);
            }

            @Override
            public void onError(String message) {
                if (isFinishing() || isDestroyed()) return;
                progressBar.setVisibility(View.GONE);
                Toast.makeText(AdminReportsActivity.this, message, Toast.LENGTH_SHORT).show();
            }
        });
    }

    private void bindReport(JSONObject data) {
        double rev = data.optDouble("totalRevenue", 0);
        int orders = data.optInt("totalOrders", 0);
        int completed = data.optInt("completedOrders", 0);
        int cancelled = data.optInt("cancelledOrders", 0);

        txtRevenue.setText(String.format(Locale.US, "Rs. %.0f", rev));
        txtOrders.setText(String.valueOf(orders));
        txtCompleted.setText(String.valueOf(completed));
        txtCancelled.setText(String.valueOf(cancelled));

        lastExportSummary = "Café House Admin Report (" + txtRange.getText() + ")\n"
                + "Paid Revenue: Rs. " + String.format(Locale.US, "%.0f", rev) + "\n"
                + "Total Orders: " + orders + " (Completed: " + completed + ", Cancelled: " + cancelled + ")\n"
                + "Low-Stock Items: " + data.optInt("lowStockCount", 0)
                + " (Critical: " + data.optInt("criticalStockCount", 0) + ")";

        JSONArray labelsArr = data.optJSONArray("chartLabels");
        JSONArray valuesArr = data.optJSONArray("chartValues");
        List<String> labels = new ArrayList<>();
        List<Double> values = new ArrayList<>();
        if (labelsArr != null && valuesArr != null) {
            for (int i = 0; i < labelsArr.length(); i++) {
                labels.add(labelsArr.optString(i));
                values.add(valuesArr.optDouble(i, 0));
            }
        }
        chartView.setData(labels, values);

        renderItemList(layoutBestItems, data.optJSONArray("bestSellingItems"), "No menu sales recorded in this period.");
        renderItemList(layoutLowItems, data.optJSONArray("lowPerformingItems"), "No menu items available.");

        txtInventoryStats.setText(String.format(
                Locale.US,
                "Low-Stock Items: %d  (Critical: %d)\nShortage Reports — Pending: %d  •  Resolved: %d",
                data.optInt("lowStockCount", 0),
                data.optInt("criticalStockCount", 0),
                data.optInt("pendingShortages", 0),
                data.optInt("resolvedShortages", 0)
        ));

        layoutStaffPerf.removeAllViews();
        JSONArray staffArr = data.optJSONArray("staffPerformance");
        if (staffArr == null || staffArr.length() == 0) {
            addTextRow(layoutStaffPerf, "No staff-attributed order records found in this period.", "");
        } else {
            for (int i = 0; i < staffArr.length(); i++) {
                JSONObject s = staffArr.optJSONObject(i);
                if (s == null) continue;
                addTextRow(
                        layoutStaffPerf,
                        s.optString("name"),
                        s.optInt("orders", 0) + " orders • Rs. "
                                + String.format(Locale.US, "%.0f", s.optDouble("revenue", 0))
                );
            }
        }
    }

    private void renderItemList(LinearLayout container, JSONArray arr, String emptyMsg) {
        container.removeAllViews();
        if (arr == null || arr.length() == 0) {
            addTextRow(container, emptyMsg, "");
            return;
        }
        for (int i = 0; i < arr.length(); i++) {
            JSONObject obj = arr.optJSONObject(i);
            if (obj == null) continue;
            addTextRow(
                    container,
                    (i + 1) + ". " + obj.optString("name"),
                    obj.optInt("quantity", 0) + " sold • Rs. "
                            + String.format(Locale.US, "%.0f", obj.optDouble("revenue", 0))
            );
        }
    }

    private void addTextRow(LinearLayout parent, String left, String right) {
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        int pad = (int) (5 * getResources().getDisplayMetrics().density);
        row.setPadding(0, pad, 0, pad);

        TextView tvLeft = new TextView(this);
        tvLeft.setLayoutParams(new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
        tvLeft.setText(left);
        tvLeft.setTextColor(Color.parseColor("#35180D"));
        tvLeft.setTextSize(13f);

        TextView tvRight = new TextView(this);
        tvRight.setText(right);
        tvRight.setTextColor(Color.parseColor("#806B5B"));
        tvRight.setTextSize(12f);

        row.addView(tvLeft);
        row.addView(tvRight);
        parent.addView(row);
    }

    private void exportReport() {
        if (lastExportSummary.isEmpty()) {
            Toast.makeText(this, "Report is still loading.", Toast.LENGTH_SHORT).show();
            return;
        }
        Intent share = new Intent(Intent.ACTION_SEND);
        share.setType("text/plain");
        share.putExtra(Intent.EXTRA_SUBJECT, "Café House Administrator Report");
        share.putExtra(Intent.EXTRA_TEXT, lastExportSummary);
        startActivity(Intent.createChooser(share, "Export Report"));
    }
}
