package com.example.cafemanagement.admin;

import android.graphics.Color;
import android.os.Bundle;
import android.text.Editable;
import android.text.InputType;
import android.text.TextWatcher;
import android.util.Patterns;
import android.view.View;
import android.widget.ArrayAdapter;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.Spinner;
import android.widget.TextView;
import android.widget.Toast;

import androidx.appcompat.app.AlertDialog;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.view.GravityCompat;
import androidx.drawerlayout.widget.DrawerLayout;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.example.cafemanagement.R;
import com.example.cafemanagement.api.ApiClient;
import com.example.cafemanagement.api.SessionManager;
import com.google.android.material.navigation.NavigationView;

import org.json.JSONObject;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

public class AdminStaffActivity extends AppCompatActivity implements AdminStaffAdapter.Listener {

    private DrawerLayout drawerLayout;
    private ProgressBar progressBar;
    private EditText edtSearch;
    private TextView txtEmpty;

    private TextView chipAll;
    private TextView chipActive;
    private TextView chipPending;
    private TextView chipInactive;

    private final List<AdminModels.StaffMember> allStaff = new ArrayList<>();
    private final List<AdminModels.StaffMember> visibleStaff = new ArrayList<>();
    private AdminStaffAdapter adapter;

    private String statusFilter = "all";
    private String searchQuery = "";

    private final String[] roles = {"Café Staff", "Barista", "Cashier", "Shift Manager", "Administrator"};
    private final String[] shifts = {"Morning", "Afternoon", "Evening"};

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        if (!AdminNavHelper.ensureAdminOrRedirect(this)) return;

        setContentView(R.layout.activity_admin_staff);
        getWindow().setStatusBarColor(Color.parseColor("#35180D"));

        drawerLayout = findViewById(R.id.adminDrawerLayout);
        progressBar = findViewById(R.id.progressStaff);
        edtSearch = findViewById(R.id.edtSearchStaff);
        txtEmpty = findViewById(R.id.txtEmptyStaff);

        chipAll = findViewById(R.id.chipStaffAll);
        chipActive = findViewById(R.id.chipStaffActive);
        chipPending = findViewById(R.id.chipStaffPending);
        chipInactive = findViewById(R.id.chipStaffInactive);

        NavigationView navView = findViewById(R.id.adminNavigationView);
        AdminNavHelper.setupDrawer(this, drawerLayout, navView, R.id.nav_admin_staff);

        findViewById(R.id.btnStaffMenu).setOnClickListener(v ->
                drawerLayout.openDrawer(GravityCompat.START));
        findViewById(R.id.btnAddStaff).setOnClickListener(v -> showAddStaffDialog());

        RecyclerView rv = findViewById(R.id.recyclerAdminStaff);
        rv.setLayoutManager(new LinearLayoutManager(this));
        adapter = new AdminStaffAdapter(visibleStaff, this);
        rv.setAdapter(adapter);

        setupFilters();
        loadStaff();
    }

    private void setupFilters() {
        edtSearch.addTextChangedListener(new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int start, int count, int after) {}
            @Override public void onTextChanged(CharSequence s, int start, int before, int count) {
                searchQuery = s != null ? s.toString().trim().toLowerCase(Locale.ROOT) : "";
                applyFilter();
            }
            @Override public void afterTextChanged(Editable s) {}
        });

        chipAll.setOnClickListener(v -> setStatusFilter("all"));
        chipActive.setOnClickListener(v -> setStatusFilter("active"));
        chipPending.setOnClickListener(v -> setStatusFilter("pending"));
        chipInactive.setOnClickListener(v -> setStatusFilter("inactive"));
    }

    private void setStatusFilter(String filter) {
        statusFilter = filter;
        styleChip(chipAll, "all".equals(filter));
        styleChip(chipActive, "active".equals(filter));
        styleChip(chipPending, "pending".equals(filter));
        styleChip(chipInactive, "inactive".equals(filter));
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

    private void loadStaff() {
        progressBar.setVisibility(View.VISIBLE);
        ApiClient.fetchAllStaff(new ApiClient.Callback<List<AdminModels.StaffMember>>() {
            @Override
            public void onSuccess(List<AdminModels.StaffMember> result) {
                if (isFinishing() || isDestroyed()) return;
                progressBar.setVisibility(View.GONE);
                allStaff.clear();
                allStaff.addAll(result);
                applyFilter();
            }

            @Override
            public void onError(String message) {
                if (isFinishing() || isDestroyed()) return;
                progressBar.setVisibility(View.GONE);
                Toast.makeText(AdminStaffActivity.this, message, Toast.LENGTH_SHORT).show();
            }
        });
    }

    private void applyFilter() {
        visibleStaff.clear();
        for (AdminModels.StaffMember s : allStaff) {
            if ("active".equals(statusFilter) && (!s.active || !s.approved)) continue;
            if ("pending".equals(statusFilter) && s.approved) continue;
            if ("inactive".equals(statusFilter) && s.active) continue;

            if (!searchQuery.isEmpty()) {
                boolean match = s.name.toLowerCase(Locale.ROOT).contains(searchQuery)
                        || s.email.toLowerCase(Locale.ROOT).contains(searchQuery)
                        || s.role.toLowerCase(Locale.ROOT).contains(searchQuery);
                if (!match) continue;
            }
            visibleStaff.add(s);
        }
        adapter.notifyDataSetChanged();
        txtEmpty.setVisibility(visibleStaff.isEmpty() ? View.VISIBLE : View.GONE);
    }

    private void showAddStaffDialog() {
        LinearLayout layout = createFormContainer();
        EditText edtName = addInput(layout, "Full Name", InputType.TYPE_CLASS_TEXT);
        EditText edtEmail = addInput(layout, "Email Address", InputType.TYPE_TEXT_VARIATION_EMAIL_ADDRESS);
        EditText edtPassword = addInput(layout, "Initial Password (min 6 chars)",
                InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_PASSWORD);
        EditText edtPhone = addInput(layout, "Phone (optional)", InputType.TYPE_CLASS_PHONE);
        Spinner spRole = addSpinner(layout, roles, "Café Staff");
        Spinner spShift = addSpinner(layout, shifts, "Morning");

        new AlertDialog.Builder(this)
                .setTitle("Add Staff Member")
                .setView(layout)
                .setNegativeButton("Cancel", null)
                .setPositiveButton("Create", (d, w) -> {
                    String name = edtName.getText().toString().trim();
                    String email = edtEmail.getText().toString().trim();
                    String pw = edtPassword.getText().toString();
                    String phone = edtPhone.getText().toString().trim();
                    String role = spRole.getSelectedItem().toString();
                    String shift = spShift.getSelectedItem().toString();

                    if (name.length() < 2) {
                        Toast.makeText(this, "Enter a valid name", Toast.LENGTH_SHORT).show();
                        return;
                    }
                    if (!Patterns.EMAIL_ADDRESS.matcher(email).matches()) {
                        Toast.makeText(this, "Enter a valid email", Toast.LENGTH_SHORT).show();
                        return;
                    }
                    if (pw.length() < 6) {
                        Toast.makeText(this, "Password must be at least 6 characters", Toast.LENGTH_SHORT).show();
                        return;
                    }

                    progressBar.setVisibility(View.VISIBLE);
                    ApiClient.createStaffMember(this, name, email, pw, role, phone, shift,
                            new ApiClient.Callback<AdminModels.StaffMember>() {
                                @Override
                                public void onSuccess(AdminModels.StaffMember created) {
                                    if (isFinishing() || isDestroyed()) return;
                                    progressBar.setVisibility(View.GONE);
                                    Toast.makeText(AdminStaffActivity.this,
                                            "Staff account created.", Toast.LENGTH_SHORT).show();
                                    loadStaff();
                                }

                                @Override
                                public void onError(String message) {
                                    if (isFinishing() || isDestroyed()) return;
                                    progressBar.setVisibility(View.GONE);
                                    Toast.makeText(AdminStaffActivity.this, message, Toast.LENGTH_LONG).show();
                                }
                            });
                })
                .show();
    }

    @Override
    public void onViewDetails(AdminModels.StaffMember s) {
        String state = !s.approved ? "Pending Approval" : (s.active ? "Active" : "Inactive");
        String baseMsg = "Email: " + s.email
                + "\nRole: " + s.role
                + "\nShift: " + (s.shift.isEmpty() ? "Morning" : s.shift)
                + "\nPhone: " + (s.phone.isEmpty() ? "N/A" : s.phone)
                + "\nStatus: " + state;

        ApiClient.fetchStaffOrderCount(s.uid, new ApiClient.Callback<Integer>() {
            @Override
            public void onSuccess(Integer count) {
                if (isFinishing() || isDestroyed()) return;
                new AlertDialog.Builder(AdminStaffActivity.this)
                        .setTitle(s.name.isEmpty() ? "Staff Details" : s.name)
                        .setMessage(baseMsg + "\nOrders Recorded: " + count)
                        .setPositiveButton("Close", null)
                        .show();
            }

            @Override
            public void onError(String message) {
                if (isFinishing() || isDestroyed()) return;
                new AlertDialog.Builder(AdminStaffActivity.this)
                        .setTitle(s.name.isEmpty() ? "Staff Details" : s.name)
                        .setMessage(baseMsg)
                        .setPositiveButton("Close", null)
                        .show();
            }
        });
    }

    @Override
    public void onApproveOrToggle(AdminModels.StaffMember s) {
        boolean newApproved = true;
        boolean newActive = !s.approved ? true : !s.active;
        String actionLabel = !s.approved ? "Approve" : (newActive ? "Activate" : "Deactivate");

        new AlertDialog.Builder(this)
                .setTitle(actionLabel + " Staff Account")
                .setMessage(actionLabel + " " + s.name + " (" + s.email + ")?")
                .setNegativeButton("Cancel", null)
                .setPositiveButton(actionLabel, (d, w) -> {
                    progressBar.setVisibility(View.VISIBLE);
                    ApiClient.updateStaffMember(s.uid, s.name, s.role, s.phone, s.shift,
                            newActive, newApproved, new ApiClient.Callback<JSONObject>() {
                                @Override
                                public void onSuccess(JSONObject result) {
                                    if (isFinishing() || isDestroyed()) return;
                                    progressBar.setVisibility(View.GONE);
                                    Toast.makeText(AdminStaffActivity.this,
                                            "Staff status updated.", Toast.LENGTH_SHORT).show();
                                    loadStaff();
                                }

                                @Override
                                public void onError(String message) {
                                    if (isFinishing() || isDestroyed()) return;
                                    progressBar.setVisibility(View.GONE);
                                    Toast.makeText(AdminStaffActivity.this, message, Toast.LENGTH_SHORT).show();
                                }
                            });
                })
                .show();
    }

    @Override
    public void onEdit(AdminModels.StaffMember s) {
        LinearLayout layout = createFormContainer();
        EditText edtName = addInput(layout, "Full Name", InputType.TYPE_CLASS_TEXT);
        edtName.setText(s.name);
        EditText edtPhone = addInput(layout, "Phone", InputType.TYPE_CLASS_PHONE);
        edtPhone.setText(s.phone);
        Spinner spRole = addSpinner(layout, roles, s.role);
        Spinner spShift = addSpinner(layout, shifts, s.shift);

        new AlertDialog.Builder(this)
                .setTitle("Edit Staff Details")
                .setView(layout)
                .setNegativeButton("Cancel", null)
                .setPositiveButton("Save", (d, w) -> {
                    String newName = edtName.getText().toString().trim();
                    if (newName.length() < 2) {
                        Toast.makeText(this, "Enter a valid name", Toast.LENGTH_SHORT).show();
                        return;
                    }
                    progressBar.setVisibility(View.VISIBLE);
                    ApiClient.updateStaffMember(
                            s.uid,
                            newName,
                            spRole.getSelectedItem().toString(),
                            edtPhone.getText().toString().trim(),
                            spShift.getSelectedItem().toString(),
                            s.active,
                            s.approved,
                            new ApiClient.Callback<JSONObject>() {
                                @Override
                                public void onSuccess(JSONObject result) {
                                    if (isFinishing() || isDestroyed()) return;
                                    progressBar.setVisibility(View.GONE);
                                    Toast.makeText(AdminStaffActivity.this,
                                            "Staff updated.", Toast.LENGTH_SHORT).show();
                                    loadStaff();
                                }

                                @Override
                                public void onError(String message) {
                                    if (isFinishing() || isDestroyed()) return;
                                    progressBar.setVisibility(View.GONE);
                                    Toast.makeText(AdminStaffActivity.this, message, Toast.LENGTH_SHORT).show();
                                }
                            });
                })
                .show();
    }

    @Override
    public void onResetPassword(AdminModels.StaffMember s) {
        new AlertDialog.Builder(this)
                .setTitle("Reset Password")
                .setMessage("Send a password reset email to " + s.email + "?")
                .setNegativeButton("Cancel", null)
                .setPositiveButton("Send Email", (d, w) -> {
                    ApiClient.sendStaffPasswordReset(s.email, new ApiClient.Callback<JSONObject>() {
                        @Override
                        public void onSuccess(JSONObject result) {
                            Toast.makeText(AdminStaffActivity.this,
                                    "Password reset email sent.", Toast.LENGTH_SHORT).show();
                        }

                        @Override
                        public void onError(String message) {
                            Toast.makeText(AdminStaffActivity.this, message, Toast.LENGTH_SHORT).show();
                        }
                    });
                })
                .show();
    }

    @Override
    public void onDelete(AdminModels.StaffMember s) {
        String myUid = SessionManager.getInstance(this).getUid();
        if (myUid.equals(s.uid)) {
            Toast.makeText(this, "You cannot delete your own active account.", Toast.LENGTH_SHORT).show();
            return;
        }
        new AlertDialog.Builder(this)
                .setTitle("Delete Staff")
                .setMessage("Remove " + s.name + " from staff records? This cannot be undone.")
                .setNegativeButton("Cancel", null)
                .setPositiveButton("Delete", (d, w) -> {
                    progressBar.setVisibility(View.VISIBLE);
                    ApiClient.deleteStaffMember(s.uid, new ApiClient.Callback<JSONObject>() {
                        @Override
                        public void onSuccess(JSONObject result) {
                            if (isFinishing() || isDestroyed()) return;
                            progressBar.setVisibility(View.GONE);
                            Toast.makeText(AdminStaffActivity.this,
                                    "Staff record deleted.", Toast.LENGTH_SHORT).show();
                            loadStaff();
                        }

                        @Override
                        public void onError(String message) {
                            if (isFinishing() || isDestroyed()) return;
                            progressBar.setVisibility(View.GONE);
                            Toast.makeText(AdminStaffActivity.this, message, Toast.LENGTH_SHORT).show();
                        }
                    });
                })
                .show();
    }

    private LinearLayout createFormContainer() {
        LinearLayout layout = new LinearLayout(this);
        layout.setOrientation(LinearLayout.VERTICAL);
        int pad = (int) (20 * getResources().getDisplayMetrics().density);
        layout.setPadding(pad, pad / 2, pad, 0);
        return layout;
    }

    private EditText addInput(LinearLayout parent, String hint, int inputType) {
        EditText edt = new EditText(this);
        edt.setHint(hint);
        edt.setInputType(inputType);
        edt.setSingleLine(true);
        parent.addView(edt);
        return edt;
    }

    private Spinner addSpinner(LinearLayout parent, String[] options, String current) {
        Spinner sp = new Spinner(this);
        ArrayAdapter<String> ad = new ArrayAdapter<>(this, android.R.layout.simple_spinner_item, options);
        ad.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item);
        sp.setAdapter(ad);
        for (int i = 0; i < options.length; i++) {
            if (options[i].equalsIgnoreCase(current)) {
                sp.setSelection(i);
                break;
            }
        }
        parent.addView(sp);
        return sp;
    }
}
