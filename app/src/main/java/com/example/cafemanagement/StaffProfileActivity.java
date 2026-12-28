package com.example.cafemanagement;

import android.content.Intent;
import android.os.Bundle;
import android.widget.Button;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import androidx.appcompat.app.AlertDialog;
import androidx.appcompat.app.AppCompatActivity;

import com.example.cafemanagement.api.ApiClient;
import com.example.cafemanagement.api.SessionManager;
import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.auth.FirebaseUser;

import org.json.JSONObject;

public class StaffProfileActivity extends AppCompatActivity {

    private TextView txtProfileInitial;
    private TextView txtProfileName;
    private TextView txtProfileRole;
    private TextView txtAccountName;
    private TextView txtAccountEmail;
    private TextView txtAccountRole;

    private Button btnEditProfile;
    private Button btnLogout;

    private String currentName = "Staff Member";
    private String currentEmail = "Not available";
    private String currentRole = "Café Staff";

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_staff_profile);

        getWindow().setStatusBarColor(
                android.graphics.Color.parseColor("#E8DFD5")
        );
        getWindow().getDecorView().setSystemUiVisibility(0);

        initializeViews();
        loadStaffProfile();
        setupClickListeners();
        setupBottomNavigation();
    }

    private void initializeViews() {
        txtProfileInitial = findViewById(R.id.txtProfileInitial);
        txtProfileName = findViewById(R.id.txtProfileName);
        txtProfileRole = findViewById(R.id.txtProfileRole);

        txtAccountName = findViewById(R.id.txtAccountName);
        txtAccountEmail = findViewById(R.id.txtAccountEmail);
        txtAccountRole = findViewById(R.id.txtAccountRole);

        btnEditProfile = findViewById(R.id.btnEditProfile);
        btnLogout = findViewById(R.id.btnLogout);
    }

    private void applyProfileToViews(String name, String email, String role) {
        currentName = (name == null || name.trim().isEmpty()) ? "Staff Member" : name.trim();
        currentEmail = (email == null || email.trim().isEmpty()) ? "Not available" : email.trim();
        currentRole = (role == null || role.trim().isEmpty()) ? "Café Staff" : role.trim();

        txtProfileName.setText(currentName);
        txtProfileRole.setText(currentRole);

        txtAccountName.setText(currentName);
        txtAccountEmail.setText(currentEmail);
        txtAccountRole.setText(currentRole);

        txtProfileInitial.setText(
                currentName.substring(0, 1).toUpperCase()
        );
    }

    private void loadStaffProfile() {
        ApiClient.init(this);
        SessionManager session = SessionManager.getInstance(this);
        if (session.hasSession() && !session.getName().isEmpty()) {
            applyProfileToViews(
                    session.getName(),
                    session.getEmail(),
                    session.getRole()
            );
        } else {
            FirebaseUser user = FirebaseAuth.getInstance().getCurrentUser();
            if (user != null) {
                applyProfileToViews(
                        user.getDisplayName() != null ? user.getDisplayName() : currentName,
                        user.getEmail() != null ? user.getEmail() : currentEmail,
                        currentRole
                );
            } else {
                applyProfileToViews(currentName, currentEmail, currentRole);
            }
        }

        ApiClient.fetchStaffProfile(new ApiClient.Callback<JSONObject>() {
            @Override
            public void onSuccess(JSONObject data) {
                if (isFinishing() || isDestroyed()) return;
                String name = data.optString("name", currentName);
                String email = data.optString("email", currentEmail);
                String role = data.optString("role", currentRole);
                applyProfileToViews(name, email, role);
                session.updateProfileCache(name, role);
            }

            @Override
            public void onError(String message) {
                // Retain cached JWT session / FirebaseAuth display values
            }
        });
    }

    private void setupClickListeners() {
        android.view.View btnBack = findViewById(R.id.btnBackProfile);
        if (btnBack != null) {
            btnBack.setOnClickListener(v -> finish());
        }
        btnEditProfile.setOnClickListener(v -> showEditProfileDialog());
        findViewById(R.id.btnStaffAiAssistant).setOnClickListener(v ->
                startActivity(new Intent(this, com.example.cafemanagement.admin.AdminAiAssistantActivity.class)));
        btnLogout.setOnClickListener(v -> showLogoutConfirmation());
    }

    private void showEditProfileDialog() {
        LinearLayout layout = new LinearLayout(this);
        layout.setOrientation(LinearLayout.VERTICAL);
        int pad = (int) (20 * getResources().getDisplayMetrics().density);
        layout.setPadding(pad, pad / 2, pad, 0);

        EditText edtName = new EditText(this);
        edtName.setHint("Full Name");
        edtName.setSingleLine(true);
        edtName.setText(currentName);

        EditText edtRole = new EditText(this);
        edtRole.setHint("Role (e.g. Shift Manager, Barista)");
        edtRole.setSingleLine(true);
        edtRole.setText(currentRole);
        if (!SessionManager.getInstance(this).isAdmin()) {
            edtRole.setEnabled(false);
        }

        layout.addView(edtName);
        layout.addView(edtRole);

        new AlertDialog.Builder(this)
                .setTitle("Edit Staff Profile")
                .setView(layout)
                .setNegativeButton("Cancel", null)
                .setPositiveButton("Save", (dialog, which) -> {
                    String newName = edtName.getText().toString().trim();
                    String newRole = edtRole.getText().toString().trim();
                    if (newName.isEmpty() || newRole.isEmpty()) {
                        Toast.makeText(this, "Name and role cannot be empty", Toast.LENGTH_SHORT).show();
                        return;
                    }
                    if (!SessionManager.getInstance(this).isAdmin()
                            && "Administrator".equalsIgnoreCase(newRole)) {
                        Toast.makeText(this, "Only an Administrator can assign the Administrator role.", Toast.LENGTH_SHORT).show();
                        return;
                    }
                    applyProfileToViews(newName, currentEmail, newRole);
                    ApiClient.updateStaffProfile(newName, newRole, new ApiClient.Callback<JSONObject>() {
                        @Override
                        public void onSuccess(JSONObject result) {
                            if (isFinishing() || isDestroyed()) return;
                            String savedName = result.optString("name", newName);
                            String savedRole = result.optString("role", newRole);
                            applyProfileToViews(
                                    savedName,
                                    result.optString("email", currentEmail),
                                    savedRole
                            );
                            SessionManager.getInstance(StaffProfileActivity.this)
                                    .updateProfileCache(savedName, savedRole);
                            Toast.makeText(
                                    StaffProfileActivity.this,
                                    "Profile updated successfully",
                                    Toast.LENGTH_SHORT
                            ).show();
                        }

                        @Override
                        public void onError(String message) {
                            if (isFinishing() || isDestroyed()) return;
                            Toast.makeText(
                                    StaffProfileActivity.this,
                                    "Updated locally (Firebase sync pending)",
                                    Toast.LENGTH_SHORT
                            ).show();
                        }
                    });
                })
                .show();
    }

    private void setupBottomNavigation() {
        findViewById(R.id.navHome).setOnClickListener(v -> {
            Intent intent = new Intent(
                    StaffProfileActivity.this,
                    MainActivity.class
            );
            intent.addFlags(
                    Intent.FLAG_ACTIVITY_CLEAR_TOP |
                            Intent.FLAG_ACTIVITY_SINGLE_TOP
            );
            startActivity(intent);
            finish();
        });

        findViewById(R.id.navOrders).setOnClickListener(v -> {
            startActivity(new Intent(
                    StaffProfileActivity.this,
                    ManageOrdersActivity.class
            ));
            finish();
        });

        findViewById(R.id.navReports).setOnClickListener(v -> {
            startActivity(new Intent(
                    StaffProfileActivity.this,
                    StaffReportsActivity.class
            ));
            finish();
        });
    }

    private void showLogoutConfirmation() {
        new AlertDialog.Builder(this)
                .setTitle("Logout")
                .setMessage("Are you sure you want to sign out?")
                .setNegativeButton("Cancel", (dialog, which) -> dialog.dismiss())
                .setPositiveButton("Logout", (dialog, which) -> {
                    ApiClient.logoutStaff(new ApiClient.Callback<JSONObject>() {
                        @Override
                        public void onSuccess(JSONObject result) {
                            completeLogout(result.optString("message", "Signed out successfully."));
                        }

                        @Override
                        public void onError(String message) {
                            completeLogout("Signed out locally.");
                        }
                    });
                })
                .show();
    }

    private void completeLogout(String message) {
        SessionManager.getInstance(this).clearSession();
        FirebaseAuth.getInstance().signOut();
        if (isFinishing() || isDestroyed()) return;

        Toast.makeText(this, message, Toast.LENGTH_SHORT).show();

        Intent intent = new Intent(StaffProfileActivity.this, LoginActivity.class);
        intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TASK);
        startActivity(intent);
        finish();
    }
}
