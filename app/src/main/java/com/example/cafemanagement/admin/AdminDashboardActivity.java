package com.example.cafemanagement.admin;

import android.content.Intent;
import android.graphics.Color;
import android.os.Bundle;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.TextView;
import android.widget.Toast;

import androidx.appcompat.app.AlertDialog;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.view.GravityCompat;
import androidx.drawerlayout.widget.DrawerLayout;

import com.example.cafemanagement.ManageInventoryActivity;
import com.example.cafemanagement.ManageMenuActivity;
import com.example.cafemanagement.R;
import com.example.cafemanagement.api.ApiClient;
import com.example.cafemanagement.api.SessionManager;
import com.google.android.material.navigation.NavigationView;

import org.json.JSONArray;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

public class AdminDashboardActivity extends AppCompatActivity {

    private DrawerLayout drawerLayout;
    private ProgressBar progressBar;

    private TextView txtGreeting;
    private TextView txtNotificationBadge;
    private TextView txtTotalRevenue;
    private TextView txtTodayRevenue;
    private TextView txtWeeklyRevenue;
    private TextView txtMonthlyRevenue;
    private TextView txtTotalOrders;
    private TextView txtPendingOrders;
    private TextView txtPreparingOrders;
    private TextView txtReadyOrders;
    private TextView txtCompletedOrders;
    private TextView txtCancelledOrders;
    private TextView txtTotalStaff;
    private TextView txtTotalReservations;
    private TextView txtAvailableTables;
    private TextView txtOccupiedTables;
    private TextView txtReservedTables;
    private TextView txtLowStock;

    private TextView tabDaily;
    private TextView tabWeekly;
    private TextView tabMonthly;
    private RevenueBarChartView revenueChart;

    private TextView txtStatusDistribution;
    private LinearLayout layoutBestSelling;
    private LinearLayout layoutRecentOrders;
    private LinearLayout layoutRecentReservations;
    private LinearLayout layoutInventoryAlerts;

    private String selectedPeriod = "daily";
    private int lastLowStock = 0;
    private int lastPendingApprovals = 0;
    private int lastPendingOrders = 0;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        if (!AdminNavHelper.ensureAdminOrRedirect(this)) return;

        setContentView(R.layout.activity_admin_dashboard);
        getWindow().setStatusBarColor(Color.parseColor("#35180D"));

        selectedPeriod = getSharedPreferences("admin_prefs", MODE_PRIVATE)
                .getString("default_period", "daily");

        initViews();
        setupNavigation();
        setupListeners();
        stylePeriodTab(tabDaily, "daily".equals(selectedPeriod));
        stylePeriodTab(tabWeekly, "weekly".equals(selectedPeriod));
        stylePeriodTab(tabMonthly, "monthly".equals(selectedPeriod));
    }

    @Override
    protected void onResume() {
        super.onResume();
        if (!AdminNavHelper.ensureAdminOrRedirect(this)) return;
        loadDashboard();
    }

    private void initViews() {
        drawerLayout = findViewById(R.id.adminDrawerLayout);
        progressBar = findViewById(R.id.progressAdminDashboard);

        txtGreeting = findViewById(R.id.txtAdminGreeting);
        txtNotificationBadge = findViewById(R.id.txtNotificationBadge);
        txtTotalRevenue = findViewById(R.id.txtAdminTotalRevenue);
        txtTodayRevenue = findViewById(R.id.txtAdminTodayRevenue);
        txtWeeklyRevenue = findViewById(R.id.txtAdminWeeklyRevenue);
        txtMonthlyRevenue = findViewById(R.id.txtAdminMonthlyRevenue);
        txtTotalOrders = findViewById(R.id.txtAdminTotalOrders);
        txtPendingOrders = findViewById(R.id.txtAdminPendingOrders);
        txtPreparingOrders = findViewById(R.id.txtAdminPreparingOrders);
        txtReadyOrders = findViewById(R.id.txtAdminReadyOrders);
        txtCompletedOrders = findViewById(R.id.txtAdminCompletedOrders);
        txtCancelledOrders = findViewById(R.id.txtAdminCancelledOrders);
        txtTotalStaff = findViewById(R.id.txtAdminTotalStaff);
        txtTotalReservations = findViewById(R.id.txtAdminTotalReservations);
        txtAvailableTables = findViewById(R.id.txtAdminAvailableTables);
        txtOccupiedTables = findViewById(R.id.txtAdminOccupiedTables);
        txtReservedTables = findViewById(R.id.txtAdminReservedTables);
        txtLowStock = findViewById(R.id.txtAdminLowStock);

        tabDaily = findViewById(R.id.tabRevDaily);
        tabWeekly = findViewById(R.id.tabRevWeekly);
        tabMonthly = findViewById(R.id.tabRevMonthly);
        revenueChart = findViewById(R.id.adminRevenueChart);

        txtStatusDistribution = findViewById(R.id.txtAdminStatusDistribution);
        layoutBestSelling = findViewById(R.id.layoutAdminBestSelling);
        layoutRecentOrders = findViewById(R.id.layoutAdminRecentOrders);
        layoutRecentReservations = findViewById(R.id.layoutAdminRecentReservations);
        layoutInventoryAlerts = findViewById(R.id.layoutAdminInventoryAlerts);

        SessionManager session = SessionManager.getInstance(this);
        String name = session.getName().isEmpty() ? "Administrator" : session.getName();
        txtGreeting.setText(name);
    }

    private void setupNavigation() {
        NavigationView navView = findViewById(R.id.adminNavigationView);
        AdminNavHelper.setupDrawer(this, drawerLayout, navView, R.id.nav_admin_dashboard);

        findViewById(R.id.btnAdminMenu).setOnClickListener(v ->
                drawerLayout.openDrawer(GravityCompat.START));
        findViewById(R.id.btnAdminProfile).setOnClickListener(v ->
                startActivity(new Intent(this, AdminProfileActivity.class)));
        findViewById(R.id.btnAdminNotifications).setOnClickListener(v -> showAlertsDialog());
    }

    private void setupListeners() {
        findViewById(R.id.btnQuickStaff).setOnClickListener(v ->
                startActivity(new Intent(this, AdminStaffActivity.class)));
        findViewById(R.id.btnQuickMenu).setOnClickListener(v ->
                startActivity(new Intent(this, ManageMenuActivity.class)));
        findViewById(R.id.btnQuickInventory).setOnClickListener(v ->
                startActivity(new Intent(this, ManageInventoryActivity.class)));
        findViewById(R.id.btnQuickReports).setOnClickListener(v ->
                startActivity(new Intent(this, AdminReportsActivity.class)));
        findViewById(R.id.btnQuickOrders).setOnClickListener(v ->
                startActivity(new Intent(this, com.example.cafemanagement.ManageOrdersActivity.class)));
        findViewById(R.id.btnQuickAiAssistant).setOnClickListener(v ->
                startActivity(new Intent(this, AdminAiAssistantActivity.class)));
        findViewById(R.id.btnViewShortageReports).setOnClickListener(v ->
                startActivity(new Intent(this, AdminShortageReportsActivity.class)));

        tabDaily.setOnClickListener(v -> switchPeriod("daily"));
        tabWeekly.setOnClickListener(v -> switchPeriod("weekly"));
        tabMonthly.setOnClickListener(v -> switchPeriod("monthly"));
    }

    private void switchPeriod(String period) {
        selectedPeriod = period;
        stylePeriodTab(tabDaily, "daily".equals(period));
        stylePeriodTab(tabWeekly, "weekly".equals(period));
        stylePeriodTab(tabMonthly, "monthly".equals(period));
        loadDashboard();
    }

    private void stylePeriodTab(TextView tab, boolean selected) {
        if (selected) {
            tab.setBackgroundResource(R.drawable.bg_order_dark_button);
            tab.setTextColor(Color.parseColor("#FFF1DE"));
        } else {
            tab.setBackground(null);
            tab.setTextColor(Color.parseColor("#806B5B"));
        }
    }

    private void loadDashboard() {
        progressBar.setVisibility(View.VISIBLE);
        ApiClient.fetchAdminDashboard(selectedPeriod, new ApiClient.Callback<JSONObject>() {
            @Override
            public void onSuccess(JSONObject data) {
                if (isFinishing() || isDestroyed()) return;
                progressBar.setVisibility(View.GONE);
                bindDashboard(data);
            }

            @Override
            public void onError(String message) {
                if (isFinishing() || isDestroyed()) return;
                progressBar.setVisibility(View.GONE);
                Toast.makeText(AdminDashboardActivity.this, message, Toast.LENGTH_SHORT).show();
            }
        });
    }

    private void bindDashboard(JSONObject data) {
        txtTotalRevenue.setText(String.format(Locale.US, "Rs. %.0f", data.optDouble("totalRevenue", 0)));
        txtTodayRevenue.setText(String.format(Locale.US, "Rs. %.0f", data.optDouble("todayRevenue", 0)));
        txtWeeklyRevenue.setText(String.format(Locale.US, "Rs. %.0f", data.optDouble("weeklyRevenue", 0)));
        txtMonthlyRevenue.setText(String.format(Locale.US, "Rs. %.0f", data.optDouble("monthlyRevenue", 0)));
        txtTotalOrders.setText(String.valueOf(data.optInt("totalOrders", 0)));
        lastPendingOrders = data.optInt("pendingOrders", 0);
        txtPendingOrders.setText(String.valueOf(lastPendingOrders));
        txtPreparingOrders.setText(String.valueOf(data.optInt("preparingOrders", 0)));
        txtReadyOrders.setText(String.valueOf(data.optInt("readyOrders", 0)));
        txtCompletedOrders.setText(String.valueOf(data.optInt("completedOrders", 0)));
        txtCancelledOrders.setText(String.valueOf(data.optInt("cancelledOrders", 0)));
        txtTotalStaff.setText(String.valueOf(data.optInt("totalStaff", 0)));
        txtTotalReservations.setText(String.valueOf(data.optInt("totalReservations", 0)));
        txtAvailableTables.setText(String.valueOf(data.optInt("availableTables", 0)));
        txtOccupiedTables.setText(String.valueOf(data.optInt("occupiedTables", 0)));
        txtReservedTables.setText(String.valueOf(data.optInt("reservedTables", 0)));
        lastLowStock = data.optInt("lowStockCount", 0);
        txtLowStock.setText(String.valueOf(lastLowStock));
        lastPendingApprovals = data.optInt("pendingApprovals", 0);

        int alertCount = lastLowStock + lastPendingApprovals + (lastPendingOrders > 0 ? 1 : 0);
        if (alertCount > 0) {
            txtNotificationBadge.setText(String.valueOf(alertCount));
            txtNotificationBadge.setVisibility(View.VISIBLE);
        } else {
            txtNotificationBadge.setVisibility(View.GONE);
        }

        // Revenue chart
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
        revenueChart.setData(labels, values);

        // Order status distribution
        int pending = data.optInt("pendingOrders", 0);
        int preparing = data.optInt("preparingOrders", 0);
        int ready = data.optInt("readyOrders", 0);
        int completed = data.optInt("completedOrders", 0);
        int cancelled = data.optInt("cancelledOrders", 0);
        txtStatusDistribution.setText(String.format(
                Locale.US,
                "Pending: %d   •   Preparing: %d   •   Ready: %d\nCompleted: %d   •   Cancelled: %d",
                pending, preparing, ready, completed, cancelled
        ));

        // Best-selling items
        layoutBestSelling.removeAllViews();
        JSONArray bestArr = data.optJSONArray("bestSellingItems");
        if (bestArr == null || bestArr.length() == 0) {
            addEmptyRow(layoutBestSelling, "No sales recorded yet.");
        } else {
            for (int i = 0; i < bestArr.length(); i++) {
                JSONObject b = bestArr.optJSONObject(i);
                if (b == null) continue;
                addInfoRow(
                        layoutBestSelling,
                        (i + 1) + ". " + b.optString("name"),
                        b.optInt("quantity", 0) + " sold • Rs. "
                                + String.format(Locale.US, "%.0f", b.optDouble("revenue", 0))
                );
            }
        }

        // Recent orders
        layoutRecentOrders.removeAllViews();
        JSONArray ordersArr = data.optJSONArray("recentOrders");
        if (ordersArr == null || ordersArr.length() == 0) {
            addEmptyRow(layoutRecentOrders, "No orders yet.");
        } else {
            for (int i = 0; i < ordersArr.length(); i++) {
                JSONObject o = ordersArr.optJSONObject(i);
                if (o == null) continue;
                addInfoRow(
                        layoutRecentOrders,
                        "Order #" + o.optInt("orderNumber", 0) + " (" + o.optString("tableName") + ")",
                        o.optString("status") + " • Rs. "
                                + String.format(Locale.US, "%.0f", o.optDouble("total", 0))
                );
            }
        }

        // Recent reservations
        layoutRecentReservations.removeAllViews();
        JSONArray resArr = data.optJSONArray("recentReservations");
        if (resArr == null || resArr.length() == 0) {
            addEmptyRow(layoutRecentReservations, "No reservations yet.");
        } else {
            for (int i = 0; i < resArr.length(); i++) {
                JSONObject r = resArr.optJSONObject(i);
                if (r == null) continue;
                addInfoRow(
                        layoutRecentReservations,
                        r.optString("customerName") + " • " + r.optString("tableName"),
                        r.optString("date") + " " + r.optString("startTime")
                                + " (" + r.optString("status") + ")"
                );
            }
        }

        // Inventory alerts
        layoutInventoryAlerts.removeAllViews();
        JSONArray invArr = data.optJSONArray("inventoryAlerts");
        if (invArr == null || invArr.length() == 0) {
            addEmptyRow(layoutInventoryAlerts, "All inventory items are adequately stocked.");
        } else {
            for (int i = 0; i < invArr.length(); i++) {
                JSONObject a = invArr.optJSONObject(i);
                if (a == null) continue;
                addInfoRow(
                        layoutInventoryAlerts,
                        a.optString("name"),
                        String.format(Locale.US, "%.1f %s left (min %.1f)",
                                a.optDouble("quantity", 0),
                                a.optString("unit"),
                                a.optDouble("minimumStock", 0))
                );
            }
        }
    }

    private void addInfoRow(LinearLayout parent, String left, String right) {
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        int pad = (int) (6 * getResources().getDisplayMetrics().density);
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

    private void addEmptyRow(LinearLayout parent, String text) {
        TextView tv = new TextView(this);
        tv.setText(text);
        tv.setTextColor(Color.parseColor("#806B5B"));
        tv.setTextSize(13f);
        parent.addView(tv);
    }

    private void showAlertsDialog() {
        String msg = "• Pending Orders: " + lastPendingOrders + "\n"
                + "• Low Stock Items: " + lastLowStock + "\n"
                + "• Pending Staff Approvals: " + lastPendingApprovals;
        new AlertDialog.Builder(this)
                .setTitle("Administrator Alerts")
                .setMessage(msg)
                .setPositiveButton("OK", null)
                .show();
    }
}
