package com.example.cafemanagement;

import android.Manifest;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.ServiceConnection;
import android.content.pm.PackageManager;
import android.graphics.Color;
import android.os.Build;
import android.os.Bundle;
import android.os.IBinder;
import android.text.Editable;
import android.text.TextWatcher;
import android.view.View;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.ImageButton;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.Spinner;
import android.widget.TextView;
import android.widget.Toast;

import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.appcompat.app.AlertDialog;
import androidx.appcompat.app.AppCompatActivity;
import androidx.camera.view.PreviewView;
import androidx.core.content.ContextCompat;
import androidx.core.view.GravityCompat;
import androidx.drawerlayout.widget.DrawerLayout;

import com.example.cafemanagement.admin.AdminNavHelper;
import com.example.cafemanagement.api.ApiClient;
import com.example.cafemanagement.api.SessionManager;
import com.example.cafemanagement.vision.CameraVisionService;
import com.example.cafemanagement.vision.VisionOverlayView;
import com.google.android.material.button.MaterialButton;
import com.google.android.material.card.MaterialCardView;
import com.google.android.material.navigation.NavigationView;
import com.google.firebase.firestore.ListenerRegistration;

import org.json.JSONObject;

import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import java.util.Locale;
import java.util.TimeZone;

public class TableOccupancyDashboardActivity extends AppCompatActivity {

    private static final String[] FILTER_STATUSES = {
            "All", "Available", "Occupied", "Reserved", "Cleaning", "Unknown", "Offline"
    };

    private DrawerLayout drawerLayout;
    private ProgressBar progressBar;
    private LinearLayout layoutKpiGrid;
    private TextView txtCameraStatusPill;
    private TextView txtCameraTelemetry;
    private TextView txtFloorPlanHint;
    private FloorPlanView floorPlanView;
    private LinearLayout layoutFilters;
    private LinearLayout layoutTableCards;
    private TextView txtEmptyTables;
    private TextView txtDetectionHistory;

    // On-device CameraX + TFLite Vision HUD
    private FrameLayout layoutVisionPreviewContainer;
    private View cardVisionPreviewWrapper;
    private PreviewView previewVisionCamera;
    private VisionOverlayView visionOverlayView;
    private TextView txtVisionHud;
    private Spinner spinnerVisionTargetTable;
    private MaterialButton btnToggleVisionService;
    private CameraVisionService visionService;
    private boolean isVisionBound = false;
    private final List<String> spinnerTargetIds = new ArrayList<>();

    private final ActivityResultLauncher<String[]> permissionLauncher =
            registerForActivityResult(new ActivityResultContracts.RequestMultiplePermissions(), result -> {
                boolean camGranted = Boolean.TRUE.equals(result.get(Manifest.permission.CAMERA))
                        || ContextCompat.checkSelfPermission(this, Manifest.permission.CAMERA)
                        == PackageManager.PERMISSION_GRANTED;
                if (camGranted) {
                    startAndBindVisionService();
                } else {
                    Toast.makeText(this, "Camera permission is required for on-device vision.", Toast.LENGTH_LONG).show();
                }
            });

    private final ServiceConnection visionConnection = new ServiceConnection() {
        @Override
        public void onServiceConnected(ComponentName name, IBinder service) {
            CameraVisionService.VisionBinder binder = (CameraVisionService.VisionBinder) service;
            visionService = binder.getService();
            isVisionBound = true;
            visionService.setVisionListener(snapshot -> runOnUiThread(() -> renderVisionSnapshot(snapshot)));
            int pos = spinnerVisionTargetTable.getSelectedItemPosition();
            if (pos >= 0 && pos < spinnerTargetIds.size()) {
                visionService.setTargetTableId(spinnerTargetIds.get(pos));
            }
            if (visionService.isRunning()) {
                visionService.attachPreview(previewVisionCamera);
            }
            updateVisionToggleUi(visionService.isRunning());
        }

        @Override
        public void onServiceDisconnected(ComponentName name) {
            isVisionBound = false;
            visionService = null;
            updateVisionToggleUi(false);
        }
    };

    private final List<TableData.CafeTable> allTables = new ArrayList<>();
    private final List<VisionModels.CameraStatusInfo> cameraStatuses = new ArrayList<>();
    private final List<VisionModels.DetectionLog> detectionLogs = new ArrayList<>();

    private ListenerRegistration tablesListener;
    private ListenerRegistration camerasListener;
    private ListenerRegistration logsListener;

    private String selectedFilter = "All";
    private String searchQuery = "";
    private boolean isAdmin;
    private SimpleDateFormat timeFmt;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        ApiClient.init(this);
        SessionManager session = SessionManager.getInstance(this);
        if (!session.hasValidOrRefreshableSession()) {
            Intent intent = new Intent(this, LoginActivity.class);
            intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TASK);
            startActivity(intent);
            finish();
            return;
        }
        isAdmin = session.isAdmin();

        setContentView(R.layout.activity_table_occupancy_dashboard);
        getWindow().setStatusBarColor(Color.parseColor("#0D0A09"));

        timeFmt = new SimpleDateFormat("dd MMM, hh:mm:ss a", Locale.US);
        timeFmt.setTimeZone(TimeZone.getTimeZone("Asia/Karachi"));

        drawerLayout = findViewById(R.id.occupancyDrawerLayout);
        NavigationView navView = findViewById(R.id.occupancyNavView);
        progressBar = findViewById(R.id.progressOccupancyDash);
        layoutKpiGrid = findViewById(R.id.layoutOccupancyKpiGrid);
        txtCameraStatusPill = findViewById(R.id.txtCameraStatusPill);
        txtCameraTelemetry = findViewById(R.id.txtCameraTelemetry);
        txtFloorPlanHint = findViewById(R.id.txtFloorPlanHint);
        floorPlanView = findViewById(R.id.floorPlanView);
        layoutFilters = findViewById(R.id.layoutOccupancyFilters);
        layoutTableCards = findViewById(R.id.layoutOccupancyTableCards);
        txtEmptyTables = findViewById(R.id.txtEmptyOccupancyTables);
        txtDetectionHistory = findViewById(R.id.txtDetectionHistory);

        layoutVisionPreviewContainer = findViewById(R.id.layoutVisionPreviewContainer);
        cardVisionPreviewWrapper = findViewById(R.id.cardVisionPreviewWrapper);
        previewVisionCamera = findViewById(R.id.previewVisionCamera);
        visionOverlayView = findViewById(R.id.visionOverlayView);
        txtVisionHud = findViewById(R.id.txtVisionHud);
        spinnerVisionTargetTable = findViewById(R.id.spinnerVisionTargetTable);
        btnToggleVisionService = findViewById(R.id.btnToggleVisionService);
        btnToggleVisionService.setOnClickListener(v -> toggleVisionService());
        setupVisionTargetSpinner();

        ImageButton btnNav = findViewById(R.id.btnOccBackOrMenu);
        if (isAdmin) {
            btnNav.setImageResource(R.drawable.ic_menu_hamburger);
            AdminNavHelper.setupDrawer(this, drawerLayout, navView, R.id.nav_admin_smart_tables);
            btnNav.setOnClickListener(v -> drawerLayout.openDrawer(GravityCompat.START));
        } else {
            drawerLayout.setDrawerLockMode(DrawerLayout.LOCK_MODE_LOCKED_CLOSED);
            btnNav.setOnClickListener(v -> finish());
        }

        findViewById(R.id.btnRefreshOccupancy).setOnClickListener(v -> manualRefresh());

        EditText edtSearch = findViewById(R.id.edtSearchOccupancyTable);
        edtSearch.addTextChangedListener(new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int start, int count, int after) {}
            @Override public void onTextChanged(CharSequence s, int start, int before, int count) {
                searchQuery = s != null ? s.toString().trim().toLowerCase(Locale.ROOT) : "";
                renderTables();
            }
            @Override public void afterTextChanged(Editable s) {}
        });

        floorPlanView.setOnTableTapListener(this::showTableDetailsDialog);
        renderFilterChips();
        startRealtimeListeners();
    }

    private void startRealtimeListeners() {
        stopRealtimeListeners();
        progressBar.setVisibility(View.VISIBLE);

        tablesListener = ApiClient.listenTables(new ApiClient.Callback<List<TableData.CafeTable>>() {
            @Override
            public void onSuccess(List<TableData.CafeTable> result) {
                if (isFinishing() || isDestroyed()) return;
                progressBar.setVisibility(View.GONE);
                allTables.clear();
                allTables.addAll(result);
                refreshVisionTargetSpinner();
                renderOverviewAndFloorPlan();
                renderTables();
            }

            @Override
            public void onError(String message) {
                if (isFinishing() || isDestroyed()) return;
                progressBar.setVisibility(View.GONE);
                Toast.makeText(TableOccupancyDashboardActivity.this, message, Toast.LENGTH_SHORT).show();
            }
        });

        camerasListener = ApiClient.listenCameraStatus(new ApiClient.Callback<List<VisionModels.CameraStatusInfo>>() {
            @Override
            public void onSuccess(List<VisionModels.CameraStatusInfo> result) {
                if (isFinishing() || isDestroyed()) return;
                cameraStatuses.clear();
                cameraStatuses.addAll(result);
                renderOverviewAndFloorPlan();
                renderCameraTelemetry();
            }

            @Override
            public void onError(String message) {
                if (isFinishing() || isDestroyed()) return;
                txtCameraTelemetry.setText("Camera telemetry error: " + message);
            }
        });

        logsListener = ApiClient.listenDetectionLogs(new ApiClient.Callback<List<VisionModels.DetectionLog>>() {
            @Override
            public void onSuccess(List<VisionModels.DetectionLog> result) {
                if (isFinishing() || isDestroyed()) return;
                detectionLogs.clear();
                detectionLogs.addAll(result);
                renderDetectionHistory();
            }

            @Override
            public void onError(String message) {
                if (isFinishing() || isDestroyed()) return;
                txtDetectionHistory.setText("History unavailable: " + message);
            }
        });
    }

    private void manualRefresh() {
        progressBar.setVisibility(View.VISIBLE);
        ApiClient.syncTables(new ApiClient.Callback<List<TableData.CafeTable>>() {
            @Override
            public void onSuccess(List<TableData.CafeTable> result) {
                if (isFinishing() || isDestroyed()) return;
                progressBar.setVisibility(View.GONE);
                allTables.clear();
                allTables.addAll(result);
                refreshVisionTargetSpinner();
                renderOverviewAndFloorPlan();
                renderTables();
            }

            @Override
            public void onError(String message) {
                if (isFinishing() || isDestroyed()) return;
                progressBar.setVisibility(View.GONE);
                Toast.makeText(TableOccupancyDashboardActivity.this, message, Toast.LENGTH_SHORT).show();
            }
        });
    }

    private void renderOverviewAndFloorPlan() {
        int total = allTables.size();
        int available = 0, occupied = 0, reserved = 0, cleaning = 0, unknown = 0, offline = 0;
        boolean hasConfiguredZones = false;

        for (TableData.CafeTable t : allTables) {
            if (t.zoneId != null && !t.zoneId.isEmpty()) {
                hasConfiguredZones = true;
            }
            String st = t.status != null ? t.status.trim() : "Unknown";
            switch (st) {
                case "Available": available++; break;
                case "Occupied": occupied++; break;
                case "Reserved": reserved++; break;
                case "Cleaning": cleaning++; break;
                case "Offline": offline++; break;
                default: unknown++; break;
            }
        }

        int monitored = Math.max(0, total - offline - unknown);
        double pct = monitored > 0 ? (occupied * 100.0) / monitored : 0.0;
        int activeCams = 0;
        for (VisionModels.CameraStatusInfo c : cameraStatuses) {
            if (c.online) activeCams++;
        }

        renderKpiGrid(
                new String[]{"Total", "Occupancy", "Cameras", "Available"},
                new String[]{String.valueOf(total), String.format(Locale.US, "%.0f%%", pct), String.valueOf(activeCams), String.valueOf(available)},
                new int[]{Color.parseColor("#E8DFD5"), Color.parseColor("#C88A4B"), Color.parseColor("#E8DFD5"), Color.parseColor("#4E8D6A")},
                new String[]{"Occupied", "Reserved", "Cleaning", "Unknown/Off"},
                new String[]{String.valueOf(occupied), String.valueOf(reserved), String.valueOf(cleaning), String.valueOf(unknown + offline)},
                new int[]{Color.parseColor("#C94A4A"), Color.parseColor("#1565C0"), Color.parseColor("#D97724"), Color.parseColor("#757575")}
        );

        txtFloorPlanHint.setText(hasConfiguredZones
                ? "Zone-synced layout (tap any table for details & controls)"
                : "Default Grid — calibrate ROIs in app/src/main/assets/camera_config.json");
        floorPlanView.setTables(allTables);
    }

    private void renderKpiGrid(
            String[] labels1, String[] vals1, int[] colors1,
            String[] labels2, String[] vals2, int[] colors2
    ) {
        layoutKpiGrid.removeAllViews();
        layoutKpiGrid.addView(buildKpiRow(labels1, vals1, colors1, 0));
        layoutKpiGrid.addView(buildKpiRow(labels2, vals2, colors2, 8));
    }

    private LinearLayout buildKpiRow(String[] labels, String[] vals, int[] colors, int topMarginDp) {
        float d = getResources().getDisplayMetrics().density;
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        LinearLayout.LayoutParams rLp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        rLp.topMargin = (int) (topMarginDp * d);
        row.setLayoutParams(rLp);

        for (int i = 0; i < labels.length; i++) {
            MaterialCardView tile = new MaterialCardView(this);
            LinearLayout.LayoutParams tLp = new LinearLayout.LayoutParams(
                    0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f);
            if (i < labels.length - 1) tLp.setMarginEnd((int) (6 * d));
            tile.setLayoutParams(tLp);
            tile.setCardBackgroundColor(Color.parseColor("#241B17"));
            tile.setRadius(12 * d);
            tile.setCardElevation(0f);
            tile.setStrokeColor(Color.parseColor("#3A2B24"));
            tile.setStrokeWidth((int) (1 * d));

            LinearLayout inner = new LinearLayout(this);
            inner.setOrientation(LinearLayout.VERTICAL);
            int p = (int) (8 * d);
            inner.setPadding(p, p, p, p);

            TextView tvVal = new TextView(this);
            tvVal.setText(vals[i]);
            tvVal.setTextSize(16f);
            tvVal.setTypeface(null, android.graphics.Typeface.BOLD);
            tvVal.setTextColor(colors[i]);
            tvVal.setFontFeatureSettings("tnum");
            tvVal.setMaxLines(1);

            TextView tvLbl = new TextView(this);
            tvLbl.setText(labels[i]);
            tvLbl.setTextSize(10.5f);
            tvLbl.setTextColor(Color.parseColor("#9E8E82"));
            tvLbl.setMaxLines(1);

            inner.addView(tvVal);
            inner.addView(tvLbl);
            tile.addView(inner);
            row.addView(tile);
        }
        return row;
    }

    private void renderCameraTelemetry() {
        if (visionService != null && visionService.isRunning() && visionService.getLatestSnapshot() != null) {
            renderVisionSnapshot(visionService.getLatestSnapshot());
            return;
        }
        if (cameraStatuses.isEmpty()) {
            txtCameraStatusPill.setText("OFFLINE");
            txtCameraStatusPill.setTextColor(Color.parseColor("#C94A4A"));
            txtCameraTelemetry.setText("No active camera stream connected. Waiting for sensor heartbeat.");
            return;
        }
        VisionModels.CameraStatusInfo primary = cameraStatuses.get(0);
        txtCameraStatusPill.setText(primary.status);
        txtCameraStatusPill.setTextColor(primary.online ? Color.parseColor("#4E8D6A") : Color.parseColor("#C94A4A"));
        com.airbnb.lottie.LottieAnimationView scanRing = findViewById(R.id.lottieCameraScanRing);
        if (primary.online) {
            com.example.cafemanagement.motion.LottieHookHelper.bindOptionalAsset(
                    scanRing, null, "camera_scan_ring.json", 0);
        } else if (scanRing != null) {
            scanRing.cancelAnimation();
            scanRing.setVisibility(View.GONE);
        }

        StringBuilder sb = new StringBuilder();
        for (VisionModels.CameraStatusInfo c : cameraStatuses) {
            String lastFrame = c.lastFrameAtMs > 0 ? timeFmt.format(new Date(c.lastFrameAtMs)) : "Never";
            sb.append(c.label).append(" (").append(c.cameraId).append(")\n")
              .append("Status: ").append(c.status)
              .append(" | Model: ").append(c.modelStatus)
              .append(" | FPS: ").append(String.format(Locale.US, "%.1f", c.inferenceFps)).append("\n")
              .append("Resolution: ").append(c.width).append("x").append(c.height)
              .append(" | Last Frame: ").append(lastFrame);
            if (c.lastError != null && !c.lastError.isEmpty()) {
                sb.append("\nError: ").append(c.lastError);
            }
            sb.append("\n\n");
        }
        txtCameraTelemetry.setText(sb.toString().trim());
    }

    private void renderFilterChips() {
        layoutFilters.removeAllViews();
        float d = getResources().getDisplayMetrics().density;
        for (String status : FILTER_STATUSES) {
            MaterialButton chip = new MaterialButton(this, null, com.google.android.material.R.attr.materialButtonOutlinedStyle);
            chip.setText(status);
            chip.setAllCaps(false);
            chip.setTextSize(12f);
            chip.setCornerRadius((int) (18 * d));
            chip.setInsetTop(0);
            chip.setInsetBottom(0);
            boolean active = status.equals(selectedFilter);
            chip.setBackgroundColor(Color.parseColor(active ? "#C88A4B" : "#1B1411"));
            chip.setTextColor(Color.parseColor(active ? "#0D0A09" : "#F5EFE8"));
            chip.setStrokeColor(android.content.res.ColorStateList.valueOf(Color.parseColor("#3A2B24")));
            chip.setStrokeWidth((int) (1 * d));

            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.WRAP_CONTENT, (int) (36 * d));
            lp.setMarginEnd((int) (6 * d));
            chip.setLayoutParams(lp);
            chip.setOnClickListener(v -> {
                selectedFilter = status;
                renderFilterChips();
                renderTables();
            });
            layoutFilters.addView(chip);
        }
    }

    private void renderTables() {
        layoutTableCards.removeAllViews();
        float d = getResources().getDisplayMetrics().density;
        int shown = 0;

        for (TableData.CafeTable t : allTables) {
            String st = t.status != null ? t.status.trim() : "Unknown";
            if (!"All".equals(selectedFilter) && !selectedFilter.equalsIgnoreCase(st)) continue;
            if (!searchQuery.isEmpty()) {
                boolean match = (t.name != null && t.name.toLowerCase(Locale.ROOT).contains(searchQuery))
                        || (t.location != null && t.location.toLowerCase(Locale.ROOT).contains(searchQuery))
                        || (t.zoneId != null && t.zoneId.toLowerCase(Locale.ROOT).contains(searchQuery));
                if (!match) continue;
            }
            shown++;

            MaterialCardView card = new MaterialCardView(this);
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
            lp.bottomMargin = (int) (10 * d);
            card.setLayoutParams(lp);
            card.setCardBackgroundColor(Color.parseColor("#1B1411"));
            card.setRadius(14 * d);
            card.setCardElevation(0f);
            card.setStrokeColor(Color.parseColor("#3A2B24"));
            card.setStrokeWidth((int) (1 * d));

            LinearLayout body = new LinearLayout(this);
            body.setOrientation(LinearLayout.VERTICAL);
            int p = (int) (14 * d);
            body.setPadding(p, p, p, p);

            LinearLayout top = new LinearLayout(this);
            top.setOrientation(LinearLayout.HORIZONTAL);
            TextView txtName = new TextView(this);
            txtName.setText(t.name + "  (" + t.seats + " seats • " + t.location + ")");
            txtName.setTextSize(15f);
            txtName.setTypeface(null, android.graphics.Typeface.BOLD);
            txtName.setTextColor(Color.parseColor("#E8DFD5"));
            txtName.setLayoutParams(new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));

            TextView txtBadge = new TextView(this);
            txtBadge.setText(st + (t.manualOverride ? " (Override)" : ""));
            txtBadge.setTextSize(12f);
            txtBadge.setTypeface(null, android.graphics.Typeface.BOLD);
            txtBadge.setTextColor(statusColor(st));

            top.addView(txtName);
            top.addView(txtBadge);

            String duration = "-";
            if ("Occupied".equalsIgnoreCase(st) && t.occupancyStartedAt > 0) {
                long mins = Math.max(0, (System.currentTimeMillis() - t.occupancyStartedAt) / 60000L);
                duration = mins + " min";
            }
            String lastUpd = t.lastOccupancyUpdate > 0 ? timeFmt.format(new Date(t.lastOccupancyUpdate)) : "N/A";
            StringBuilder meta = new StringBuilder();
            meta.append("People: ").append(t.detectedPeopleCount)
                .append("  •  Duration: ").append(duration)
                .append("  •  Source: ").append(t.occupancySource);
            if (t.detectionConfidence > 0) {
                meta.append(String.format(Locale.US, "  •  Conf: %.0f%%", t.detectionConfidence * 100.0));
            }
            meta.append("\nCamera: ").append(t.cameraId.isEmpty() ? t.cameraStatus : t.cameraId + " (" + t.cameraStatus + ")")
                .append("  •  Updated: ").append(lastUpd);

            TextView txtMeta = new TextView(this);
            txtMeta.setText(meta.toString());
            txtMeta.setTextSize(12f);
            txtMeta.setTextColor(Color.parseColor("#9E8E82"));
            txtMeta.setPadding(0, (int) (6 * d), 0, 0);

            body.addView(top);
            body.addView(txtMeta);
            card.addView(body);
            card.setOnClickListener(v -> showTableDetailsDialog(t));
            layoutTableCards.addView(card);
        }

        txtEmptyTables.setVisibility(shown == 0 ? View.VISIBLE : View.GONE);
    }

    private void renderDetectionHistory() {
        if (detectionLogs.isEmpty()) {
            txtDetectionHistory.setText("No status transitions recorded yet.");
            return;
        }
        StringBuilder sb = new StringBuilder();
        int limit = Math.min(15, detectionLogs.size());
        for (int i = 0; i < limit; i++) {
            VisionModels.DetectionLog l = detectionLogs.get(i);
            String tStr = l.timestampMs > 0 ? timeFmt.format(new Date(l.timestampMs)) : "-";
            sb.append("• ").append(l.tableName.isEmpty() ? l.tableId : l.tableName)
              .append(": ").append(l.previousStatus).append(" → ").append(l.newStatus)
              .append(" (").append(l.detectedPeopleCount).append(" ppl, ").append(l.detectionSource)
              .append(") • ").append(tStr).append("\n");
        }
        txtDetectionHistory.setText(sb.toString().trim());
    }

    private void showTableDetailsDialog(TableData.CafeTable t) {
        LinearLayout form = CafeDialogHelper.createFormContainer(this);
        String started = t.occupancyStartedAt > 0 ? timeFmt.format(new Date(t.occupancyStartedAt)) : "N/A";
        String updated = t.lastOccupancyUpdate > 0 ? timeFmt.format(new Date(t.lastOccupancyUpdate)) : "N/A";
        String details = "Status: " + t.status
                + "\nCapacity: " + t.seats + " seats (" + t.location + ")"
                + "\nZone ID: " + (t.zoneId.isEmpty() ? "Unconfigured" : t.zoneId)
                + "\nCamera: " + (t.cameraId.isEmpty() ? "Default" : t.cameraId) + " [" + t.cameraStatus + "]"
                + "\nDetected People: " + t.detectedPeopleCount
                + "\nOccupancy Started: " + started
                + "\nLast Change: " + updated
                + "\nManual Override Active: " + (t.manualOverride ? "Yes" : "No");

        TextView tv = new TextView(this);
        tv.setText(details);
        tv.setTextColor(Color.parseColor("#E8DFD5"));
        tv.setTextSize(13f);
        form.addView(tv);

        String[] allowedStatuses = isAdmin
                ? new String[]{"Available", "Occupied", "Reserved", "Cleaning"}
                : new String[]{"Available", "Occupied", "Cleaning"};
        Spinner spStatus = CafeDialogHelper.addSpinner(
                this, form, isAdmin ? "MANUAL OVERRIDE STATUS" : "CORRECT TABLE STATUS", allowedStatuses, t.status);

        AlertDialog.Builder b = new AlertDialog.Builder(this)
                .setTitle(t.name)
                .setView(form)
                .setNegativeButton("Close", null)
                .setPositiveButton(isAdmin ? "Lock Override" : "Update Status", (d, w) -> {
                    String nextStatus = spStatus.getSelectedItem().toString();
                    ApiClient.setManualTableOverride(
                            t.id, t.name, t.status, nextStatus, isAdmin,
                            new ApiClient.Callback<JSONObject>() {
                                @Override
                                public void onSuccess(JSONObject result) {
                                    Toast.makeText(TableOccupancyDashboardActivity.this,
                                            "Table updated to " + nextStatus, Toast.LENGTH_SHORT).show();
                                }

                                @Override
                                public void onError(String message) {
                                    Toast.makeText(TableOccupancyDashboardActivity.this, message, Toast.LENGTH_SHORT).show();
                                }
                            });
                });

        if (isAdmin && t.manualOverride) {
            b.setNeutralButton("Clear Override", (d, w) -> ApiClient.setManualTableOverride(
                    t.id, t.name, t.status, "Available", false,
                    new ApiClient.Callback<JSONObject>() {
                        @Override
                        public void onSuccess(JSONObject result) {
                            Toast.makeText(TableOccupancyDashboardActivity.this,
                                    "Manual override cleared.", Toast.LENGTH_SHORT).show();
                        }

                        @Override
                        public void onError(String message) {
                            Toast.makeText(TableOccupancyDashboardActivity.this, message, Toast.LENGTH_SHORT).show();
                        }
                    }));
        }

        CafeDialogHelper.showStyled(b.create());
    }

    private int statusColor(String st) {
        switch (st) {
            case "Available": return Color.parseColor("#4E8D6A");
            case "Occupied": return Color.parseColor("#C94A4A");
            case "Reserved": return Color.parseColor("#1565C0");
            case "Cleaning": return Color.parseColor("#D97724");
            case "Offline": return Color.parseColor("#424242");
            default: return Color.parseColor("#757575");
        }
    }

    private void stopRealtimeListeners() {
        if (tablesListener != null) { tablesListener.remove(); tablesListener = null; }
        if (camerasListener != null) { camerasListener.remove(); camerasListener = null; }
        if (logsListener != null) { logsListener.remove(); logsListener = null; }
    }

    @Override
    protected void onStart() {
        super.onStart();
        Intent bindIntent = new Intent(this, CameraVisionService.class);
        bindService(bindIntent, visionConnection, Context.BIND_AUTO_CREATE);
    }

    @Override
    protected void onStop() {
        if (isVisionBound && visionService != null) {
            visionService.detachPreview();
            visionService.setVisionListener(null);
            unbindService(visionConnection);
            isVisionBound = false;
        }
        super.onStop();
    }

    private void setupVisionTargetSpinner() {
        spinnerVisionTargetTable.setOnItemSelectedListener(new android.widget.AdapterView.OnItemSelectedListener() {
            @Override
            public void onItemSelected(android.widget.AdapterView<?> parent, View view, int position, long id) {
                if (position >= 0 && position < spinnerTargetIds.size() && visionService != null) {
                    visionService.setTargetTableId(spinnerTargetIds.get(position));
                }
            }

            @Override
            public void onNothingSelected(android.widget.AdapterView<?> parent) {}
        });
        refreshVisionTargetSpinner();
    }

    private void refreshVisionTargetSpinner() {
        List<String> labels = new ArrayList<>();
        spinnerTargetIds.clear();

        List<TableData.CafeTable> sorted = new ArrayList<>(allTables);
        java.util.Collections.sort(sorted, (a, b) -> {
            String na = a.name != null ? a.name : "";
            String nb = b.name != null ? b.name : "";
            return na.compareToIgnoreCase(nb);
        });

        for (TableData.CafeTable t : sorted) {
            if (t.id == null || t.id.isEmpty()) continue;
            String lbl = (t.name != null && !t.name.trim().isEmpty()) ? t.name : t.id;
            labels.add(lbl + " (Single)");
            spinnerTargetIds.add(t.id);
        }
        if (sorted.size() > 1) {
            labels.add("All Tables (" + sorted.size() + " Grid)");
            spinnerTargetIds.add("ALL");
        }
        if (labels.isEmpty()) {
            labels.add("No tables in Firestore");
        }

        android.widget.ArrayAdapter<String> adapter = new android.widget.ArrayAdapter<>(
                this, R.layout.item_cafe_spinner, labels);
        adapter.setDropDownViewResource(R.layout.item_cafe_spinner_dropdown);
        String currentTarget = visionService != null ? visionService.getTargetTableId() : null;
        spinnerVisionTargetTable.setAdapter(adapter);
        if (currentTarget != null) {
            int idx = spinnerTargetIds.indexOf(currentTarget);
            if (idx >= 0) {
                spinnerVisionTargetTable.setSelection(idx, false);
            }
        }
    }

    private void toggleVisionService() {
        if (visionService != null && visionService.isRunning()) {
            visionService.setVisionListener(null);
            visionService.stopVision();
            if (isVisionBound) {
                try {
                    unbindService(visionConnection);
                } catch (IllegalArgumentException ignored) {}
                isVisionBound = false;
            }
            visionService = null;
            visionOverlayView.updateResults(null);
            updateVisionToggleUi(false);
            txtCameraStatusPill.setText("OFFLINE");
            txtCameraStatusPill.setTextColor(Color.parseColor("#C94A4A"));
            txtCameraTelemetry.setText("On-device YOLOv8 Camera Vision stopped. Tap Start to resume.");
            return;
        }

        List<String> needed = new ArrayList<>();
        if (ContextCompat.checkSelfPermission(this, Manifest.permission.CAMERA)
                != PackageManager.PERMISSION_GRANTED) {
            needed.add(Manifest.permission.CAMERA);
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU
                && ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS)
                != PackageManager.PERMISSION_GRANTED) {
            needed.add(Manifest.permission.POST_NOTIFICATIONS);
        }
        if (!needed.isEmpty()) {
            permissionLauncher.launch(needed.toArray(new String[0]));
        } else {
            startAndBindVisionService();
        }
    }

    private void startAndBindVisionService() {
        Intent startIntent = new Intent(this, CameraVisionService.class);
        startIntent.setAction(CameraVisionService.ACTION_START);
        ContextCompat.startForegroundService(this, startIntent);
        if (!isVisionBound) {
            bindService(startIntent, visionConnection, Context.BIND_AUTO_CREATE);
        } else if (visionService != null) {
            visionService.attachPreview(previewVisionCamera);
        }
        updateVisionToggleUi(true);
    }

    private void updateVisionToggleUi(boolean running) {
        if (cardVisionPreviewWrapper != null) {
            cardVisionPreviewWrapper.setVisibility(running ? View.VISIBLE : View.GONE);
        }
        layoutVisionPreviewContainer.setVisibility(running ? View.VISIBLE : View.GONE);
        btnToggleVisionService.setText(running ? "Stop On-Device Vision" : "Start On-Device Vision");
        btnToggleVisionService.setBackgroundTintList(android.content.res.ColorStateList.valueOf(
                Color.parseColor(running ? "#C94A4A" : "#C88A4B")));
        btnToggleVisionService.setTextColor(Color.parseColor(running ? "#E8DFD5" : "#0D0A09"));
    }

    private void renderVisionSnapshot(CameraVisionService.VisionSnapshot snap) {
        if (snap == null || isFinishing() || isDestroyed()) return;
        boolean running = visionService != null && visionService.isRunning();
        updateVisionToggleUi(running);
        if (!running) return;

        boolean online = "ONLINE".equals(snap.cameraStatus);
        txtCameraStatusPill.setText(snap.cameraStatus);
        txtCameraStatusPill.setTextColor(Color.parseColor(online ? "#4E8D6A" : "#C94A4A"));
        txtCameraStatusPill.setBackgroundTintList(android.content.res.ColorStateList.valueOf(
                Color.parseColor(online ? "#18281F" : "#2D1616")));

        StringBuilder hud = new StringBuilder();
        hud.append(String.format(Locale.US,
                "FPS: %.1f | People: %d | Tables: %d | Occ: %d | Avail: %d",
                snap.fps, snap.totalPeople, snap.totalTables, snap.occupiedTables, snap.availableTables));
        if (snap.lastResult != null && !snap.lastResult.detectedItems.isEmpty()) {
            hud.append(" | Items: ").append(snap.lastResult.detectedItems);
        }
        txtVisionHud.setText(hud.toString());

        String statusLine = String.format(Locale.US,
                "Camera: %s | Model: %s\nFPS: %.1f | People: %d | Occupied: %d/%d",
                snap.cameraStatus, snap.modelStatus, snap.fps,
                snap.totalPeople, snap.occupiedTables, snap.totalTables);
        if (snap.lastError != null && !snap.lastError.isEmpty()) {
            statusLine += "\n" + snap.lastError;
        }
        txtCameraTelemetry.setText(statusLine);
        visionOverlayView.updateResults(snap.lastResult);
    }

    @Override
    protected void onDestroy() {
        if (visionService != null) {
            visionService.setVisionListener(null);
            visionService.detachPreview();
        }
        if (isVisionBound) {
            try {
                unbindService(visionConnection);
            } catch (IllegalArgumentException ignored) {}
            isVisionBound = false;
        }
        stopRealtimeListeners();
        super.onDestroy();
    }
}
