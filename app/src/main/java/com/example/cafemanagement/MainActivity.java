
package com.example.cafemanagement;

import android.content.Intent;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.os.Bundle;
import android.view.Gravity;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import androidx.activity.EdgeToEdge;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.graphics.Insets;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowInsetsCompat;

import java.util.Calendar;
import java.util.Locale;

public class MainActivity extends AppCompatActivity {

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);

        EdgeToEdge.enable(this);
        setContentView(R.layout.activity_main);

        // Quick Action: New Order
        findViewById(R.id.btnNewOrder).setOnClickListener(v -> {
            startActivity(new Intent(
                    MainActivity.this,
                    NewOrderActivity.class
            ));
        });

        // Quick Action: Manage Menu
        findViewById(R.id.btnMenu).setOnClickListener(v -> {
            startActivity(new Intent(
                    MainActivity.this,
                    ManageMenuActivity.class
            ));
        });

        // Quick Action: Manage Tables
        findViewById(R.id.btnTables).setOnClickListener(v -> {
            startActivity(new Intent(
                    MainActivity.this,
                    ManageTablesActivity.class
            ));
        });

        // Quick Action: Manage Reservations
        findViewById(R.id.btnReservations).setOnClickListener(v -> {
            startActivity(new Intent(
                    MainActivity.this,
                    ManageReservationsActivity.class
            ));
        });

        // Quick Action: Manage Inventory
        findViewById(R.id.btnInventory).setOnClickListener(v -> {
            startActivity(new Intent(
                    MainActivity.this,
                    ManageInventoryActivity.class
            ));
        });

        // Bottom Navigation: Home
        findViewById(R.id.navHome).setOnClickListener(v -> {
            Toast.makeText(
                    MainActivity.this,
                    "Home Selected",
                    Toast.LENGTH_SHORT
            ).show();
        });

        // Bottom Navigation: Orderss
        findViewById(R.id.navOrders).setOnClickListener(v -> {
            Intent intent = new Intent(
                    MainActivity.this,
                    ManageOrdersActivity.class
            );
            startActivity(intent);
        });

        // Bottom Navigation: Reports
        findViewById(R.id.navReports).setOnClickListener(v -> {
            Toast.makeText(
                    MainActivity.this,
                    "Reports Selected",
                    Toast.LENGTH_SHORT
            ).show();
        });

        // Bottom Navigation: Profile
        findViewById(R.id.navProfile).setOnClickListener(v -> {
            Toast.makeText(
                    MainActivity.this,
                    "Profile Selected",
                    Toast.LENGTH_SHORT
            ).show();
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
    }

    // Calculate occupied and total tables
    private void updateOccupiedTables() {

        TableData.initialize();

        int totalTables = TableData.tables.size();
        int occupiedTables = 0;

        for (TableData.CafeTable table : TableData.tables) {

            if (table.status.equalsIgnoreCase("Occupied")) {
                occupiedTables++;
            }
        }

        TextView txtTables = findViewById(R.id.txtTables);

        txtTables.setText(
                occupiedTables + " / " + totalTables
        );
    }

    // Calculate low stock inventory items
    private void updateLowStockCount() {

        int lowStockCount = InventoryData.getLowStockCount();

        TextView txtLowStock = findViewById(R.id.txtLowStock);

        txtLowStock.setText(lowStockCount + " items");
    }

    // Update today's revenue and order count
    private void updateOrderStatistics() {

        int todayOrderCount = 0;

        long startOfDay = getStartOfToday();

        for (OrderData.CafeOrder order : OrderData.orders) {

            if (order.createdAt >= startOfDay) {
                todayOrderCount++;
            }
        }

        double todayRevenue = OrderData.getTodayRevenue();

        TextView txtRevenue = findViewById(R.id.txtRevenue);
        TextView txtOrders = findViewById(R.id.txtOrders);

        txtRevenue.setText(
                String.format(
                        Locale.getDefault(),
                        "Rs. %,.0f",
                        todayRevenue
                )
        );

        txtOrders.setText(todayOrderCount + " Orders");
    }

    // Display recent transactions dynamically

    // Display recent transactions dynamically
    private void updateRecentTransactions() {

        LinearLayout container =
                findViewById(R.id.layoutRecentTransactions);

        TextView emptyMessage =
                findViewById(R.id.txtNoTransactions);

        if (container == null || emptyMessage == null) {
            return;
        }

        // Remove old transaction cards, but preserve the empty message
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

            int orderNumber = 1001 + i;

            View transactionCard =
                    createTransactionCard(order, orderNumber);

            container.addView(transactionCard);

            displayedCount++;
        }

        // Update empty state
        if (displayedCount == 0) {
            emptyMessage.setVisibility(View.VISIBLE);
        } else {
            emptyMessage.setVisibility(View.GONE);
        }
    }


    // Create an individual transaction card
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

        GradientDrawable cardBackground = new GradientDrawable();
        cardBackground.setColor(Color.parseColor("#F8FAF9"));
        cardBackground.setCornerRadius(dp(14));

        card.setBackground(cardBackground);

        LinearLayout.LayoutParams cardParams =
                new LinearLayout.LayoutParams(
                        LinearLayout.LayoutParams.MATCH_PARENT,
                        LinearLayout.LayoutParams.WRAP_CONTENT
                );

        cardParams.bottomMargin = dp(10);

        card.setLayoutParams(cardParams);

        // Coffee icon container
        TextView icon = new TextView(this);

        icon.setText("☕");
        icon.setTextSize(21);
        icon.setGravity(Gravity.CENTER);

        GradientDrawable iconBackground = new GradientDrawable();
        iconBackground.setColor(Color.parseColor("#DCEDE7"));
        iconBackground.setCornerRadius(dp(12));

        icon.setBackground(iconBackground);

        LinearLayout.LayoutParams iconParams =
                new LinearLayout.LayoutParams(
                        dp(42),
                        dp(42)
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
        orderTitle.setTextColor(Color.parseColor("#26332E"));
        orderTitle.setTextSize(14);
        orderTitle.setTypeface(null, Typeface.BOLD);

        details.addView(orderTitle);

        // Table and status
        TextView orderSubtitle = new TextView(this);

        orderSubtitle.setText(
                order.tableName + "  •  " + order.status
        );

        orderSubtitle.setTextColor(
                Color.parseColor("#078879")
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

        amount.setTextColor(Color.parseColor("#26332E"));
        amount.setTextSize(13);
        amount.setTypeface(null, Typeface.BOLD);

        card.addView(amount);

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
