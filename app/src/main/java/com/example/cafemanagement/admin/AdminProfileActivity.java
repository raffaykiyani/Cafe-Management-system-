package com.example.cafemanagement.admin;

import android.graphics.Color;
import android.os.Bundle;
import android.text.InputType;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import androidx.appcompat.app.AlertDialog;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.view.GravityCompat;
import androidx.drawerlayout.widget.DrawerLayout;

import com.example.cafemanagement.R;
import com.example.cafemanagement.api.ApiClient;
import com.example.cafemanagement.api.SessionManager;
import com.google.android.material.navigation.NavigationView;

import org.json.JSONObject;

public class AdminProfileActivity extends AppCompatActivity {

    private DrawerLayout drawerLayout;
    private TextView txtName;
    private TextView txtEmail;
    private TextView txtRole;
    private TextView txtAccountInfo;

    private String currentName = "Administrator";
    private String currentEmail = "";

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        if (!AdminNavHelper.ensureAdminOrRedirect(this)) return;

        setContentView(R.layout.activity_admin_profile);
        getWindow().setStatusBarColor(Color.parseColor("#35180D"));

        drawerLayout = findViewById(R.id.adminDrawerLayout);
        txtName = findViewById(R.id.txtAdminProfileName);
        txtEmail = findViewById(R.id.txtAdminProfileEmail);
        txtRole = findViewById(R.id.txtAdminProfileRole);
        txtAccountInfo = findViewById(R.id.txtAdminAccountInfo);

        NavigationView navView = findViewById(R.id.adminNavigationView);
        AdminNavHelper.setupDrawer(this, drawerLayout, navView, R.id.nav_admin_profile);

        findViewById(R.id.btnProfileMenu).setOnClickListener(v ->
                drawerLayout.openDrawer(GravityCompat.START));

        SessionManager session = SessionManager.getInstance(this);
        currentName = session.getName().isEmpty() ? "Administrator" : session.getName();
        currentEmail = session.getEmail();
        applyProfile(currentName, currentEmail, session.getRole(), session.getUid());

        ApiClient.fetchStaffProfile(new ApiClient.Callback<JSONObject>() {
            @Override
            public void onSuccess(JSONObject data) {
                if (isFinishing() || isDestroyed()) return;
                currentName = data.optString("name", currentName);
                currentEmail = data.optString("email", currentEmail);
                String role = data.optString("role", "Administrator");
                String uid = data.optString("uid", session.getUid());
                applyProfile(currentName, currentEmail, role, uid);
                session.updateProfileCache(currentName, role);
            }

            @Override
            public void onError(String message) {}
        });

        findViewById(R.id.btnAdminEditProfile).setOnClickListener(v -> showEditDialog());
        findViewById(R.id.btnAdminChangePassword).setOnClickListener(v -> showChangePasswordDialog());
        findViewById(R.id.btnAdminPreferences).setOnClickListener(v -> showPreferencesDialog());
        findViewById(R.id.btnAdminLogout).setOnClickListener(v -> AdminNavHelper.confirmLogout(this));
    }

    private void showPreferencesDialog() {
        android.content.SharedPreferences prefs = getSharedPreferences("admin_prefs", MODE_PRIVATE);
        String[] periods = {"daily", "weekly", "monthly"};
        String[] labels = {"Daily (Today)", "Weekly (Last 7 Days)", "Monthly (Last 30 Days)"};
        String current = prefs.getString("default_period", "daily");
        int checked = 0;
        for (int i = 0; i < periods.length; i++) {
            if (periods[i].equals(current)) {
                checked = i;
                break;
            }
        }
        new AlertDialog.Builder(this)
                .setTitle("Default Dashboard Period")
                .setSingleChoiceItems(labels, checked, (dialog, which) -> {
                    prefs.edit().putString("default_period", periods[which]).apply();
                    Toast.makeText(this, "Default period set to " + labels[which], Toast.LENGTH_SHORT).show();
                    dialog.dismiss();
                })
                .setNegativeButton("Close", null)
                .show();
    }

    private void applyProfile(String name, String email, String role, String uid) {
        txtName.setText(name);
        txtEmail.setText(email);
        txtRole.setText(role.isEmpty() ? "Administrator" : role);
        txtAccountInfo.setText("Account UID: " + uid + "\nAuth Provider: Firebase Authentication");
    }

    private void showEditDialog() {
        EditText edtName = new EditText(this);
        edtName.setHint("Full Name");
        edtName.setText(currentName);

        new AlertDialog.Builder(this)
                .setTitle("Edit Administrator Profile")
                .setView(edtName)
                .setNegativeButton("Cancel", null)
                .setPositiveButton("Save", (d, w) -> {
                    String newName = edtName.getText().toString().trim();
                    if (newName.length() < 2) {
                        Toast.makeText(this, "Enter a valid name", Toast.LENGTH_SHORT).show();
                        return;
                    }
                    ApiClient.updateStaffProfile(newName, "Administrator", new ApiClient.Callback<JSONObject>() {
                        @Override
                        public void onSuccess(JSONObject result) {
                            if (isFinishing() || isDestroyed()) return;
                            currentName = newName;
                            SessionManager session = SessionManager.getInstance(AdminProfileActivity.this);
                            session.updateProfileCache(newName, "Administrator");
                            applyProfile(newName, currentEmail, "Administrator", session.getUid());
                            Toast.makeText(AdminProfileActivity.this,
                                    "Profile updated.", Toast.LENGTH_SHORT).show();
                        }

                        @Override
                        public void onError(String message) {
                            Toast.makeText(AdminProfileActivity.this, message, Toast.LENGTH_SHORT).show();
                        }
                    });
                })
                .show();
    }

    private void showChangePasswordDialog() {
        LinearLayout layout = new LinearLayout(this);
        layout.setOrientation(LinearLayout.VERTICAL);
        int pad = (int) (20 * getResources().getDisplayMetrics().density);
        layout.setPadding(pad, pad / 2, pad, 0);

        EditText edtCur = new EditText(this);
        edtCur.setHint("Current Password");
        edtCur.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_PASSWORD);

        EditText edtNew = new EditText(this);
        edtNew.setHint("New Password (min 6 chars)");
        edtNew.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_PASSWORD);

        layout.addView(edtCur);
        layout.addView(edtNew);

        new AlertDialog.Builder(this)
                .setTitle("Change Password")
                .setView(layout)
                .setNegativeButton("Cancel", null)
                .setPositiveButton("Update", (d, w) -> {
                    String cur = edtCur.getText().toString();
                    String nw = edtNew.getText().toString();
                    if (cur.isEmpty() || nw.length() < 6) {
                        Toast.makeText(this,
                                "Enter current password and a new password (6+ chars).",
                                Toast.LENGTH_SHORT).show();
                        return;
                    }
                    ApiClient.changeAdminPassword(cur, nw, new ApiClient.Callback<JSONObject>() {
                        @Override
                        public void onSuccess(JSONObject result) {
                            Toast.makeText(AdminProfileActivity.this,
                                    "Password updated successfully.", Toast.LENGTH_SHORT).show();
                        }

                        @Override
                        public void onError(String message) {
                            Toast.makeText(AdminProfileActivity.this, message, Toast.LENGTH_LONG).show();
                        }
                    });
                })
                .show();
    }
}
