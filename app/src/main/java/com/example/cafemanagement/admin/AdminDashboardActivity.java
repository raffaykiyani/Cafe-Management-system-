package com.example.cafemanagement.admin;

import android.content.Intent;
import android.content.res.ColorStateList;
import android.graphics.Color;
import android.graphics.drawable.GradientDrawable;
import android.os.Bundle;
import android.text.Editable;
import android.text.TextWatcher;
import android.view.Gravity;
import android.view.View;
import android.widget.EditText;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.TextView;
import android.widget.Toast;

import androidx.appcompat.app.AlertDialog;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.view.GravityCompat;
import androidx.drawerlayout.widget.DrawerLayout;

import com.example.cafemanagement.ManageOrdersActivity;
import com.example.cafemanagement.ManageTablesActivity;
import com.example.cafemanagement.R;
import com.example.cafemanagement.TableData;
import com.example.cafemanagement.TableOccupancyDashboardActivity;
import com.example.cafemanagement.VisionModels;
import com.example.cafemanagement.api.ApiClient;
import com.example.cafemanagement.api.SessionManager;
import com.example.cafemanagement.motion.CardFlipHelper;
import com.example.cafemanagement.motion.FloorMapMotionHelper;
import com.example.cafemanagement.motion.LottieHookHelper;
import com.example.cafemanagement.motion.StaggerEntranceHelper;
import com.google.android.material.bottomsheet.BottomSheetBehavior;
import com.google.android.material.navigation.NavigationView;
import com.google.firebase.firestore.ListenerRegistration;

import org.json.JSONArray;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;

/**
 * Cafe House Spatial OS Admin Dashboard.
 * Dark roasted espresso glass UI with full-bleed interactive floor canvas,
 * left navigation rail, bottom-left mix/forecast charts, and right inspector dock
 * (or draggable BottomSheet on portrait phones).
 */
public class AdminDashboardActivity extends AppCompatActivity {

    private DrawerLayout drawerLayout;
    private ProgressBar progressBar;

    // Top Floating Bar
    private TextView txtGreeting;
    private TextView txtAdminProfileChip;
    private TextView txtNotificationBadge;
    private EditText edtSpatialSearch;

    // Full-Bleed Floor Map & Filter Chips
    private SpatialFloorMapView spatialFloorMap;
    private TextView chipFilterOccupancy;
    private TextView chipFilterOrders;
    private TextView chipFilterStock;
    private TextView chipFilterLiveCam;

    // Left Navigation Rail
    private LinearLayout railOverview;
    private LinearLayout railTables;
    private LinearLayout railOrders;
    private LinearLayout railAlerts;
    private LinearLayout railReports;

    // Bottom-Left Charts
    private SemiCircularGaugeView gaugeOrderMix;
    private LinearLayout layoutMixLegend;
    private TextView tabRevDaily;
    private TextView tabRevWeekly;
    private TextView tabRevMonthly;
    private ForecastBarChartView revenueChart;

    // Right Inspector & Metrics Dock
    private TextView txtAdminTotalOrders;
    private TextView txtAdminPendingOrders;
    private SparklineView sparklineOrders;
    private TextView txtAdminTotalStaff;
    private TextView txtStaffTickIndicator;
    private TextView txtAdminTodayRevenue;
    private TextView txtAdminTotalRevenue;
    private SemiCircularGaugeView gaugeOccupancy;

    private TextView txtActiveOrderTitle;
    private TextView txtActiveOrderAmount;
    private TextView pillOrderPending;
    private TextView pillOrderPreparing;
    private TextView pillOrderReady;
    private TextView pillOrderCompleted;

    private LinearLayout layoutRecentAlerts;
    private TextView txtInspectorTitle;
    private TextView txtInspectorMetrics;
    private TextView txtInspectorStatusChip;

    // 2.5D/3D Motion & Interactive Flip Views
    private FloorMapMotionHelper floorMapMotionHelper;
    private View cardOverviewOrders;
    private View layoutOrdersCardFront;
    private View layoutOrdersCardBack;
    private TextView txtOrdersBreakdown;
    private boolean ordersCardFlipped = false;
    private boolean entranceAnimated = false;

    private String selectedPeriod = "daily";
    private int lastLowStock = 0;
    private int lastPendingApprovals = 0;
    private int lastPendingOrders = 0;
    private String lastCameraStatusText = "Standby · On-device TFLite ready";

    private ListenerRegistration tablesListener;
    private ListenerRegistration camerasListener;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        if (!AdminNavHelper.ensureAdminOrRedirect(this)) return;

        setContentView(R.layout.activity_admin_dashboard);
        getWindow().setStatusBarColor(Color.parseColor("#0D0A09"));

        selectedPeriod = getSharedPreferences("admin_prefs", MODE_PRIVATE)
                .getString("default_period", "daily");

        initViews();
        setupNavigation();
        setupListeners();
        stylePeriodTab(tabRevDaily, "daily".equals(selectedPeriod));
        stylePeriodTab(tabRevWeekly, "weekly".equals(selectedPeriod));
        stylePeriodTab(tabRevMonthly, "monthly".equals(selectedPeriod));
        styleMapFilterChip(chipFilterOccupancy);
        highlightRailItem(railOverview);
    }

    @Override
    protected void onResume() {
        super.onResume();
        if (!AdminNavHelper.ensureAdminOrRedirect(this)) return;
        loadDashboard();
        startRealtimeListeners();
        if (floorMapMotionHelper != null) {
            floorMapMotionHelper.startPulse();
        }
    }

    @Override
    protected void onPause() {
        if (floorMapMotionHelper != null) {
            floorMapMotionHelper.pausePulse();
        }
        stopRealtimeListeners();
        super.onPause();
    }

    private void initViews() {
        drawerLayout = findViewById(R.id.adminDrawerLayout);
        progressBar = findViewById(R.id.progressAdminDashboard);

        txtGreeting = findViewById(R.id.txtAdminGreeting);
        txtAdminProfileChip = findViewById(R.id.txtAdminProfileChip);
        txtNotificationBadge = findViewById(R.id.txtNotificationBadge);
        edtSpatialSearch = findViewById(R.id.edtSpatialSearch);

        spatialFloorMap = findViewById(R.id.spatialFloorMap);
        chipFilterOccupancy = findViewById(R.id.chipFilterOccupancy);
        chipFilterOrders = findViewById(R.id.chipFilterOrders);
        chipFilterStock = findViewById(R.id.chipFilterStock);
        chipFilterLiveCam = findViewById(R.id.chipFilterLiveCam);

        railOverview = findViewById(R.id.railOverview);
        railTables = findViewById(R.id.railTables);
        railOrders = findViewById(R.id.railOrders);
        railAlerts = findViewById(R.id.railAlerts);
        railReports = findViewById(R.id.railReports);

        gaugeOrderMix = findViewById(R.id.gaugeOrderMix);
        layoutMixLegend = findViewById(R.id.layoutMixLegend);
        tabRevDaily = findViewById(R.id.tabRevDaily);
        tabRevWeekly = findViewById(R.id.tabRevWeekly);
        tabRevMonthly = findViewById(R.id.tabRevMonthly);
        revenueChart = findViewById(R.id.adminRevenueChart);

        txtAdminTotalOrders = findViewById(R.id.txtAdminTotalOrders);
        txtAdminPendingOrders = findViewById(R.id.txtAdminPendingOrders);
        sparklineOrders = findViewById(R.id.sparklineOrders);
        txtAdminTotalStaff = findViewById(R.id.txtAdminTotalStaff);
        txtStaffTickIndicator = findViewById(R.id.txtStaffTickIndicator);
        txtAdminTodayRevenue = findViewById(R.id.txtAdminTodayRevenue);
        txtAdminTotalRevenue = findViewById(R.id.txtAdminTotalRevenue);
        gaugeOccupancy = findViewById(R.id.gaugeOccupancy);
        if (gaugeOccupancy != null) {
            gaugeOccupancy.setCompact(true);
        }

        txtActiveOrderTitle = findViewById(R.id.txtActiveOrderTitle);
        txtActiveOrderAmount = findViewById(R.id.txtActiveOrderAmount);
        pillOrderPending = findViewById(R.id.pillOrderPending);
        pillOrderPreparing = findViewById(R.id.pillOrderPreparing);
        pillOrderReady = findViewById(R.id.pillOrderReady);
        pillOrderCompleted = findViewById(R.id.pillOrderCompleted);

        layoutRecentAlerts = findViewById(R.id.layoutRecentAlerts);
        txtInspectorTitle = findViewById(R.id.txtInspectorTitle);
        txtInspectorMetrics = findViewById(R.id.txtInspectorMetrics);
        txtInspectorStatusChip = findViewById(R.id.txtInspectorStatusChip);

        cardOverviewOrders = findViewById(R.id.cardOverviewOrders);
        layoutOrdersCardFront = findViewById(R.id.layoutOrdersCardFront);
        layoutOrdersCardBack = findViewById(R.id.layoutOrdersCardBack);
        txtOrdersBreakdown = findViewById(R.id.txtOrdersBreakdown);

        View cardSelectedInspector = findViewById(R.id.cardSelectedInspector);
        floorMapMotionHelper = new FloorMapMotionHelper(spatialFloorMap, cardSelectedInspector);

        View bottomSheet = findViewById(R.id.bottomSheetInspector);
        View scrim = findViewById(R.id.viewFloorScrim);
        if (bottomSheet != null) {
            try {
                BottomSheetBehavior<View> behavior = BottomSheetBehavior.from(bottomSheet);
                floorMapMotionHelper.attachBottomSheetParallax(behavior, scrim);
            } catch (IllegalArgumentException ignored) {}
        }

        CardFlipHelper.attachMicroTilt(cardOverviewOrders);
        CardFlipHelper.attachMicroTilt(findViewById(R.id.cardOverviewStaff));
        CardFlipHelper.attachMicroTilt(findViewById(R.id.cardOverviewRevenue));
        CardFlipHelper.attachMicroTilt(findViewById(R.id.cardOverviewOccupancy));
        CardFlipHelper.attachMicroTilt(cardSelectedInspector);

        if (cardOverviewOrders != null) {
            cardOverviewOrders.setOnClickListener(v -> {
                ordersCardFlipped = !ordersCardFlipped;
                CardFlipHelper.flip(cardOverviewOrders, layoutOrdersCardFront, layoutOrdersCardBack, ordersCardFlipped);
            });
        }

        LottieHookHelper.bindOptionalAsset(
                findViewById(R.id.lottieAiAssistOrb),
                findViewById(R.id.imgAiAssistOrbFallback),
                "ai_assist_orb.json",
                R.drawable.ic_coffee_cup
        );

        SessionManager session = SessionManager.getInstance(this);
        String name = session.getName().isEmpty() ? "RAFFAY" : session.getName().toUpperCase(Locale.ROOT);
        txtGreeting.setText("ADMIN DASHBOARD · " + name);
        if (txtAdminProfileChip != null) {
            txtAdminProfileChip.setText(name);
        }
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
        // Map filter chips
        chipFilterOccupancy.setOnClickListener(v -> {
            styleMapFilterChip(chipFilterOccupancy);
            spatialFloorMap.setFilterMode(SpatialFloorMapView.MODE_OCCUPANCY);
        });
        chipFilterOrders.setOnClickListener(v -> {
            styleMapFilterChip(chipFilterOrders);
            spatialFloorMap.setFilterMode(SpatialFloorMapView.MODE_ORDERS);
        });
        chipFilterStock.setOnClickListener(v -> {
            styleMapFilterChip(chipFilterStock);
            spatialFloorMap.setFilterMode(SpatialFloorMapView.MODE_STOCK);
        });
        chipFilterLiveCam.setOnClickListener(v -> {
            styleMapFilterChip(chipFilterLiveCam);
            spatialFloorMap.setFilterMode(SpatialFloorMapView.MODE_LIVE_CAM);
        });

        // Search pill filters map pins in real time
        if (edtSpatialSearch != null) {
            edtSpatialSearch.addTextChangedListener(new TextWatcher() {
                @Override public void beforeTextChanged(CharSequence s, int start, int count, int after) {}
                @Override public void onTextChanged(CharSequence s, int start, int before, int count) {
                    spatialFloorMap.setSearchFilter(s != null ? s.toString() : "");
                }
                @Override public void afterTextChanged(Editable s) {}
            });
        }

        // Left navigation rail
        railOverview.setOnClickListener(v -> {
            highlightRailItem(railOverview);
            loadDashboard();
        });
        railTables.setOnClickListener(v -> {
            highlightRailItem(railTables);
            startActivity(new Intent(this, ManageTablesActivity.class));
        });
        railOrders.setOnClickListener(v -> {
            highlightRailItem(railOrders);
            startActivity(new Intent(this, ManageOrdersActivity.class));
        });
        railAlerts.setOnClickListener(v -> {
            highlightRailItem(railAlerts);
            startActivity(new Intent(this, AdminShortageReportsActivity.class));
        });
        railReports.setOnClickListener(v -> {
            highlightRailItem(railReports);
            startActivity(new Intent(this, AdminReportsActivity.class));
        });

        // Forecast period tabs
        tabRevDaily.setOnClickListener(v -> switchPeriod("daily"));
        tabRevWeekly.setOnClickListener(v -> switchPeriod("weekly"));
        tabRevMonthly.setOnClickListener(v -> switchPeriod("monthly"));

        // Floor map pin selection updates Inspector card
        spatialFloorMap.setOnZoneSelectedListener(this::bindInspectorPin);

        // Inspector action buttons
        findViewById(R.id.btnInspectorViewOrders).setOnClickListener(v ->
                startActivity(new Intent(this, ManageOrdersActivity.class)));
        findViewById(R.id.btnInspectorOpenCamera).setOnClickListener(v ->
                startActivity(new Intent(this, TableOccupancyDashboardActivity.class)));
    }

    private void switchPeriod(String period) {
        selectedPeriod = period;
        stylePeriodTab(tabRevDaily, "daily".equals(period));
        stylePeriodTab(tabRevWeekly, "weekly".equals(period));
        stylePeriodTab(tabRevMonthly, "monthly".equals(period));
        loadDashboard();
    }

    private void stylePeriodTab(TextView tab, boolean selected) {
        if (selected) {
            tab.setBackgroundResource(R.drawable.bg_cafe_glass_pill);
            tab.setBackgroundTintList(ColorStateList.valueOf(Color.parseColor("#C88A4B")));
            tab.setTextColor(Color.parseColor("#0D0A09"));
        } else {
            tab.setBackground(null);
            tab.setBackgroundTintList(null);
            tab.setTextColor(Color.parseColor("#9E8E82"));
        }
    }

    private void styleMapFilterChip(TextView activeChip) {
        TextView[] all = {chipFilterOccupancy, chipFilterOrders, chipFilterStock, chipFilterLiveCam};
        for (TextView chip : all) {
            boolean active = (chip == activeChip);
            chip.setBackgroundResource(R.drawable.bg_cafe_glass_pill);
            chip.setBackgroundTintList(active
                    ? ColorStateList.valueOf(Color.parseColor("#C88A4B"))
                    : null);
            chip.setTextColor(Color.parseColor(active ? "#0D0A09" : "#E8DFD5"));
        }
    }

    private void highlightRailItem(LinearLayout activeRail) {
        LinearLayout[] all = {railOverview, railTables, railOrders, railAlerts, railReports};
        for (LinearLayout item : all) {
            boolean active = (item == activeRail);
            if (active) {
                item.setBackgroundResource(R.drawable.bg_cafe_glass_tile);
                item.setBackgroundTintList(ColorStateList.valueOf(Color.parseColor("#C88A4B")));
            } else {
                item.setBackground(null);
                item.setBackgroundTintList(null);
            }
            if (item.getChildCount() >= 2) {
                View icon = item.getChildAt(0);
                View lbl = item.getChildAt(1);
                if (icon instanceof ImageView) {
                    ((ImageView) icon).setColorFilter(Color.parseColor(active ? "#0D0A09" : "#9E8E82"));
                }
                if (lbl instanceof TextView) {
                    ((TextView) lbl).setTextColor(Color.parseColor(active ? "#0D0A09" : "#9E8E82"));
                }
            }
        }
    }

    private void startRealtimeListeners() {
        stopRealtimeListeners();
        tablesListener = ApiClient.listenTables(new ApiClient.Callback<List<TableData.CafeTable>>() {
            @Override
            public void onSuccess(List<TableData.CafeTable> tables) {
                if (isFinishing() || isDestroyed()) return;
                spatialFloorMap.setTables(tables);
                SpatialFloorMapView.ZonePin selected = spatialFloorMap.getSelectedPin();
                if (selected != null) {
                    bindInspectorPin(selected);
                }
                updateOccupancyGaugeFromTables(tables);
            }

            @Override
            public void onError(String message) {
                // Keep cached floor map state on transient errors
            }
        });

        camerasListener = ApiClient.listenCameraStatus(new ApiClient.Callback<List<VisionModels.CameraStatusInfo>>() {
            @Override
            public void onSuccess(List<VisionModels.CameraStatusInfo> result) {
                if (isFinishing() || isDestroyed()) return;
                if (result != null && !result.isEmpty()) {
                    VisionModels.CameraStatusInfo c = result.get(0);
                    lastCameraStatusText = (c.online ? "ONLINE" : "OFFLINE")
                            + " · " + String.format(Locale.US, "%.1f FPS", c.inferenceFps);
                    renderMessagesAndAlerts(null);
                }
            }

            @Override
            public void onError(String message) {}
        });
    }

    private void stopRealtimeListeners() {
        if (tablesListener != null) {
            tablesListener.remove();
            tablesListener = null;
        }
        if (camerasListener != null) {
            camerasListener.remove();
            camerasListener = null;
        }
    }

    private void updateOccupancyGaugeFromTables(List<TableData.CafeTable> tables) {
        if (gaugeOccupancy == null || tables == null) return;
        int total = tables.size();
        int occupied = 0;
        for (TableData.CafeTable t : tables) {
            if ("Occupied".equalsIgnoreCase(t.status)) occupied++;
        }
        float pct = total > 0 ? (occupied / (float) total) : 0f;
        gaugeOccupancy.setGauge(
                pct,
                String.format(Locale.US, "%.0f%%", pct * 100f),
                occupied + "/" + total + " TBLS",
                Color.parseColor("#C88A4B")
        );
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
        // 2x2 Cafe Overview Grid
        int totalOrders = data.optInt("totalOrders", 0);
        lastPendingOrders = data.optInt("pendingOrders", 0);
        int preparingOrders = data.optInt("preparingOrders", 0);
        int readyOrders = data.optInt("readyOrders", 0);
        txtAdminTotalOrders.setText(String.valueOf(totalOrders));
        txtAdminPendingOrders.setText(lastPendingOrders + " pending");
        if (txtOrdersBreakdown != null) {
            txtOrdersBreakdown.setText(String.format(
                    Locale.US,
                    "Pending: %d\nPreparing: %d\nReady: %d",
                    lastPendingOrders,
                    preparingOrders,
                    readyOrders
            ));
        }

        if (!entranceAnimated) {
            entranceAnimated = true;
            android.view.ViewGroup inspectorGroup = findViewById(R.id.layoutInspectorContainer);
            StaggerEntranceHelper.animateChildren(inspectorGroup);
        }

        int totalStaff = data.optInt("totalStaff", 0);
        txtAdminTotalStaff.setText(String.valueOf(totalStaff));
        StringBuilder ticks = new StringBuilder();
        int filled = Math.min(7, Math.max(1, totalStaff));
        for (int i = 0; i < 7; i++) {
            ticks.append(i < filled ? "▮" : "▯");
        }
        txtStaffTickIndicator.setText(ticks.toString());

        txtAdminTodayRevenue.setText(String.format(Locale.US, "Rs. %.0f", data.optDouble("todayRevenue", 0)));
        txtAdminTotalRevenue.setText(String.format(Locale.US, "Total Rs. %.0f", data.optDouble("totalRevenue", 0)));

        int avail = data.optInt("availableTables", 0);
        int occ = data.optInt("occupiedTables", 0);
        int res = data.optInt("reservedTables", 0);
        int tblTotal = Math.max(1, avail + occ + res);
        if (gaugeOccupancy != null) {
            float occFrac = occ / (float) tblTotal;
            gaugeOccupancy.setGauge(
                    occFrac,
                    String.format(Locale.US, "%.0f%%", occFrac * 100f),
                    occ + "/" + tblTotal + " TBLS",
                    Color.parseColor("#C88A4B")
            );
        }

        lastLowStock = data.optInt("lowStockCount", 0);
        lastPendingApprovals = data.optInt("pendingApprovals", 0);
        int alertCount = lastLowStock + lastPendingApprovals + (lastPendingOrders > 0 ? 1 : 0);
        if (alertCount > 0) {
            txtNotificationBadge.setText(String.valueOf(alertCount));
            txtNotificationBadge.setVisibility(View.VISIBLE);
        } else {
            txtNotificationBadge.setVisibility(View.GONE);
        }

        // Revenue Forecast Bar Chart + Sparkline
        JSONArray labelsArr = data.optJSONArray("chartLabels");
        JSONArray valuesArr = data.optJSONArray("chartValues");
        List<String> labels = new ArrayList<>();
        List<Double> values = new ArrayList<>();
        List<Float> sparkPts = new ArrayList<>();
        if (labelsArr != null && valuesArr != null) {
            for (int i = 0; i < labelsArr.length(); i++) {
                labels.add(labelsArr.optString(i));
                double v = valuesArr.optDouble(i, 0);
                values.add(v);
                sparkPts.add((float) v);
            }
        }
        revenueChart.setData(labels, values);
        if (sparkPts.size() >= 2) {
            sparklineOrders.setPoints(sparkPts);
        } else {
            sparklineOrders.setPoints(Arrays.asList(2f, 4f, 3f, 6f, 5f, (float) Math.max(2, totalOrders)));
        }

        // Order & Occupancy Mix Card (Best Selling Items + Legend)
        bindOrderMixCard(data.optJSONArray("bestSellingItems"), occ, tblTotal);

        // Active Order Progress Card
        bindActiveOrderCard(data.optJSONArray("recentOrders"));

        // Recent Messages & Alerts
        renderMessagesAndAlerts(data.optJSONArray("inventoryAlerts"));
    }

    private void bindOrderMixCard(JSONArray bestArr, int occ, int tblTotal) {
        layoutMixLegend.removeAllViews();
        int[] palette = {
                Color.parseColor("#C88A4B"),
                Color.parseColor("#4E8D6A"),
                Color.parseColor("#D97724")
        };

        if (bestArr == null || bestArr.length() == 0) {
            float occShare = occ / (float) Math.max(1, tblTotal);
            gaugeOrderMix.setSegments(
                    new float[]{occShare, 1f - occShare},
                    new int[]{palette[0], Color.parseColor("#2E221D")},
                    String.format(Locale.US, "%.0f%%", occShare * 100f),
                    "OCCUPIED"
            );
            addLegendRow("Occupied Tables", occ + "/" + tblTotal, palette[0]);
            addLegendRow("Available Tables", (tblTotal - occ) + "/" + tblTotal, palette[1]);
            return;
        }

        int count = Math.min(3, bestArr.length());
        float totalQty = 0f;
        for (int i = 0; i < count; i++) {
            JSONObject b = bestArr.optJSONObject(i);
            if (b != null) totalQty += Math.max(1, b.optInt("quantity", 1));
        }

        float[] fracs = new float[count];
        String topName = "Top Item";
        for (int i = 0; i < count; i++) {
            JSONObject b = bestArr.optJSONObject(i);
            if (b == null) continue;
            int qty = Math.max(1, b.optInt("quantity", 1));
            fracs[i] = qty / Math.max(1f, totalQty);
            if (i == 0) topName = b.optString("name", "Top Item");
            addLegendRow(b.optString("name", "Item"), qty + " sold", palette[i]);
        }
        String topPct = String.format(Locale.US, "%.0f%%", fracs[0] * 100f);
        if (topName.length() > 10) topName = topName.substring(0, 10).toUpperCase(Locale.ROOT);
        gaugeOrderMix.setSegments(fracs, palette, topPct, topName.toUpperCase(Locale.ROOT));
    }

    private void addLegendRow(String label, String value, int dotColor) {
        float d = getResources().getDisplayMetrics().density;
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(0, (int) (3 * d), 0, (int) (3 * d));

        View dot = new View(this);
        GradientDrawable bg = new GradientDrawable();
        bg.setShape(GradientDrawable.OVAL);
        bg.setColor(dotColor);
        dot.setBackground(bg);
        LinearLayout.LayoutParams dLp = new LinearLayout.LayoutParams((int) (8 * d), (int) (8 * d));
        dLp.setMarginEnd((int) (8 * d));
        dot.setLayoutParams(dLp);

        TextView tvLbl = new TextView(this);
        tvLbl.setLayoutParams(new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
        tvLbl.setText(label);
        tvLbl.setTextColor(Color.parseColor("#E8DFD5"));
        tvLbl.setTextSize(11f);
        tvLbl.setMaxLines(1);

        TextView tvVal = new TextView(this);
        tvVal.setText(value);
        tvVal.setTextColor(Color.parseColor("#9E8E82"));
        tvVal.setTextSize(11f);
        tvVal.setFontFeatureSettings("tnum");

        row.addView(dot);
        row.addView(tvLbl);
        row.addView(tvVal);
        layoutMixLegend.addView(row);
    }

    private void bindActiveOrderCard(JSONArray ordersArr) {
        if (ordersArr == null || ordersArr.length() == 0) {
            txtActiveOrderTitle.setText("No Active Order");
            txtActiveOrderAmount.setText("Rs. 0");
            highlightOrderStage("");
            return;
        }
        JSONObject o = ordersArr.optJSONObject(0);
        if (o == null) return;
        int num = o.optInt("orderNumber", 0);
        String tbl = o.optString("tableName", "Walk-in");
        String status = o.optString("status", "Pending");
        double total = o.optDouble("total", 0);

        txtActiveOrderTitle.setText("Order #" + num + " · " + tbl);
        txtActiveOrderAmount.setText(String.format(Locale.US, "Rs. %.0f", total));
        highlightOrderStage(status);
    }

    private void highlightOrderStage(String status) {
        TextView[] pills = {pillOrderPending, pillOrderPreparing, pillOrderReady, pillOrderCompleted};
        String[] stages = {"Pending", "Preparing", "Ready", "Completed"};
        int[] colors = {
                Color.parseColor("#D97724"),
                Color.parseColor("#C88A4B"),
                Color.parseColor("#4E8D6A"),
                Color.parseColor("#4E8D6A")
        };
        for (int i = 0; i < pills.length; i++) {
            boolean active = stages[i].equalsIgnoreCase(status);
            pills[i].setBackgroundResource(R.drawable.bg_cafe_glass_pill);
            pills[i].setBackgroundTintList(active ? ColorStateList.valueOf(colors[i]) : null);
            pills[i].setTextColor(Color.parseColor(active ? "#0D0A09" : "#9E8E82"));
        }
    }

    private void renderMessagesAndAlerts(JSONArray invAlerts) {
        layoutRecentAlerts.removeAllViews();
        addAlertAvatarRow("KT", "Kitchen",
                lastPendingOrders > 0 ? lastPendingOrders + " orders awaiting prep" : "Queue running smoothly",
                Color.parseColor("#D97724"));

        String invMsg = lastLowStock > 0
                ? lastLowStock + " items below minimum stock"
                : "All stock levels healthy";
        if (invAlerts != null && invAlerts.length() > 0) {
            JSONObject first = invAlerts.optJSONObject(0);
            if (first != null) {
                invMsg = first.optString("name") + " low (" + first.optDouble("quantity", 0) + " " + first.optString("unit") + ")";
            }
        }
        addAlertAvatarRow("IN", "Inventory", invMsg,
                Color.parseColor(lastLowStock > 0 ? "#D97724" : "#4E8D6A"));

        addAlertAvatarRow("CV", "Camera Service", lastCameraStatusText, Color.parseColor("#C88A4B"));
    }

    private void addAlertAvatarRow(String initials, String title, String subtitle, int avatarColor) {
        float d = getResources().getDisplayMetrics().density;
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(0, (int) (5 * d), 0, (int) (5 * d));

        TextView avatar = new TextView(this);
        avatar.setText(initials);
        avatar.setTextColor(Color.parseColor("#0D0A09"));
        avatar.setTextSize(10f);
        avatar.setTypeface(null, android.graphics.Typeface.BOLD);
        avatar.setGravity(Gravity.CENTER);
        GradientDrawable bg = new GradientDrawable();
        bg.setShape(GradientDrawable.OVAL);
        bg.setColor(avatarColor);
        avatar.setBackground(bg);
        LinearLayout.LayoutParams aLp = new LinearLayout.LayoutParams((int) (28 * d), (int) (28 * d));
        aLp.setMarginEnd((int) (10 * d));
        avatar.setLayoutParams(aLp);

        LinearLayout textCol = new LinearLayout(this);
        textCol.setLayoutParams(new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
        textCol.setOrientation(LinearLayout.VERTICAL);

        TextView tvTitle = new TextView(this);
        tvTitle.setText(title);
        tvTitle.setTextColor(Color.parseColor("#E8DFD5"));
        tvTitle.setTextSize(12f);
        tvTitle.setTypeface(null, android.graphics.Typeface.BOLD);

        TextView tvSub = new TextView(this);
        tvSub.setText(subtitle);
        tvSub.setTextColor(Color.parseColor("#9E8E82"));
        tvSub.setTextSize(11f);
        tvSub.setMaxLines(1);

        textCol.addView(tvTitle);
        textCol.addView(tvSub);
        row.addView(avatar);
        row.addView(textCol);
        layoutRecentAlerts.addView(row);
    }

    private void bindInspectorPin(SpatialFloorMapView.ZonePin pin) {
        if (pin == null) return;
        txtInspectorTitle.setText(pin.title);
        txtInspectorMetrics.setText(pin.subtitle + " · " + pin.seats + " seats");
        txtInspectorStatusChip.setText(pin.status);
        boolean occ = "Occupied".equalsIgnoreCase(pin.status);
        txtInspectorStatusChip.setTextColor(Color.parseColor(occ ? "#D97724" : "#4E8D6A"));
        if (floorMapMotionHelper != null) {
            floorMapMotionHelper.focusOnPin(pin);
        }
    }

    private void showAlertsDialog() {
        String msg = "• Pending Orders: " + lastPendingOrders + "\n"
                + "• Low Stock Items: " + lastLowStock + "\n"
                + "• Pending Staff Approvals: " + lastPendingApprovals + "\n"
                + "• Camera Service: " + lastCameraStatusText;
        new AlertDialog.Builder(this)
                .setTitle("Cafe House Alerts")
                .setMessage(msg)
                .setPositiveButton("OK", null)
                .show();
    }

    @Override
    protected void onDestroy() {
        if (floorMapMotionHelper != null) {
            floorMapMotionHelper.release();
        }
        stopRealtimeListeners();
        super.onDestroy();
    }
}
