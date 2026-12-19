package com.example.cafemanagement.admin;

import android.content.res.ColorStateList;
import android.graphics.Color;
import android.os.Bundle;
import android.text.InputType;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.appcompat.app.AlertDialog;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.view.GravityCompat;
import androidx.drawerlayout.widget.DrawerLayout;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.example.cafemanagement.R;
import com.example.cafemanagement.api.ApiClient;
import com.google.android.material.navigation.NavigationView;

import org.json.JSONObject;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

public class AdminShortageReportsActivity extends AppCompatActivity {

    private DrawerLayout drawerLayout;
    private ProgressBar progressBar;
    private TextView txtEmpty;

    private TextView chipAll;
    private TextView chipPending;
    private TextView chipResolved;

    private final List<AdminModels.ShortageReport> allReports = new ArrayList<>();
    private final List<AdminModels.ShortageReport> visibleReports = new ArrayList<>();
    private ShortageAdapter adapter;
    private String statusFilter = "all";

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        if (!AdminNavHelper.ensureAdminOrRedirect(this)) return;

        setContentView(R.layout.activity_admin_shortage_reports);
        getWindow().setStatusBarColor(Color.parseColor("#35180D"));

        drawerLayout = findViewById(R.id.adminDrawerLayout);
        progressBar = findViewById(R.id.progressShortages);
        txtEmpty = findViewById(R.id.txtEmptyShortages);
        chipAll = findViewById(R.id.chipShortageAll);
        chipPending = findViewById(R.id.chipShortagePending);
        chipResolved = findViewById(R.id.chipShortageResolved);

        NavigationView navView = findViewById(R.id.adminNavigationView);
        AdminNavHelper.setupDrawer(this, drawerLayout, navView, R.id.nav_admin_shortages);

        findViewById(R.id.btnShortageMenu).setOnClickListener(v ->
                drawerLayout.openDrawer(GravityCompat.START));
        findViewById(R.id.btnAddShortage).setOnClickListener(v -> showCreateReportDialog());

        RecyclerView rv = findViewById(R.id.recyclerShortageReports);
        rv.setLayoutManager(new LinearLayoutManager(this));
        adapter = new ShortageAdapter();
        rv.setAdapter(adapter);

        chipAll.setOnClickListener(v -> setFilter("all"));
        chipPending.setOnClickListener(v -> setFilter("pending"));
        chipResolved.setOnClickListener(v -> setFilter("resolved"));

        loadReports();
    }

    private void setFilter(String filter) {
        statusFilter = filter;
        styleChip(chipAll, "all".equals(filter));
        styleChip(chipPending, "pending".equals(filter));
        styleChip(chipResolved, "resolved".equals(filter));
        applyFilter();
    }

    private void styleChip(TextView chip, boolean selected) {
        if (selected) {
            chip.setBackgroundResource(R.drawable.bg_order_dark_button);
            chip.setTextColor(Color.parseColor("#FFF1DE"));
        } else {
            chip.setBackgroundResource(R.drawable.bg_order_filter);
            chip.setTextColor(Color.parseColor("#35180D"));
        }
    }

    private void loadReports() {
        progressBar.setVisibility(View.VISIBLE);
        ApiClient.fetchShortageReports(new ApiClient.Callback<List<AdminModels.ShortageReport>>() {
            @Override
            public void onSuccess(List<AdminModels.ShortageReport> result) {
                if (isFinishing() || isDestroyed()) return;
                progressBar.setVisibility(View.GONE);
                allReports.clear();
                allReports.addAll(result);
                applyFilter();
            }

            @Override
            public void onError(String message) {
                if (isFinishing() || isDestroyed()) return;
                progressBar.setVisibility(View.GONE);
                Toast.makeText(AdminShortageReportsActivity.this, message, Toast.LENGTH_SHORT).show();
            }
        });
    }

    private void applyFilter() {
        visibleReports.clear();
        for (AdminModels.ShortageReport r : allReports) {
            if ("pending".equals(statusFilter) && !"Pending".equalsIgnoreCase(r.status)) continue;
            if ("resolved".equals(statusFilter) && !"Resolved".equalsIgnoreCase(r.status)) continue;
            visibleReports.add(r);
        }
        adapter.notifyDataSetChanged();
        txtEmpty.setVisibility(visibleReports.isEmpty() ? View.VISIBLE : View.GONE);
    }

    private void showCreateReportDialog() {
        LinearLayout layout = new LinearLayout(this);
        layout.setOrientation(LinearLayout.VERTICAL);
        int pad = (int) (20 * getResources().getDisplayMetrics().density);
        layout.setPadding(pad, pad / 2, pad, 0);

        EditText edtItem = new EditText(this);
        edtItem.setHint("Inventory Item Name");
        EditText edtCurrent = new EditText(this);
        edtCurrent.setHint("Current Quantity");
        edtCurrent.setInputType(InputType.TYPE_CLASS_NUMBER | InputType.TYPE_NUMBER_FLAG_DECIMAL);
        EditText edtUnit = new EditText(this);
        edtUnit.setHint("Unit (kg, litres, pieces...)");
        EditText edtReq = new EditText(this);
        edtReq.setHint("Requested Restock Quantity");
        edtReq.setInputType(InputType.TYPE_CLASS_NUMBER | InputType.TYPE_NUMBER_FLAG_DECIMAL);
        EditText edtNotes = new EditText(this);
        edtNotes.setHint("Notes (optional)");

        layout.addView(edtItem);
        layout.addView(edtCurrent);
        layout.addView(edtUnit);
        layout.addView(edtReq);
        layout.addView(edtNotes);

        new AlertDialog.Builder(this)
                .setTitle("Create Shortage Report")
                .setView(layout)
                .setNegativeButton("Cancel", null)
                .setPositiveButton("Submit", (d, w) -> {
                    String item = edtItem.getText().toString().trim();
                    if (item.isEmpty()) {
                        Toast.makeText(this, "Enter item name", Toast.LENGTH_SHORT).show();
                        return;
                    }
                    double cur = parseDouble(edtCurrent.getText().toString());
                    double req = parseDouble(edtReq.getText().toString());
                    String unit = edtUnit.getText().toString().trim();
                    if (unit.isEmpty()) unit = "pieces";

                    progressBar.setVisibility(View.VISIBLE);
                    ApiClient.createShortageReport(item, cur, unit, req, edtNotes.getText().toString().trim(),
                            new ApiClient.Callback<AdminModels.ShortageReport>() {
                                @Override
                                public void onSuccess(AdminModels.ShortageReport result) {
                                    if (isFinishing() || isDestroyed()) return;
                                    progressBar.setVisibility(View.GONE);
                                    Toast.makeText(AdminShortageReportsActivity.this,
                                            "Shortage report created.", Toast.LENGTH_SHORT).show();
                                    loadReports();
                                }

                                @Override
                                public void onError(String message) {
                                    if (isFinishing() || isDestroyed()) return;
                                    progressBar.setVisibility(View.GONE);
                                    Toast.makeText(AdminShortageReportsActivity.this, message, Toast.LENGTH_SHORT).show();
                                }
                            });
                })
                .show();
    }

    private void confirmResolve(AdminModels.ShortageReport r) {
        EditText edtRes = new EditText(this);
        edtRes.setHint("Resolution notes (e.g. Restocked 10 kg)");
        new AlertDialog.Builder(this)
                .setTitle("Resolve Shortage Report")
                .setMessage("Mark '" + r.itemName + "' shortage as resolved?")
                .setView(edtRes)
                .setNegativeButton("Cancel", null)
                .setPositiveButton("Resolve", (d, w) -> {
                    progressBar.setVisibility(View.VISIBLE);
                    ApiClient.resolveShortageReport(r.id, edtRes.getText().toString().trim(),
                            new ApiClient.Callback<JSONObject>() {
                                @Override
                                public void onSuccess(JSONObject result) {
                                    if (isFinishing() || isDestroyed()) return;
                                    progressBar.setVisibility(View.GONE);
                                    Toast.makeText(AdminShortageReportsActivity.this,
                                            "Shortage report resolved.", Toast.LENGTH_SHORT).show();
                                    loadReports();
                                }

                                @Override
                                public void onError(String message) {
                                    if (isFinishing() || isDestroyed()) return;
                                    progressBar.setVisibility(View.GONE);
                                    Toast.makeText(AdminShortageReportsActivity.this, message, Toast.LENGTH_SHORT).show();
                                }
                            });
                })
                .show();
    }

    private double parseDouble(String s) {
        try {
            return Double.parseDouble(s.trim());
        } catch (Exception e) {
            return 0;
        }
    }

    private class ShortageAdapter extends RecyclerView.Adapter<ShortageAdapter.VH> {
        @NonNull
        @Override
        public VH onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
            View v = LayoutInflater.from(parent.getContext())
                    .inflate(R.layout.item_shortage_report, parent, false);
            return new VH(v);
        }

        @Override
        public void onBindViewHolder(@NonNull VH h, int position) {
            AdminModels.ShortageReport r = visibleReports.get(position);
            h.txtName.setText(r.itemName);
            h.txtQty.setText(String.format(Locale.US, "Current: %.1f %s • Requested: %.1f %s",
                    r.currentQuantity, r.unit, r.requestedQuantity, r.unit));
            boolean resolved = "Resolved".equalsIgnoreCase(r.status);
            h.txtStatus.setText(resolved ? "Resolved" : "Pending");
            h.txtStatus.setBackgroundTintList(ColorStateList.valueOf(
                    Color.parseColor(resolved ? "#638B48" : "#E58B32")));
            String note = "Reported by: " + r.reportedBy
                    + (r.notes.isEmpty() ? "" : "\n" + r.notes)
                    + (resolved && !r.resolutionNotes.isEmpty() ? "\nResolution: " + r.resolutionNotes : "");
            h.txtNotes.setText(note);
            h.btnResolve.setVisibility(resolved ? View.GONE : View.VISIBLE);
            h.btnResolve.setOnClickListener(v -> confirmResolve(r));
        }

        @Override
        public int getItemCount() {
            return visibleReports.size();
        }

        class VH extends RecyclerView.ViewHolder {
            final TextView txtName;
            final TextView txtQty;
            final TextView txtStatus;
            final TextView txtNotes;
            final Button btnResolve;

            VH(@NonNull View v) {
                super(v);
                txtName = v.findViewById(R.id.txtShortageItemName);
                txtQty = v.findViewById(R.id.txtShortageQuantities);
                txtStatus = v.findViewById(R.id.txtShortageStatus);
                txtNotes = v.findViewById(R.id.txtShortageNotes);
                btnResolve = v.findViewById(R.id.btnResolveShortage);
            }
        }
    }
}
