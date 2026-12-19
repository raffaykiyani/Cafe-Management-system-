
package com.example.cafemanagement;

import android.content.Intent;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.os.Bundle;
import android.view.Gravity;
import android.view.View;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import androidx.activity.EdgeToEdge;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.graphics.Insets;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowInsetsCompat;

import com.example.cafemanagement.api.ApiClient;
import com.example.cafemanagement.api.SessionManager;

import org.json.JSONArray;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.Calendar;
import java.util.List;
import java.util.Locale;

public class MainActivity extends AppCompatActivity {

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);

        ApiClient.init(this);
        SessionManager session = SessionManager.getInstance(this);
        if (!session.hasValidOrRefreshableSession()) {
            Intent loginIntent = new Intent(MainActivity.this, LoginActivity.class);
            loginIntent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TASK);
            startActivity(loginIntent);
            finish();
            return;
        }
        if (session.isAdmin()) {
            Intent adminIntent = new Intent(
                    MainActivity.this,
                    com.example.cafemanagement.admin.AdminDashboardActivity.class
            );
            adminIntent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TASK);
            startActivity(adminIntent);
            finish();
            return;
        }

        EdgeToEdge.enable(this);
        setContentView(R.layout.activity_main);
        // Match the phone status bar with the Manage Orders screen
        getWindow().setStatusBarColor(Color.parseColor("#35180D"));

// Keep status bar icons white
        getWindow().getDecorView().setSystemUiVisibility(0);

        // Quick Action: New Order
        findViewById(R.id.btnNewOrder).setOnClickListener(v -> {
            startActivity(new Intent(
                    MainActivity.this,
                    NewOrderActivity.class
            ));
        });

        // Quick Action: Manage Orders
        findViewById(R.id.btnOrders).setOnClickListener(v -> {
            startActivity(new Intent(
                    MainActivity.this,
                    ManageOrdersActivity.class
            ));
        });

        // Quick Action: Manage Tables
        findViewById(R.id.btnTables).setOnClickListener(v -> {
            startActivity(new Intent(
                    MainActivity.this,
                    ManageTablesActivity.class
            ));
        });

        // Quick Action: Bookings
        findViewById(R.id.btnReservations).setOnClickListener(v -> {
            startActivity(new Intent(
                    MainActivity.this,
                    ManageReservationsActivity.class
            ));
        });

        // Quick Action: Manage Menu
        View btnMenu = findViewById(R.id.btnMenu);
        if (btnMenu != null) {
            btnMenu.setOnClickListener(v -> startActivity(new Intent(
                    MainActivity.this,
                    ManageMenuActivity.class
            )));
        }

        // Quick Action: Manage Inventory
        View btnInventory = findViewById(R.id.btnInventory);
        if (btnInventory != null) {
            btnInventory.setOnClickListener(v -> startActivity(new Intent(
                    MainActivity.this,
                    ManageInventoryActivity.class
            )));
        }

        // Low Stock Alert card -> open Inventory
        View cardLowStock = findViewById(R.id.cardLowStockAlert);
        if (cardLowStock != null) {
            cardLowStock.setOnClickListener(v -> startActivity(new Intent(
                    MainActivity.this,
                    ManageInventoryActivity.class
            )));
        }

        // Header Notifications bell
        View btnBell = findViewById(R.id.btnDashboardNotifications);
        if (btnBell != null) {
            btnBell.setOnClickListener(v -> startActivity(new Intent(
                    MainActivity.this,
                    ManageOrdersActivity.class
            )));
        }

        // Bottom Navigation: Home
        findViewById(R.id.navHome).setOnClickListener(v -> {
            // Already on Staff Dashboard
        });

        // Bottom Navigation: Orders
        findViewById(R.id.navOrders).setOnClickListener(v -> {
            startActivity(new Intent(
                    MainActivity.this,
                    ManageOrdersActivity.class
            ));
        });

        // Bottom Navigation: Reports
        findViewById(R.id.navReports).setOnClickListener(v -> {
            Intent intent = new Intent(MainActivity.this, StaffReportsActivity.class);
            startActivity(intent);
        });

        // Bottom Navigation: Profile
        findViewById(R.id.navProfile).setOnClickListener(v -> {
            Intent intent = new Intent(MainActivity.this, StaffProfileActivity.class);
            startActivity(intent);
        });

        // Handle system bar insets
        ViewCompat.setOnApplyWindowInsetsListener(
                findViewById(R.id.main),
                (v, insets) -> {

                    Insets systemBars = insets.getInsets(
                            WindowInsetsCompat.Type.systemBars()
                    );

                    v.setPadding(
                            systemBars.left,
                            systemBars.top,
                            systemBars.right,
                            systemBars.bottom
                    );

                    return insets;
                }
        );
    }

    // Refresh dashboard whenever it becomes visible
    @Override
    protected void onResume() {
        super.onResume();

        updateOccupiedTables();
        updateLowStockCount();
        updateOrderStatistics();
        updateRecentTransactions();

        // Sync live dashboard metrics from Python + Firebase backend
        fetchDashboardFromBackend();
    }

    private void fetchDashboardFromBackend() {
        ApiClient.fetchDashboard(new ApiClient.Callback<JSONObject>() {
            @Override
            public void onSuccess(JSONObject data) {
                if (isFinishing() || isDestroyed()) return;

                TextView txtOrders = findViewById(R.id.txtOrders);
                TextView txtPendingOrders = findViewById(R.id.txtPendingOrders);
                TextView txtReadyOrders = findViewById(R.id.txtReadyOrders);
                TextView txtTables = findViewById(R.id.txtTables);
                TextView txtLowStock = findViewById(R.id.txtLowStock);

                if (txtOrders != null) {
                    txtOrders.setText(String.valueOf(data.optInt("todayOrders", 0)));
                }
                if (txtPendingOrders != null) {
                    txtPendingOrders.setText(String.valueOf(data.optInt("pendingOrders", 0)));
                }
                if (txtReadyOrders != null) {
                    txtReadyOrders.setText(String.valueOf(data.optInt("readyOrders", 0)));
                }
                if (txtTables != null) {
                    txtTables.setText(
                            data.optInt("occupiedTables", 0)
                                    + " / "
                                    + data.optInt("totalTables", 0)
                    );
                }
                if (txtLowStock != null) {
                    txtLowStock.setText(data.optInt("lowStockCount", 0) + " items");
                }

                JSONArray recent = data.optJSONArray("recentOrders");
                if (recent != null) {
                    List<OrderData.CafeOrder> orders = new ArrayList<>();
                    for (int i = 0; i < recent.length(); i++) {
                        JSONObject item = recent.optJSONObject(i);
                        if (item != null) {
                            orders.add(ApiClient.parseOrder(item));
                        }
                    }
                    renderRecentOrdersList(orders);
                }
            }

            @Override
            public void onError(String message) {
                // Keep local cached dashboard values if backend is unreachable
            }
        });

        // Background cache sync so navigating to other screens has fresh data
        ApiClient.syncAllOrders(null);
        ApiClient.syncTables(null);
        ApiClient.syncReservations(null);
        ApiClient.syncInventory(null);
    }

    private void renderRecentOrdersList(List<OrderData.CafeOrder> orders) {
        LinearLayout container = findViewById(R.id.layoutRecentTransactions);
        TextView emptyMessage = findViewById(R.id.txtNoTransactions);
        if (container == null || emptyMessage == null) return;

        for (int i = container.getChildCount() - 1; i >= 0; i--) {
            View child = container.getChildAt(i);
            if (child.getId() != R.id.txtNoTransactions) {
                container.removeViewAt(i);
            }
        }

        int displayedCount = 0;
        for (int i = 0; i < orders.size() && displayedCount < 5; i++) {
            OrderData.CafeOrder order = orders.get(i);
            int orderNumber = order.orderNumber > 0 ? order.orderNumber : (1001 + i);
            container.addView(createTransactionCard(order, orderNumber));
            displayedCount++;
        }

        emptyMessage.setVisibility(displayedCount == 0 ? View.VISIBLE : View.GONE);
    }

    // Calculate occupied and total tables
    private void updateOccupiedTables() {

        TableData.initialize();

        int totalTables = TableData.tables.size();
        int occupiedTables = 0;

        for (TableData.CafeTable table : TableData.tables) {

            if (table.status != null &&
                    table.status.equalsIgnoreCase("Occupied")) {

                occupiedTables++;
            }
        }

        TextView txtTables = findViewById(R.id.txtTables);

        txtTables.setText(
                occupiedTables + " / " + totalTables
        );
    }

    // Calculate low-stock inventory items
    private void updateLowStockCount() {

        int lowStockCount = InventoryData.getLowStockCount();

        TextView txtLowStock = findViewById(R.id.txtLowStock);

        txtLowStock.setText(lowStockCount + " items");
    }

    // Update today's order statistics
    private void updateOrderStatistics() {

        int todayOrderCount = 0;
        int pendingOrderCount = 0;
        int readyOrderCount = 0;

        long startOfDay = getStartOfToday();

        for (OrderData.CafeOrder order : OrderData.orders) {

            if (order.createdAt < startOfDay) {
                continue;
            }

            String status = order.status == null
                    ? ""
                    : order.status.trim();

            // Ignore cancelled orders
            if (status.equalsIgnoreCase("Cancelled")) {
                continue;
            }

            todayOrderCount++;

            if (status.equalsIgnoreCase("Pending")) {
                pendingOrderCount++;
            }

            if (status.equalsIgnoreCase("Ready")) {
                readyOrderCount++;
            }
        }

        TextView txtOrders = findViewById(R.id.txtOrders);
        TextView txtPendingOrders = findViewById(R.id.txtPendingOrders);
        TextView txtReadyOrders = findViewById(R.id.txtReadyOrders);

        txtOrders.setText(String.valueOf(todayOrderCount));

        txtPendingOrders.setText(
                String.valueOf(pendingOrderCount)
        );

        txtReadyOrders.setText(
                String.valueOf(readyOrderCount)
        );
    }

    // Display recent orders dynamically
    private void updateRecentTransactions() {

        LinearLayout container =
                findViewById(R.id.layoutRecentTransactions);

        TextView emptyMessage =
                findViewById(R.id.txtNoTransactions);

        if (container == null || emptyMessage == null) {
            return;
        }

        // Remove previous order cards
        // Preserve the empty message
        for (int i = container.getChildCount() - 1; i >= 0; i--) {

            View child = container.getChildAt(i);

            if (child.getId() != R.id.txtNoTransactions) {
                container.removeViewAt(i);
            }
        }

        long startOfDay = getStartOfToday();

        int displayedCount = 0;

        // Display newest orders first
        for (int i = OrderData.orders.size() - 1; i >= 0; i--) {

            OrderData.CafeOrder order = OrderData.orders.get(i);

            if (order.createdAt < startOfDay) {
                continue;
            }

            String status = order.status == null
                    ? ""
                    : order.status.trim();

            // Do not display cancelled orders
            if (status.equalsIgnoreCase("Cancelled")) {
                continue;
            }

            int orderNumber = order.orderNumber > 0 ? order.orderNumber : (1001 + i);

            View orderCard = createTransactionCard(
                    order,
                    orderNumber
            );

            container.addView(orderCard);

            displayedCount++;

            // Display only latest five orders
            if (displayedCount >= 5) {
                break;
            }
        }

        // Update empty state
        if (displayedCount == 0) {
            emptyMessage.setVisibility(View.VISIBLE);
        } else {
            emptyMessage.setVisibility(View.GONE);
        }
    }

    // Create a premium recent order card
    private View createTransactionCard(
            OrderData.CafeOrder order,
            int orderNumber
    ) {

        LinearLayout card = new LinearLayout(this);

        card.setOrientation(LinearLayout.HORIZONTAL);
        card.setGravity(Gravity.CENTER_VERTICAL);

        card.setPadding(
                dp(13),
                dp(13),
                dp(13),
                dp(13)
        );

        // Premium cream card background
        GradientDrawable cardBackground = new GradientDrawable();

        cardBackground.setColor(Color.parseColor("#FFFAF3"));
        cardBackground.setCornerRadius(dp(14));

        cardBackground.setStroke(
                dp(1),
                Color.parseColor("#E8D7C3")
        );

        card.setBackground(cardBackground);
        card.setElevation(dp(2));

        LinearLayout.LayoutParams cardParams =
                new LinearLayout.LayoutParams(
                        LinearLayout.LayoutParams.MATCH_PARENT,
                        LinearLayout.LayoutParams.WRAP_CONTENT
                );

        cardParams.bottomMargin = dp(10);

        card.setLayoutParams(cardParams);

        // Coffee icon container
        ImageView icon = new ImageView(this);

        icon.setImageResource(R.drawable.ic_coffee_cup);
        icon.setPadding(dp(9), dp(9), dp(9), dp(9));
        icon.setScaleType(ImageView.ScaleType.FIT_CENTER);

        GradientDrawable iconBackground = new GradientDrawable();

        iconBackground.setColor(Color.parseColor("#F1DFC9"));
        iconBackground.setCornerRadius(dp(12));

        icon.setBackground(iconBackground);

        LinearLayout.LayoutParams iconParams =
                new LinearLayout.LayoutParams(
                        dp(43),
                        dp(43)
                );

        card.addView(icon, iconParams);

        // Order information
        LinearLayout details = new LinearLayout(this);

        details.setOrientation(LinearLayout.VERTICAL);
        details.setPadding(dp(12), 0, dp(5), 0);

        LinearLayout.LayoutParams detailsParams =
                new LinearLayout.LayoutParams(
                        0,
                        LinearLayout.LayoutParams.WRAP_CONTENT,
                        1
                );

        card.addView(details, detailsParams);

        // Order number
        TextView orderTitle = new TextView(this);

        orderTitle.setText("Order #" + orderNumber);
        orderTitle.setTextColor(Color.parseColor("#35180D"));
        orderTitle.setTextSize(13);
        orderTitle.setTypeface(null, Typeface.BOLD);

        details.addView(orderTitle);

        // Table and status
        TextView orderSubtitle = new TextView(this);

        String tableName = order.tableName == null
                ? "No table"
                : order.tableName;

        String status = order.status == null
                ? "Unknown"
                : order.status;

        orderSubtitle.setText(
                tableName + "  •  " + status
        );

        orderSubtitle.setTextColor(
                Color.parseColor("#806B5B")
        );

        orderSubtitle.setTextSize(11);

        LinearLayout.LayoutParams subtitleParams =
                new LinearLayout.LayoutParams(
                        LinearLayout.LayoutParams.WRAP_CONTENT,
                        LinearLayout.LayoutParams.WRAP_CONTENT
                );

        subtitleParams.topMargin = dp(5);

        details.addView(orderSubtitle, subtitleParams);

        // Order amount
        TextView amount = new TextView(this);

        amount.setText(
                String.format(
                        Locale.getDefault(),
                        "Rs. %,.0f",
                        order.total
                )
        );

        amount.setTextColor(Color.parseColor("#70401F"));
        amount.setTextSize(12);
        amount.setTypeface(null, Typeface.BOLD);

        card.addView(amount);

        card.setClickable(true);
        card.setFocusable(true);
        card.setOnClickListener(v -> startActivity(new Intent(
                MainActivity.this,
                ManageOrdersActivity.class
        )));

        return card;
    }

    // Get today's starting timestamp
    private long getStartOfToday() {

        Calendar calendar = Calendar.getInstance();

        calendar.set(Calendar.HOUR_OF_DAY, 0);
        calendar.set(Calendar.MINUTE, 0);
        calendar.set(Calendar.SECOND, 0);
        calendar.set(Calendar.MILLISECOND, 0);

        return calendar.getTimeInMillis();
    }

    // Convert dp into pixels
    private int dp(int value) {

        return (int) (
                value * getResources()
                        .getDisplayMetrics().density
        );
    }
}
