package com.example.cafemanagement.admin;

import android.app.Activity;
import android.content.Intent;
import android.view.View;
import android.widget.TextView;
import android.widget.Toast;

import androidx.appcompat.app.AlertDialog;
import androidx.core.view.GravityCompat;
import androidx.drawerlayout.widget.DrawerLayout;

import com.example.cafemanagement.LoginActivity;
import com.example.cafemanagement.MainActivity;
import com.example.cafemanagement.ManageInventoryActivity;
import com.example.cafemanagement.ManageMenuActivity;
import com.example.cafemanagement.ManageOrdersActivity;
import com.example.cafemanagement.ManageReservationsActivity;
import com.example.cafemanagement.ManageTablesActivity;
import com.example.cafemanagement.R;
import com.example.cafemanagement.api.ApiClient;
import com.example.cafemanagement.api.SessionManager;
import com.google.android.material.navigation.NavigationView;

import org.json.JSONObject;

/**
 * Shared role-guard and drawer navigation helper for all Administrator screens.
 */
public final class AdminNavHelper {

    private AdminNavHelper() {}

    public static boolean ensureAdminOrRedirect(Activity activity) {
        ApiClient.init(activity);
        SessionManager session = SessionManager.getInstance(activity);
        if (!session.hasValidOrRefreshableSession()) {
            Intent intent = new Intent(activity, LoginActivity.class);
            intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TASK);
            activity.startActivity(intent);
            activity.finish();
            return false;
        }
        if (!session.isAdmin()) {
            Toast.makeText(activity, "Administrator access required.", Toast.LENGTH_SHORT).show();
            Intent intent = new Intent(activity, MainActivity.class);
            intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TASK);
            activity.startActivity(intent);
            activity.finish();
            return false;
        }
        return true;
    }

    public static void setupDrawer(
            Activity activity,
            DrawerLayout drawerLayout,
            NavigationView navigationView,
            int checkedItemId
    ) {
        if (navigationView == null || drawerLayout == null) return;

        SessionManager session = SessionManager.getInstance(activity);
        View header = navigationView.getHeaderView(0);
        if (header != null) {
            TextView txtName = header.findViewById(R.id.txtDrawerAdminName);
            TextView txtEmail = header.findViewById(R.id.txtDrawerAdminEmail);
            if (txtName != null) {
                txtName.setText(session.getName().isEmpty() ? "Administrator" : session.getName());
            }
            if (txtEmail != null) {
                txtEmail.setText(session.getEmail());
            }
        }

        navigationView.setCheckedItem(checkedItemId);
        navigationView.setNavigationItemSelectedListener(item -> {
            int id = item.getItemId();
            drawerLayout.closeDrawer(GravityCompat.START);

            if (id == checkedItemId) return true;

            if (id == R.id.nav_admin_dashboard) {
                launchAdminScreen(activity, AdminDashboardActivity.class);
            } else if (id == R.id.nav_admin_staff) {
                launchAdminScreen(activity, AdminStaffActivity.class);
            } else if (id == R.id.nav_admin_menu) {
                activity.startActivity(new Intent(activity, ManageMenuActivity.class));
            } else if (id == R.id.nav_admin_inventory) {
                activity.startActivity(new Intent(activity, ManageInventoryActivity.class));
            } else if (id == R.id.nav_admin_shortages) {
                launchAdminScreen(activity, AdminShortageReportsActivity.class);
            } else if (id == R.id.nav_admin_orders) {
                activity.startActivity(new Intent(activity, ManageOrdersActivity.class));
            } else if (id == R.id.nav_admin_reservations) {
                activity.startActivity(new Intent(activity, ManageReservationsActivity.class));
            } else if (id == R.id.nav_admin_tables) {
                activity.startActivity(new Intent(activity, ManageTablesActivity.class));
            } else if (id == R.id.nav_admin_smart_tables) {
                activity.startActivity(new Intent(activity, com.example.cafemanagement.TableOccupancyDashboardActivity.class));
            } else if (id == R.id.nav_admin_reports) {
                launchAdminScreen(activity, AdminReportsActivity.class);
            } else if (id == R.id.nav_admin_forecast) {
                activity.startActivity(new Intent(activity, com.example.cafemanagement.ForecastClosingActivity.class));
            } else if (id == R.id.nav_admin_kds) {
                activity.startActivity(new Intent(activity, com.example.cafemanagement.KitchenDisplayActivity.class));
            } else if (id == R.id.nav_admin_loyalty) {
                activity.startActivity(new Intent(activity, com.example.cafemanagement.CustomerLoyaltyActivity.class));
            } else if (id == R.id.nav_admin_attendance) {
                activity.startActivity(new Intent(activity, com.example.cafemanagement.StaffAttendanceActivity.class));
            } else if (id == R.id.nav_admin_ai) {
                launchAdminScreen(activity, AdminAiAssistantActivity.class);
            } else if (id == R.id.nav_admin_profile) {
                launchAdminScreen(activity, AdminProfileActivity.class);
            } else if (id == R.id.nav_admin_logout) {
                confirmLogout(activity);
            }
            return true;
        });
    }

    private static void launchAdminScreen(Activity activity, Class<?> target) {
        Intent intent = new Intent(activity, target);
        if (target == AdminDashboardActivity.class) {
            intent.addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP | Intent.FLAG_ACTIVITY_SINGLE_TOP);
        }
        activity.startActivity(intent);
        if (!(activity instanceof AdminDashboardActivity)) {
            activity.finish();
        }
    }

    public static void confirmLogout(Activity activity) {
        new AlertDialog.Builder(activity)
                .setTitle("Sign Out")
                .setMessage("Sign out of your Administrator session?")
                .setNegativeButton("Cancel", null)
                .setPositiveButton("Logout", (d, w) -> {
                    ApiClient.logoutStaff(new ApiClient.Callback<JSONObject>() {
                        @Override
                        public void onSuccess(JSONObject result) {
                            finishLogout(activity);
                        }

                        @Override
                        public void onError(String message) {
                            finishLogout(activity);
                        }
                    });
                })
                .show();
    }

    private static void finishLogout(Activity activity) {
        SessionManager.getInstance(activity).clearSession();
        Intent intent = new Intent(activity, LoginActivity.class);
        intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TASK);
        activity.startActivity(intent);
        activity.finish();
    }
}
