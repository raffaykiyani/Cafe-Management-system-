
package com.example.cafemanagement;

import android.app.AlertDialog;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.os.Bundle;
import android.text.Editable;
import android.text.TextWatcher;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.EditText;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.PopupMenu;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import android.content.Intent;
import androidx.appcompat.app.AppCompatActivity;

import com.example.cafemanagement.api.ApiClient;

import org.json.JSONObject;

import java.util.List;

import java.text.SimpleDateFormat;
import java.util.Calendar;
import java.util.Date;
import java.util.Locale;
import java.util.Map;

public class ManageOrdersActivity extends AppCompatActivity {

    private static final String BROWN = "#35180D";
    private static final String CREAM = "#FFF1DF";
    private static final String TEXT = "#382116";
    private static final String SECONDARY = "#806B5B";

    private LinearLayout ordersContainer;
    private TextView emptyMessage;
    private EditText searchInput;
    private TextView dateFilterText;

    private String selectedFilter = "All";
    private boolean showAllOrders = false;

    private final String[] statuses = {
            "All", "Pending", "Preparing", "Ready", "Completed"
    };

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_manage_orders);

        initializeViews();
        setupNavigation();
        setupSearch();
        setupFilters();
        setupFilterButton();
        setupDateFilter();
        refreshOrders();
    }

    // ------------------------------------------------
    // INITIALIZE VIEWS
    // ------------------------------------------------

    private void initializeViews() {
        ordersContainer = findViewById(R.id.layoutOrdersContainer);
        emptyMessage = findViewById(R.id.txtOrdersEmpty);
        searchInput = findViewById(R.id.edtOrderSearch);
        dateFilterText = findViewById(R.id.txtOrdersDate);

        findViewById(R.id.btnBackOrders).setOnClickListener(v -> finish());

        View btnNotifications = findViewById(R.id.btnOrderNotifications);
        if (btnNotifications != null) {
            btnNotifications.setOnClickListener(v -> {
                int pendingCount = 0;
                int readyCount = 0;
                for (OrderData.CafeOrder order : OrderData.orders) {
                    if (order == null || order.status == null) continue;
                    if (!showAllOrders && !isToday(order.createdAt)) continue;
                    if (order.status.equalsIgnoreCase(OrderData.PENDING)) pendingCount++;
                    else if (order.status.equalsIgnoreCase(OrderData.READY)) readyCount++;
                }
                if (pendingCount > 0) {
                    selectedFilter = OrderData.PENDING;
                    updateFilterAppearance();
                    refreshOrders();
                    Toast.makeText(
                            this,
                            pendingCount + " pending, " + readyCount + " ready orders",
                            Toast.LENGTH_SHORT
                    ).show();
                } else {
                    Toast.makeText(
                            this,
                            "No pending orders (" + readyCount + " ready)",
                            Toast.LENGTH_SHORT
                    ).show();
                }
            });
        }
    }

    // ------------------------------------------------
    // NAVIGATION
    // ------------------------------------------------

    private void setupNavigation() {

        findViewById(R.id.navOrdersHome).setOnClickListener(v -> finish());

        findViewById(R.id.navOrdersCurrent).setOnClickListener(v -> {
            selectedFilter = "All";
            showAllOrders = false;
            updateFilterAppearance();
            updateDateFilterText();
            refreshOrders();
        });

        findViewById(R.id.navOrdersReports).setOnClickListener(v -> {
            startActivity(new Intent(this, StaffReportsActivity.class));
            finish();
        });

        findViewById(R.id.navOrdersProfile).setOnClickListener(v -> {
            startActivity(new Intent(this, StaffProfileActivity.class));
            finish();
        });
    }

    // ------------------------------------------------
    // SEARCH
    // ------------------------------------------------

    private void setupSearch() {

        searchInput.addTextChangedListener(new TextWatcher() {
            @Override
            public void beforeTextChanged(
                    CharSequence s, int start, int count, int after) {
            }

            @Override
            public void onTextChanged(
                    CharSequence s, int start, int before, int count) {
                refreshOrders();
            }

            @Override
            public void afterTextChanged(Editable s) {
            }
        });
    }

    // ------------------------------------------------
    // STATUS FILTERS
    // ------------------------------------------------

    private int[] getFilterIds() {
        return new int[]{
                R.id.filterAllOrders,
                R.id.filterPendingOrders,
                R.id.filterPreparingOrders,
                R.id.filterReadyOrders,
                R.id.filterCompletedOrders
        };
    }

    private void setupFilters() {

        int[] filterIds = getFilterIds();

        for (int i = 0; i < filterIds.length; i++) {

            final String status = statuses[i];
            TextView filter = findViewById(filterIds[i]);

            filter.setOnClickListener(v -> {
                selectedFilter = status;
                updateFilterAppearance();
                refreshOrders();
            });
        }

        updateFilterAppearance();
    }

    private void updateFilterAppearance() {

        int[] filterIds = getFilterIds();

        for (int i = 0; i < filterIds.length; i++) {

            TextView filter = findViewById(filterIds[i]);

            GradientDrawable background = new GradientDrawable();
            background.setCornerRadius(dp(22));

            if (statuses[i].equals(selectedFilter)) {
                background.setColor(Color.parseColor(BROWN));
                filter.setTextColor(Color.parseColor(CREAM));
            } else {
                background.setColor(Color.parseColor("#FFF8EF"));
                background.setStroke(dp(1), Color.parseColor("#E8C9A8"));
                filter.setTextColor(Color.parseColor("#70412B"));
            }

            filter.setBackground(background);
        }
    }

    // ------------------------------------------------
    // FILTER BUTTON
    // ------------------------------------------------

    private void setupFilterButton() {

        findViewById(R.id.btnOrderFilter).setOnClickListener(view -> {

            LinearLayout main = new LinearLayout(this);
            main.setOrientation(LinearLayout.VERTICAL);
            main.setPadding(dp(20), dp(18), dp(20), dp(18));
            main.setBackground(rounded("#FFF8EF", 22));

            main.addView(createText("Filter Orders", 21, BROWN, true));

            TextView subtitle = createText(
                    "Choose which orders you want to view.",
                    12, "#8B7565", false);

            addTopMargin(main, subtitle, 6);

            TextView selectedHeading = createText(
                    "CURRENT FILTER", 10, "#8B7565", true);

            addTopMargin(main, selectedHeading, 20);

            TextView selectedValue = createText(
                    selectedFilter, 14, BROWN, true);

            selectedValue.setPadding(dp(13), dp(12), dp(13), dp(12));
            selectedValue.setBackground(rounded("#F3E5D3", 12));
            addTopMargin(main, selectedValue, 8);

            TextView optionsHeading = createText(
                    "SELECT FILTER", 10, "#8B7565", true);

            addTopMargin(main, optionsHeading, 20);

            AlertDialog dialog = new AlertDialog.Builder(this)
                    .setView(main)
                    .create();

            for (String status : statuses) {

                boolean isSelected = selectedFilter.equalsIgnoreCase(status);

                LinearLayout option = new LinearLayout(this);
                option.setGravity(Gravity.CENTER_VERTICAL);
                option.setPadding(dp(14), dp(13), dp(14), dp(13));
                option.setBackground(rounded(
                        isSelected ? "#F3E5D3" : "#FFFCF7", 13));

                GradientDrawable optionBg = (GradientDrawable) option.getBackground();
                optionBg.setStroke(dp(1), Color.parseColor(
                        isSelected ? "#C69A70" : "#E8D7C4"));

                TextView optionTitle = createText(
                        status, 14, BROWN, isSelected);

                option.addView(optionTitle,
                        new LinearLayout.LayoutParams(0, -2, 1));

                if (isSelected) {
                    option.addView(createText("✓", 18, "#638B48", true));
                }

                LinearLayout.LayoutParams params =
                        new LinearLayout.LayoutParams(-1, -2);
                params.topMargin = dp(9);
                main.addView(option, params);

                option.setOnClickListener(v -> {
                    selectedFilter = status;
                    updateFilterAppearance();
                    refreshOrders();
                    dialog.dismiss();
                });
            }

            dialog.show();
            styleDialogWindow(dialog, 380);
        });
    }

    // ------------------------------------------------
    // DATE FILTER
    // ------------------------------------------------

    private void setupDateFilter() {

        dateFilterText.setOnClickListener(v -> {

            String[] options = {"Today's Orders", "All Orders"};

            new AlertDialog.Builder(this)
                    .setTitle("Filter Orders")
                    .setItems(options, (dialog, which) -> {
                        showAllOrders = (which == 1);
                        updateDateFilterText();
                        refreshOrders();
                    })
                    .setNegativeButton("Cancel", null)
                    .show();
        });

        updateDateFilterText();
    }

    private void updateDateFilterText() {
        if (dateFilterText != null) {
            dateFilterText.setText(showAllOrders
                    ? "All Orders ▼" : "Today ▼");
        }
    }

    // ------------------------------------------------
    // REFRESH
    // ------------------------------------------------

    @Override
    protected void onResume() {
        super.onResume();

        if (ordersContainer != null) {
            refreshOrders();
            ApiClient.syncAllOrders(new ApiClient.Callback<List<OrderData.CafeOrder>>() {
                @Override
                public void onSuccess(List<OrderData.CafeOrder> result) {
                    if (!isFinishing() && !isDestroyed()) {
                        refreshOrders();
                    }
                }

                @Override
                public void onError(String message) {
                    // Keep cached orders visible
                }
            });
        }
    }

    private void refreshOrders() {

        if (ordersContainer == null || emptyMessage == null) return;

        for (int i = ordersContainer.getChildCount() - 1; i >= 0; i--) {
            View child = ordersContainer.getChildAt(i);

            if (child.getId() != R.id.txtOrdersEmpty) {
                ordersContainer.removeViewAt(i);
            }
        }

        updateStatistics();

        String query = searchInput.getText()
                .toString().trim().toLowerCase(Locale.getDefault());

        int displayedCount = 0;

        for (int i = OrderData.orders.size() - 1; i >= 0; i--) {

            OrderData.CafeOrder order = OrderData.orders.get(i);

            if (order == null || order.status == null) continue;

            if (order.status.equalsIgnoreCase(OrderData.CANCELLED)) continue;

            if (!showAllOrders && !isToday(order.createdAt)) continue;

            if (!selectedFilter.equals("All") &&
                    !order.status.equalsIgnoreCase(selectedFilter)) continue;

            int orderNumber = order.orderNumber > 0 ? order.orderNumber : (1001 + i);

            String searchableText = (
                    "Order #" + orderNumber + " " +
                            order.tableName + " " +
                            order.status + " " +
                            order.paymentStatus + " " +
                            getItemsSummary(order)
            ).toLowerCase(Locale.getDefault());

            if (!searchableText.contains(query)) continue;

            ordersContainer.addView(createOrderCard(order, orderNumber));
            displayedCount++;
        }

        emptyMessage.setVisibility(
                displayedCount == 0 ? View.VISIBLE : View.GONE);
    }

    private boolean isToday(long timestamp) {

        Calendar today = Calendar.getInstance();
        Calendar orderDate = Calendar.getInstance();
        orderDate.setTimeInMillis(timestamp);

        return today.get(Calendar.YEAR) == orderDate.get(Calendar.YEAR)
                && today.get(Calendar.DAY_OF_YEAR)
                == orderDate.get(Calendar.DAY_OF_YEAR);
    }

    // ------------------------------------------------
    // STATISTICS
    // ------------------------------------------------

    private void updateStatistics() {

        int total = 0;
        int pending = 0;
        int preparing = 0;
        int ready = 0;
        int completed = 0;
        double revenue = 0;

        for (OrderData.CafeOrder order : OrderData.orders) {

            if (order == null || order.status == null) continue;

            if (order.status.equalsIgnoreCase(OrderData.CANCELLED)) continue;

            if (!showAllOrders && !isToday(order.createdAt)) continue;

            total++;

            if (order.status.equalsIgnoreCase(OrderData.PENDING)) {
                pending++;
            } else if (order.status.equalsIgnoreCase(OrderData.PREPARING)) {
                preparing++;
            } else if (order.status.equalsIgnoreCase(OrderData.READY)) {
                ready++;
            } else if (order.status.equalsIgnoreCase(OrderData.COMPLETED)) {
                completed++;
            }

            if (OrderData.PAID.equals(order.paymentStatus)) {
                if (showAllOrders || isToday(order.paidAt)) {
                    revenue += order.total;
                }
            }
        }

        setText(R.id.txtTotalOrders, String.valueOf(total));
        setText(R.id.txtPendingOrders, String.valueOf(pending));
        setText(R.id.txtPreparingOrders, String.valueOf(preparing));
        setText(R.id.txtReadyOrders, String.valueOf(ready));
        setText(R.id.txtCompletedOrders, String.valueOf(completed));

        setText(R.id.txtOrdersRevenue,
                String.format(Locale.getDefault(), "Rs. %,.0f", revenue));

        setText(R.id.txtOrdersCompleted, String.valueOf(completed));
        setText(R.id.txtOrdersPending, String.valueOf(pending));
    }

    private void setText(int viewId, String value) {
        TextView textView = findViewById(viewId);
        if (textView != null) textView.setText(value);
    }

    // ------------------------------------------------
    // ORDER CARD
    // ------------------------------------------------

    private View createOrderCard(
            OrderData.CafeOrder order, int orderNumber) {

        LinearLayout card = new LinearLayout(this);
        card.setOrientation(LinearLayout.HORIZONTAL);
        card.setGravity(Gravity.CENTER_VERTICAL);
        card.setPadding(dp(10), dp(12), dp(10), dp(12));
        card.setBackground(roundedWithStroke("#FFFAF4", 17, "#E8C9A8"));
        card.setElevation(dp(3));

        LinearLayout.LayoutParams cardParams =
                new LinearLayout.LayoutParams(-1, -2);
        cardParams.bottomMargin = dp(12);
        card.setLayoutParams(cardParams);

        ImageView productImage = new ImageView(this);
        productImage.setScaleType(ImageView.ScaleType.CENTER_CROP);
        productImage.setBackground(rounded("#F1DFC9", 12));
        productImage.setClipToOutline(true);

        int imageResource = getProductImage(order);

        productImage.setImageResource(imageResource != 0
                ? imageResource : android.R.drawable.ic_menu_gallery);

        LinearLayout.LayoutParams imageParams =
                new LinearLayout.LayoutParams(dp(55), dp(55));
        imageParams.setMarginEnd(dp(10));
        card.addView(productImage, imageParams);

        LinearLayout details = new LinearLayout(this);
        details.setOrientation(LinearLayout.VERTICAL);

        card.addView(details,
                new LinearLayout.LayoutParams(0, -2, 1));

        details.addView(createText(
                "Order #" + orderNumber, 13, TEXT, true));

        TextView table = createText(
                order.tableName == null ? "Unknown Table" : order.tableName,
                11, "#A36C42", true);
        addTopMargin(details, table, 4);

        SimpleDateFormat dateFormat =
                new SimpleDateFormat("dd MMM, hh:mm a", Locale.getDefault());

        TextView date = createText(
                dateFormat.format(new Date(order.createdAt)),
                10, SECONDARY, false);
        addTopMargin(details, date, 4);

        TextView items = createText(
                getItemsSummary(order), 10, TEXT, false);
        items.setMaxLines(2);
        addTopMargin(details, items, 4);

        LinearLayout right = new LinearLayout(this);
        right.setOrientation(LinearLayout.VERTICAL);
        right.setGravity(Gravity.CENTER);

        LinearLayout.LayoutParams rightParams =
                new LinearLayout.LayoutParams(dp(100), -2);
        rightParams.setMarginStart(dp(4));
        card.addView(right, rightParams);

        TextView price = createText(
                String.format(Locale.getDefault(), "Rs. %,.0f", order.total),
                10, BROWN, true);
        price.setGravity(Gravity.CENTER);
        price.setPadding(dp(5), dp(7), dp(5), dp(7));
        price.setBackground(rounded("#F3E2CF", 9));
        price.setMaxWidth(dp(100));
        right.addView(price);

        TextView status = createText(
                order.status, 9, "#FFFFFF", true);
        status.setGravity(Gravity.CENTER);
        status.setPadding(dp(8), dp(5), dp(8), dp(5));
        status.setBackground(rounded(
                colorToHex(getStatusColor(order.status)), 20));

        LinearLayout.LayoutParams statusParams =
                new LinearLayout.LayoutParams(-2, -2);
        statusParams.topMargin = dp(7);
        right.addView(status, statusParams);

        boolean paid = OrderData.PAID.equals(order.paymentStatus);

        TextView paymentStatus = createText(
                paid ? "PAID" : "UNPAID",
                9, paid ? "#638B48" : "#B87925", true);

        LinearLayout.LayoutParams paymentParams =
                new LinearLayout.LayoutParams(-2, -2);
        paymentParams.topMargin = dp(5);
        right.addView(paymentStatus, paymentParams);

        TextView arrow = createText("›", 27, BROWN, true);
        arrow.setGravity(Gravity.CENTER);

        LinearLayout.LayoutParams arrowParams =
                new LinearLayout.LayoutParams(-2, dp(28));
        arrowParams.topMargin = dp(2);
        right.addView(arrow, arrowParams);

        card.setOnClickListener(v -> showOrderDetails(order, orderNumber));

        return card;
    }

    // ------------------------------------------------
    // TEXT HELPERS
    // ------------------------------------------------

    private TextView createText(
            String value, int size, String color, boolean bold) {

        TextView textView = new TextView(this);
        textView.setText(value);
        textView.setTextSize(size);
        textView.setTextColor(Color.parseColor(color));

        if (bold) textView.setTypeface(null, Typeface.BOLD);

        return textView;
    }

    private void addTopMargin(
            LinearLayout parent, View child, int margin) {

        LinearLayout.LayoutParams params =
                new LinearLayout.LayoutParams(-1, -2);
        params.topMargin = dp(margin);
        parent.addView(child, params);
    }

    private GradientDrawable rounded(String color, int radius) {
        GradientDrawable drawable = new GradientDrawable();
        drawable.setColor(Color.parseColor(color));
        drawable.setCornerRadius(dp(radius));
        return drawable;
    }

    private GradientDrawable roundedWithStroke(
            String color, int radius, String stroke) {

        GradientDrawable drawable = rounded(color, radius);
        drawable.setStroke(dp(1), Color.parseColor(stroke));
        return drawable;
    }

    private void styleDialogWindow(AlertDialog dialog, int maxWidthDp) {

        if (dialog.getWindow() == null) return;

        dialog.getWindow().setBackgroundDrawableResource(
                android.R.color.transparent);

        dialog.getWindow().setLayout(
                Math.min(
                        getResources().getDisplayMetrics().widthPixels - dp(40),
                        dp(maxWidthDp)),
                -2);
    }

    // ------------------------------------------------
    // STATUS COLORS
    // ------------------------------------------------

    private int getStatusColor(String status) {

        if (status == null) return Color.GRAY;

        if (status.equalsIgnoreCase(OrderData.PENDING)) {
            return Color.parseColor("#E58B32");
        }

        if (status.equalsIgnoreCase(OrderData.PREPARING)) {
            return Color.parseColor("#B85C38");
        }

        if (status.equalsIgnoreCase(OrderData.READY)) {
            return Color.parseColor("#6D9655");
        }

        if (status.equalsIgnoreCase(OrderData.COMPLETED)) {
            return Color.parseColor(BROWN);
        }

        return Color.GRAY;
    }

    private String getStatusDescription(String status) {

        if (status == null) return "Order status information.";

        if (status.equalsIgnoreCase(OrderData.PENDING)) {
            return "New order received. Staff needs to start preparation.";
        }

        if (status.equalsIgnoreCase(OrderData.PREPARING)) {
            return "Kitchen staff are currently preparing this order.";
        }

        if (status.equalsIgnoreCase(OrderData.READY)) {
            return "Order is ready. Serving staff can deliver it.";
        }

        if (status.equalsIgnoreCase(OrderData.COMPLETED)) {
            return "Order has been delivered successfully.";
        }

        if (status.equalsIgnoreCase(OrderData.CANCELLED)) {
            return "This order has been cancelled.";
        }

        return "Order status information.";
    }

    private String getStatusBackground(String status) {

        if (OrderData.PENDING.equalsIgnoreCase(status)) return "#FFF1DC";
        if (OrderData.PREPARING.equalsIgnoreCase(status)) return "#F9E9E1";
        if (OrderData.READY.equalsIgnoreCase(status)) return "#EAF2E4";
        if (OrderData.COMPLETED.equalsIgnoreCase(status)) return "#F0E8E1";

        return "#F1EAE3";
    }

    // ------------------------------------------------
    // ITEMS SUMMARY
    // ------------------------------------------------

    private String getItemsSummary(OrderData.CafeOrder order) {

        if (order.items == null || order.items.isEmpty()) {
            return "No items";
        }

        StringBuilder result = new StringBuilder();

        for (Map.Entry<String, Integer> item : order.items.entrySet()) {

            if (result.length() > 0) result.append(", ");

            result.append(item.getKey())
                    .append(" x")
                    .append(item.getValue());
        }

        return result.toString();
    }

    // ------------------------------------------------
    // PRODUCT IMAGES
    // ------------------------------------------------

    private int getProductImage(OrderData.CafeOrder order) {

        if (order.items == null || order.items.isEmpty()) return 0;

        String firstItem = order.items.keySet().iterator()
                .next().toLowerCase(Locale.getDefault());

        String resourceName = null;

        if (firstItem.contains("cappuccino")) {
            resourceName = "item_cappuccino";
        } else if (firstItem.contains("cold coffee")) {
            resourceName = "item_cold_coffee";
        } else if (firstItem.contains("sandwich")) {
            resourceName = "item_club_sandwich";
        }

        if (resourceName == null) return 0;

        return getResources().getIdentifier(
                resourceName, "drawable", getPackageName());
    }

    // ------------------------------------------------
    // PREMIUM COMPACT ORDER DETAILS DIALOG
    // ------------------------------------------------

    private void showOrderDetails(
            OrderData.CafeOrder order, int orderNumber) {

        LinearLayout main = new LinearLayout(this);
        main.setOrientation(LinearLayout.VERTICAL);
        main.setPadding(dp(17), dp(13), dp(17), dp(14));
        main.setBackground(rounded("#FFF8EF", 24));

        // HEADER: ORDER INFORMATION + CLOSE BUTTON

        LinearLayout header = new LinearLayout(this);
        header.setGravity(Gravity.CENTER_VERTICAL);

        LinearLayout headerInfo = new LinearLayout(this);
        headerInfo.setOrientation(LinearLayout.VERTICAL);

        header.addView(headerInfo,
                new LinearLayout.LayoutParams(0, -2, 1));

        headerInfo.addView(createText(
                "Order #" + orderNumber, 24, BROWN, true));

        TextView table = createText(
                order.tableName == null ? "Unknown Table" : order.tableName,
                13, "#A36C42", true);
        addTopMargin(headerInfo, table, 2);

        SimpleDateFormat format = new SimpleDateFormat(
                "dd MMM yyyy  •  hh:mm a", Locale.getDefault());

        TextView date = createText(
                format.format(new Date(order.createdAt)),
                11, SECONDARY, false);
        addTopMargin(headerInfo, date, 3);

        // Compact status chip on the right

        TextView headerStatus = createText(
                order.status == null ? "Unknown" : order.status,
                10, colorToHex(getStatusColor(order.status)), true);

        headerStatus.setGravity(Gravity.CENTER);
        headerStatus.setPadding(dp(10), dp(7), dp(10), dp(7));
        headerStatus.setBackground(rounded(
                getStatusBackground(order.status), 20));

        LinearLayout.LayoutParams headerStatusParams =
                new LinearLayout.LayoutParams(-2, -2);
        headerStatusParams.setMarginStart(dp(6));
        header.addView(headerStatus, headerStatusParams);

        // Functional close icon

        TextView closeButton = createText("×", 27, BROWN, false);
        closeButton.setGravity(Gravity.CENTER);
        closeButton.setBackground(rounded("#F1E5D8", 30));
        closeButton.setClickable(true);
        closeButton.setFocusable(true);

        LinearLayout.LayoutParams closeParams =
                new LinearLayout.LayoutParams(dp(36), dp(36));
        closeParams.setMarginStart(dp(8));
        header.addView(closeButton, closeParams);

        main.addView(header);

        // CURRENT ORDER STATUS

        LinearLayout statusCard = new LinearLayout(this);
        statusCard.setOrientation(LinearLayout.VERTICAL);
        statusCard.setPadding(dp(12), dp(10), dp(12), dp(10));
        statusCard.setBackground(rounded(
                getStatusBackground(order.status), 13));

        LinearLayout.LayoutParams statusCardParams =
                new LinearLayout.LayoutParams(-1, -2);
        statusCardParams.topMargin = dp(12);
        main.addView(statusCard, statusCardParams);

        statusCard.addView(createText(
                "CURRENT ORDER STATUS", 9, SECONDARY, true));

        LinearLayout statusLine = new LinearLayout(this);
        statusLine.setGravity(Gravity.CENTER_VERTICAL);

        TextView statusDot = createText(
                "●", 12, colorToHex(getStatusColor(order.status)), true);
        statusLine.addView(statusDot);

        TextView statusValue = createText(
                order.status == null ? "Unknown" : order.status,
                15, colorToHex(getStatusColor(order.status)), true);

        LinearLayout.LayoutParams statusValueParams =
                new LinearLayout.LayoutParams(-2, -2);
        statusValueParams.setMarginStart(dp(7));
        statusLine.addView(statusValue, statusValueParams);

        LinearLayout.LayoutParams statusLineParams =
                new LinearLayout.LayoutParams(-1, -2);
        statusLineParams.topMargin = dp(4);
        statusCard.addView(statusLine, statusLineParams);

        TextView statusDescription = createText(
                getStatusDescription(order.status), 10, SECONDARY, false);

        addTopMargin(statusCard, statusDescription, 3);

        // INVOICE SECTION

        TextView invoiceHeading = createText(
                "INVOICE DETAILS", 12, BROWN, true);
        addTopMargin(main, invoiceHeading, 13);

        LinearLayout headerRow = new LinearLayout(this);
        headerRow.setGravity(Gravity.CENTER_VERTICAL);
        headerRow.setPadding(0, dp(8), 0, dp(7));

        headerRow.addView(createText(
                        "ITEM", 9, SECONDARY, true),
                new LinearLayout.LayoutParams(0, -2, 1.55f));

        TextView qtyHeader = createText("QTY", 9, SECONDARY, true);
        qtyHeader.setGravity(Gravity.CENTER);
        headerRow.addView(qtyHeader,
                new LinearLayout.LayoutParams(0, -2, 0.55f));

        TextView priceHeader = createText(
                "UNIT PRICE", 9, SECONDARY, true);
        priceHeader.setGravity(Gravity.END);
        headerRow.addView(priceHeader,
                new LinearLayout.LayoutParams(0, -2, 1.05f));

        TextView amountHeader = createText(
                "AMOUNT", 9, SECONDARY, true);
        amountHeader.setGravity(Gravity.END);
        headerRow.addView(amountHeader,
                new LinearLayout.LayoutParams(0, -2, 1.05f));

        addTopMargin(main, headerRow, 1);
        addDivider(main, "#DCC5AC");

        // Dynamic invoice rows

        if (order.items != null) {

            for (Map.Entry<String, Integer> item : order.items.entrySet()) {

                String itemName = item.getKey();
                int quantity = item.getValue() == null ? 0 : item.getValue();

                Integer unitPrice = order.itemPrices == null
                        ? null : order.itemPrices.get(itemName);

                String unitPriceText = unitPrice == null
                        ? "—"
                        : String.format(Locale.getDefault(), "%,.0f",
                        unitPrice.doubleValue());

                String amountText = unitPrice == null
                        ? "—"
                        : String.format(Locale.getDefault(), "%,.0f",
                        unitPrice.doubleValue() * quantity);

                LinearLayout itemRow = new LinearLayout(this);
                itemRow.setGravity(Gravity.CENTER_VERTICAL);
                itemRow.setPadding(0, dp(8), 0, dp(8));

                TextView name = createText(itemName, 11, TEXT, true);
                name.setMaxLines(2);

                itemRow.addView(name,
                        new LinearLayout.LayoutParams(0, -2, 1.55f));

                TextView qty = createText(
                        String.valueOf(quantity), 10, SECONDARY, false);
                qty.setGravity(Gravity.CENTER);

                itemRow.addView(qty,
                        new LinearLayout.LayoutParams(0, -2, 0.55f));

                TextView price = createText(
                        unitPriceText, 10, SECONDARY, false);
                price.setGravity(Gravity.END);

                itemRow.addView(price,
                        new LinearLayout.LayoutParams(0, -2, 1.05f));

                TextView amount = createText(
                        amountText, 10, TEXT, true);
                amount.setGravity(Gravity.END);

                itemRow.addView(amount,
                        new LinearLayout.LayoutParams(0, -2, 1.05f));

                main.addView(itemRow);
                addDivider(main, "#E8D7C4");
            }
        }

        // TOTAL AMOUNT

        LinearLayout totalCard = new LinearLayout(this);
        totalCard.setGravity(Gravity.CENTER_VERTICAL);
        totalCard.setPadding(dp(13), dp(11), dp(13), dp(11));
        totalCard.setBackground(rounded(BROWN, 13));

        LinearLayout.LayoutParams totalParams =
                new LinearLayout.LayoutParams(-1, -2);
        totalParams.topMargin = dp(11);
        main.addView(totalCard, totalParams);

        totalCard.addView(createText(
                        "TOTAL AMOUNT", 11, CREAM, true),
                new LinearLayout.LayoutParams(0, -2, 1));

        totalCard.addView(createText(
                String.format(Locale.getDefault(), "Rs. %,.0f", order.total),
                20, "#FFFFFF", true));

        // PAYMENT INFORMATION

        boolean isPaid = OrderData.PAID.equals(order.paymentStatus);
        boolean isFailed = order.paymentStatus != null &&
                order.paymentStatus.equalsIgnoreCase("Failed");

        String paymentColor = isPaid ? "#638B48"
                : isFailed ? "#B33A32" : "#B87925";

        String paymentBackground = isPaid ? "#EAF2E4"
                : isFailed ? "#FCEBE7" : "#FFF1DC";

        LinearLayout paymentCard = new LinearLayout(this);
        paymentCard.setOrientation(LinearLayout.VERTICAL);
        paymentCard.setPadding(dp(12), dp(10), dp(12), dp(10));
        paymentCard.setBackground(rounded(paymentBackground, 13));

        LinearLayout.LayoutParams paymentCardParams =
                new LinearLayout.LayoutParams(-1, -2);
        paymentCardParams.topMargin = dp(10);
        main.addView(paymentCard, paymentCardParams);

        LinearLayout paymentHeading = new LinearLayout(this);
        paymentHeading.setGravity(Gravity.CENTER_VERTICAL);

        paymentHeading.addView(createText(
                        "PAYMENT INFORMATION", 9, SECONDARY, true),
                new LinearLayout.LayoutParams(0, -2, 1));

        String methodIcon = getPaymentMethodIcon(order.paymentMethod);

        paymentHeading.addView(createText(
                methodIcon, 15, paymentColor, true));

        paymentCard.addView(paymentHeading);

        TextView paymentStatus = createText(
                "●  " + (isPaid ? "Paid" : isFailed ? "Failed" : "Pending"),
                14, paymentColor, true);
        addTopMargin(paymentCard, paymentStatus, 5);

        String methodText = isPaid
                ? "Method: " + safePaymentMethod(order.paymentMethod)
                : "Method: Not recorded";

        TextView paymentMethod = createText(
                methodText, 10, SECONDARY, false);
        addTopMargin(paymentCard, paymentMethod, 3);

        if (isPaid && order.paidAt > 0) {

            TextView paidDate = createText(
                    "Paid on: " + format.format(new Date(order.paidAt)),
                    10, SECONDARY, false);

            addTopMargin(paymentCard, paidDate, 3);
        }

        // ACTION BUTTONS: GENERATE BILL + RECORD PAYMENT

        LinearLayout actionRow = new LinearLayout(this);
        actionRow.setOrientation(LinearLayout.HORIZONTAL);

        LinearLayout.LayoutParams actionRowParams =
                new LinearLayout.LayoutParams(-1, -2);
        actionRowParams.topMargin = dp(11);
        main.addView(actionRow, actionRowParams);

        TextView billButton = createActionButton(
                "▤  GENERATE BILL", "#35180D", "#FFFFFF");

        actionRow.addView(billButton,
                new LinearLayout.LayoutParams(0, dp(44), 1));

        boolean isCancelled =
                OrderData.CANCELLED.equals(order.status);

        TextView paymentButton = createActionButton(
                isPaid ? "✓  PAYMENT RECORDED"
                        : isCancelled ? "ORDER CANCELLED"
                          : "✓  RECORD PAYMENT",
                isPaid || isCancelled ? "#A69B91" : "#F3E5D3",
                isPaid || isCancelled ? "#FFFFFF" : BROWN);

        GradientDrawable paymentButtonBackground =
                (GradientDrawable) paymentButton.getBackground();

        if (!isPaid && !isCancelled) {
            paymentButtonBackground.setStroke(
                    dp(1), Color.parseColor("#D7B998"));
        }

        LinearLayout.LayoutParams paymentButtonParams =
                new LinearLayout.LayoutParams(0, dp(44), 1);
        paymentButtonParams.setMarginStart(dp(8));

        actionRow.addView(paymentButton, paymentButtonParams);

        // Separate update-status dialog action

        TextView updateButton = createActionButton(
                "UPDATE ORDER STATUS  ›", "#F3E5D3", BROWN);

        GradientDrawable updateBackground =
                (GradientDrawable) updateButton.getBackground();
        updateBackground.setStroke(dp(1), Color.parseColor("#D7B998"));

        LinearLayout.LayoutParams updateParams =
                new LinearLayout.LayoutParams(-1, dp(39));
        updateParams.topMargin = dp(8);
        main.addView(updateButton, updateParams);

        // Scroll container: only scroll when content exceeds screen height

        ScrollView scrollView = new ScrollView(this);
        scrollView.setFillViewport(false);
        scrollView.setClipToPadding(false);
        scrollView.setVerticalScrollBarEnabled(false);
        scrollView.addView(main);

        AlertDialog dialog = new AlertDialog.Builder(this)
                .setView(scrollView)
                .create();

        closeButton.setOnClickListener(v -> dialog.dismiss());

        billButton.setOnClickListener(v ->
                showGeneratedBill(order, orderNumber));

        paymentButton.setOnClickListener(v -> {

            if (OrderData.PAID.equals(order.paymentStatus)) {
                Toast.makeText(this,
                        "Payment has already been recorded.",
                        Toast.LENGTH_SHORT).show();
                return;
            }

            if (OrderData.CANCELLED.equals(order.status)) {
                Toast.makeText(this,
                        "Cancelled orders cannot be paid.",
                        Toast.LENGTH_SHORT).show();
                return;
            }

            dialog.dismiss();
            showPaymentMethodDialog(order);
        });

        updateButton.setOnClickListener(v -> {
            dialog.dismiss();
            showStatusOptions(order);
        });

        dialog.show();

        if (dialog.getWindow() != null) {

            dialog.getWindow().setBackgroundDrawableResource(
                    android.R.color.transparent);

            int screenWidth =
                    getResources().getDisplayMetrics().widthPixels;

            int screenHeight =
                    getResources().getDisplayMetrics().heightPixels;

            int width = Math.min(screenWidth - dp(32), dp(520));
            int maxHeight = screenHeight - dp(150);

            // Measure the content and cap the dialog height.
            scrollView.measure(
                    View.MeasureSpec.makeMeasureSpec(
                            width - dp(34), View.MeasureSpec.EXACTLY),
                    View.MeasureSpec.makeMeasureSpec(
                            0, View.MeasureSpec.UNSPECIFIED));

            int desiredHeight = scrollView.getMeasuredHeight() + dp(20);
            int finalHeight = Math.min(desiredHeight, maxHeight);

            dialog.getWindow().setLayout(width, finalHeight);
        }
    }

    private void addDivider(LinearLayout parent, String color) {

        View divider = new View(this);
        divider.setBackgroundColor(Color.parseColor(color));

        parent.addView(divider,
                new LinearLayout.LayoutParams(-1, dp(1)));
    }

    private TextView createActionButton(
            String text, String background, String textColor) {

        TextView button = createText(text, 10, textColor, true);
        button.setGravity(Gravity.CENTER);
        button.setPadding(dp(5), dp(8), dp(5), dp(8));
        button.setBackground(rounded(background, 12));
        button.setClickable(true);
        button.setFocusable(true);
        return button;
    }

    private String safePaymentMethod(String method) {
        return method == null || method.trim().isEmpty()
                ? "Not specified" : method;
    }

    private String getPaymentMethodIcon(String method) {

        if (method == null) return "◉";

        if (method.equalsIgnoreCase(OrderData.CASH)) return "◉";
        if (method.equalsIgnoreCase(OrderData.CARD)) return "▣";
        if (method.equalsIgnoreCase(OrderData.MOBILE_WALLET)) return "◈";

        return "◉";
    }

    // ------------------------------------------------
    // GENERATED BILL PREVIEW
    // ------------------------------------------------

    private void showGeneratedBill(
            OrderData.CafeOrder order, int orderNumber) {

        LinearLayout main = new LinearLayout(this);
        main.setOrientation(LinearLayout.VERTICAL);
        main.setPadding(dp(20), dp(18), dp(20), dp(18));
        main.setBackground(rounded("#FFF8EF", 20));

        TextView title = createText("CAFÉ INVOICE", 22, BROWN, true);
        title.setGravity(Gravity.CENTER);
        main.addView(title);

        TextView number = createText(
                "Order #" + orderNumber, 13, SECONDARY, true);
        number.setGravity(Gravity.CENTER);
        addTopMargin(main, number, 6);

        SimpleDateFormat format = new SimpleDateFormat(
                "dd MMM yyyy  •  hh:mm a", Locale.getDefault());

        TextView orderInfo = createText(
                (order.tableName == null ? "Unknown Table" : order.tableName)
                        + "\n" + format.format(new Date(order.createdAt)),
                12, SECONDARY, false);
        orderInfo.setGravity(Gravity.CENTER);
        addTopMargin(main, orderInfo, 12);

        addDivider(main, "#DCC5AC");

        if (order.items != null) {

            for (Map.Entry<String, Integer> item : order.items.entrySet()) {

                String itemName = item.getKey();
                int quantity = item.getValue() == null ? 0 : item.getValue();

                Integer price = order.itemPrices == null
                        ? null : order.itemPrices.get(itemName);

                String amount = price == null
                        ? "Price unavailable"
                        : String.format(Locale.getDefault(),
                        "Rs. %,.0f", price.doubleValue() * quantity);

                LinearLayout row = new LinearLayout(this);
                row.setGravity(Gravity.CENTER_VERTICAL);
                row.setPadding(0, dp(10), 0, dp(10));

                row.addView(createText(
                                itemName + "  x " + quantity,
                                12, TEXT, true),
                        new LinearLayout.LayoutParams(0, -2, 1));

                TextView amountText = createText(
                        amount, 11, BROWN, true);
                amountText.setGravity(Gravity.END);
                row.addView(amountText);

                main.addView(row);
            }
        }

        LinearLayout totalCard = new LinearLayout(this);
        totalCard.setGravity(Gravity.CENTER_VERTICAL);
        totalCard.setPadding(dp(14), dp(13), dp(14), dp(13));
        totalCard.setBackground(rounded(BROWN, 13));

        LinearLayout.LayoutParams totalParams =
                new LinearLayout.LayoutParams(-1, -2);
        totalParams.topMargin = dp(12);
        main.addView(totalCard, totalParams);

        totalCard.addView(createText(
                        "TOTAL", 13, CREAM, true),
                new LinearLayout.LayoutParams(0, -2, 1));

        totalCard.addView(createText(
                String.format(Locale.getDefault(), "Rs. %,.0f", order.total),
                16, "#FFFFFF", true));

        TextView paymentInfo = createText(
                OrderData.PAID.equals(order.paymentStatus)
                        ? "Payment: Paid (" + safePaymentMethod(order.paymentMethod) + ")"
                        : "Payment: UNPAID",
                12,
                OrderData.PAID.equals(order.paymentStatus)
                        ? "#638B48" : "#C17A27",
                true);

        paymentInfo.setGravity(Gravity.CENTER);
        addTopMargin(main, paymentInfo, 14);

        TextView note = createText(
                "Thank you for visiting!", 12, SECONDARY, false);
        note.setGravity(Gravity.CENTER);
        addTopMargin(main, note, 8);

        AlertDialog dialog = new AlertDialog.Builder(this)
                .setView(main)
                .setPositiveButton("Close", null)
                .create();

        dialog.show();

        if (dialog.getWindow() != null) {
            dialog.getWindow().setBackgroundDrawableResource(
                    android.R.color.transparent);
            styleDialogWindow(dialog, 380);
        }
    }

    // ------------------------------------------------
    // PAYMENT METHOD AND CONFIRMATION
    // ------------------------------------------------


    private void showPaymentMethodDialog(OrderData.CafeOrder order) {

        // Prevent duplicate or invalid payments
        if (order == null ||
                OrderData.PAID.equals(order.paymentStatus) ||
                OrderData.CANCELLED.equals(order.status)) {

            Toast.makeText(
                    this,
                    "Payment cannot be recorded for this order.",
                    Toast.LENGTH_SHORT
            ).show();

            refreshOrders();
            return;
        }

        final String[] methods = {
                OrderData.CASH,
                OrderData.CARD,
                OrderData.MOBILE_WALLET
        };

        final String[] selectedMethod = {OrderData.CASH};

        LinearLayout main = new LinearLayout(this);
        main.setOrientation(LinearLayout.VERTICAL);
        main.setPadding(dp(20), dp(17), dp(20), dp(18));

        GradientDrawable background = new GradientDrawable();
        background.setColor(Color.parseColor("#FFF8EF"));
        background.setCornerRadius(dp(22));
        main.setBackground(background);

        // HEADER
        LinearLayout header = new LinearLayout(this);
        header.setGravity(Gravity.CENTER_VERTICAL);

        header.addView(
                createText(
                        "Record Payment",
                        21,
                        BROWN,
                        true
                ),
                new LinearLayout.LayoutParams(0, -2, 1)
        );

        TextView closeButton = createText(
                "×",
                29,
                SECONDARY,
                false
        );

        closeButton.setGravity(Gravity.CENTER);
        closeButton.setBackgroundColor(Color.TRANSPARENT);
        closeButton.setClickable(true);
        closeButton.setFocusable(true);

        header.addView(
                closeButton,
                new LinearLayout.LayoutParams(dp(35), dp(35))
        );

        main.addView(header);

        TextView subtitle = createText(
                "Select how the customer paid for this order.",
                12,
                SECONDARY,
                false
        );

        LinearLayout.LayoutParams subtitleParams =
                new LinearLayout.LayoutParams(-1, -2);
        subtitleParams.topMargin = dp(5);
        main.addView(subtitle, subtitleParams);

        // ORDER SUMMARY CARD
        LinearLayout summaryCard = new LinearLayout(this);
        summaryCard.setOrientation(LinearLayout.VERTICAL);
        summaryCard.setPadding(dp(14), dp(12), dp(14), dp(12));

        GradientDrawable summaryBackground = new GradientDrawable();
        summaryBackground.setColor(Color.parseColor("#F3E5D3"));
        summaryBackground.setCornerRadius(dp(14));
        summaryCard.setBackground(summaryBackground);

        LinearLayout.LayoutParams summaryParams =
                new LinearLayout.LayoutParams(-1, -2);
        summaryParams.topMargin = dp(17);
        main.addView(summaryCard, summaryParams);

        summaryCard.addView(createText(
                "ORDER PAYMENT",
                10,
                SECONDARY,
                true
        ));

        summaryCard.addView(createText(
                order.tableName == null
                        ? "Unknown Table"
                        : order.tableName,
                13,
                TEXT,
                true
        ));

        LinearLayout.LayoutParams amountParams =
                new LinearLayout.LayoutParams(-1, -2);
        amountParams.topMargin = dp(8);

        TextView amount = createText(
                String.format(
                        Locale.getDefault(),
                        "Rs. %,.0f",
                        order.total
                ),
                23,
                BROWN,
                true
        );

        summaryCard.addView(amount, amountParams);

        // PAYMENT METHOD HEADING
        TextView methodHeading = createText(
                "SELECT PAYMENT METHOD",
                11,
                BROWN,
                true
        );

        LinearLayout.LayoutParams methodHeadingParams =
                new LinearLayout.LayoutParams(-1, -2);
        methodHeadingParams.topMargin = dp(20);

        main.addView(methodHeading, methodHeadingParams);

        // PAYMENT METHOD OPTIONS
        int[] icons = {
                R.drawable.ic_payment_cash,
                R.drawable.ic_payment_card,
                R.drawable.ic_payment_wallet
        };
        LinearLayout[] optionLayouts = new LinearLayout[methods.length];
        TextView[] checkMarks = new TextView[methods.length];

        for (int i = 0; i < methods.length; i++) {

            final int index = i;

            LinearLayout option = new LinearLayout(this);
            option.setOrientation(LinearLayout.HORIZONTAL);
            option.setGravity(Gravity.CENTER_VERTICAL);
            option.setPadding(dp(13), dp(11), dp(13), dp(11));

            GradientDrawable optionBackground = new GradientDrawable();
            optionBackground.setColor(
                    Color.parseColor(i == 0 ? "#F3E5D3" : "#FFFCF7")
            );
            optionBackground.setCornerRadius(dp(13));
            optionBackground.setStroke(
                    dp(1),
                    Color.parseColor(i == 0 ? "#C69A70" : "#E8D7C4")
            );

            option.setBackground(optionBackground);
            option.setClickable(true);
            option.setFocusable(true);

            ImageView icon = new ImageView(this);

            icon.setImageResource(icons[i]);
            icon.setScaleType(ImageView.ScaleType.CENTER_INSIDE);
            icon.setPadding(dp(9), dp(9), dp(9), dp(9));
            icon.setColorFilter(Color.parseColor(BROWN));

            GradientDrawable iconBackground = new GradientDrawable();
            iconBackground.setColor(Color.parseColor("#EEDBC5"));
            iconBackground.setCornerRadius(dp(10));

            icon.setBackground(iconBackground);

            option.addView(
                    icon,
                    new LinearLayout.LayoutParams(dp(39), dp(39))
            );

            TextView methodName = createText(
                    methods[i],
                    14,
                    TEXT,
                    true
            );

            LinearLayout.LayoutParams nameParams =
                    new LinearLayout.LayoutParams(0, -2, 1);

            nameParams.setMarginStart(dp(12));
            option.addView(methodName, nameParams);

            TextView check = createText(
                    "✓",
                    17,
                    "#638B48",
                    true
            );

            check.setGravity(Gravity.CENTER);
            check.setVisibility(i == 0 ? View.VISIBLE : View.GONE);

            option.addView(
                    check,
                    new LinearLayout.LayoutParams(dp(25), dp(25))
            );

            optionLayouts[i] = option;
            checkMarks[i] = check;

            LinearLayout.LayoutParams optionParams =
                    new LinearLayout.LayoutParams(-1, -2);

            optionParams.topMargin = dp(9);
            main.addView(option, optionParams);

            option.setOnClickListener(v -> {

                selectedMethod[0] = methods[index];

                for (int j = 0; j < optionLayouts.length; j++) {

                    boolean selected = j == index;

                    GradientDrawable newBackground =
                            new GradientDrawable();

                    newBackground.setColor(
                            Color.parseColor(
                                    selected ? "#F3E5D3" : "#FFFCF7"
                            )
                    );

                    newBackground.setCornerRadius(dp(13));

                    newBackground.setStroke(
                            dp(1),
                            Color.parseColor(
                                    selected ? "#C69A70" : "#E8D7C4"
                            )
                    );

                    optionLayouts[j].setBackground(newBackground);

                    checkMarks[j].setVisibility(
                            selected ? View.VISIBLE : View.GONE
                    );
                }
            });
        }

        // PAYMENT CONFIRMATION NOTE
        TextView note = createText(
                "Only confirm after receiving the customer's payment.",
                11,
                SECONDARY,
                false
        );

        LinearLayout.LayoutParams noteParams =
                new LinearLayout.LayoutParams(-1, -2);

        noteParams.topMargin = dp(14);
        main.addView(note, noteParams);

        // ACTION BUTTONS
        LinearLayout buttons = new LinearLayout(this);
        buttons.setOrientation(LinearLayout.HORIZONTAL);

        LinearLayout.LayoutParams buttonsParams =
                new LinearLayout.LayoutParams(-1, -2);

        buttonsParams.topMargin = dp(19);
        main.addView(buttons, buttonsParams);

        TextView cancelButton = createText(
                "Cancel",
                13,
                BROWN,
                true
        );

        cancelButton.setGravity(Gravity.CENTER);

        GradientDrawable cancelBackground = new GradientDrawable();
        cancelBackground.setColor(Color.parseColor("#F3E5D3"));
        cancelBackground.setCornerRadius(dp(12));

        cancelButton.setBackground(cancelBackground);

        buttons.addView(
                cancelButton,
                new LinearLayout.LayoutParams(0, dp(48), 1)
        );

        TextView confirmButton = createText(
                "Confirm Payment",
                13,
                "#FFFFFF",
                true
        );

        confirmButton.setGravity(Gravity.CENTER);

        GradientDrawable confirmBackground = new GradientDrawable();
        confirmBackground.setColor(Color.parseColor(BROWN));
        confirmBackground.setCornerRadius(dp(12));

        confirmButton.setBackground(confirmBackground);

        LinearLayout.LayoutParams confirmParams =
                new LinearLayout.LayoutParams(0, dp(48), 1);

        confirmParams.setMarginStart(dp(10));

        buttons.addView(confirmButton, confirmParams);

        // CREATE DIALOG
        AlertDialog dialog = new AlertDialog.Builder(this)
                .setView(main)
                .create();

        closeButton.setOnClickListener(v -> dialog.dismiss());
        cancelButton.setOnClickListener(v -> dialog.dismiss());

        confirmButton.setOnClickListener(v -> {

            if (OrderData.PAID.equals(order.paymentStatus)) {

                dialog.dismiss();

                Toast.makeText(
                        this,
                        "Payment has already been recorded.",
                        Toast.LENGTH_SHORT
                ).show();

                refreshOrders();
                return;
            }

            boolean success = OrderData.recordPayment(
                    order,
                    selectedMethod[0]
            );

            dialog.dismiss();

            if (success) {
                if (order.id != null && !order.id.isEmpty()) {
                    ApiClient.recordOrderPayment(order.id, selectedMethod[0], null);
                }

                Toast.makeText(
                        this,
                        "Payment recorded successfully!",
                        Toast.LENGTH_LONG
                ).show();

            } else {

                Toast.makeText(
                        this,
                        "Payment could not be recorded.",
                        Toast.LENGTH_LONG
                ).show();
            }

            refreshOrders();
        });

        dialog.show();

        if (dialog.getWindow() != null) {

            dialog.getWindow().setBackgroundDrawableResource(
                    android.R.color.transparent
            );

            dialog.getWindow().setLayout(
                    Math.min(
                            getResources().getDisplayMetrics().widthPixels
                                    - dp(40),
                            dp(390)
                    ),
                    -2
            );
        }
    }


    // ------------------------------------------------
    // SEPARATE UPDATE STATUS DIALOG
    // ------------------------------------------------

    private void showStatusOptions(OrderData.CafeOrder order) {

        LinearLayout main = new LinearLayout(this);
        main.setOrientation(LinearLayout.VERTICAL);
        main.setPadding(dp(20), dp(16), dp(20), dp(16));
        main.setBackground(rounded("#FFF8EF", 22));

        TextView heading = createText(
                "Update Order Status", 21, BROWN, true);
        main.addView(heading);

        TextView subtitle = createText(
                (order.tableName == null ? "Unknown Table" : order.tableName)
                        + "  •  Select a new status",
                12, SECONDARY, false);
        addTopMargin(main, subtitle, 6);

        LinearLayout currentCard = new LinearLayout(this);
        currentCard.setOrientation(LinearLayout.VERTICAL);
        currentCard.setPadding(dp(14), dp(12), dp(14), dp(12));
        currentCard.setBackground(rounded("#F3E5D3", 14));
        addTopMargin(main, currentCard, 18);

        currentCard.addView(createText(
                "CURRENT STATUS", 10, SECONDARY, true));

        TextView currentValue = createText(
                "●  " + order.status,
                16, colorToHex(getStatusColor(order.status)), true);
        addTopMargin(currentCard, currentValue, 6);

        TextView chooseHeading = createText(
                "SELECT NEW STATUS", 11, BROWN, true);
        addTopMargin(main, chooseHeading, 22);

        final AlertDialog[] dialogHolder = new AlertDialog[1];

        addStatusOption(main, OrderData.PENDING,
                "New order received and waiting for preparation.",
                "#E58B32", order, dialogHolder);

        addStatusOption(main, OrderData.PREPARING,
                "Kitchen staff are preparing this order.",
                "#B85C38", order, dialogHolder);

        addStatusOption(main, OrderData.READY,
                "Order is ready to be served to the customer.",
                "#6D9655", order, dialogHolder);

        addStatusOption(main, OrderData.COMPLETED,
                "Order has been delivered successfully.",
                "#35180D", order, dialogHolder);

        TextView cancelOption = createText(
                "✕   Cancel This Order", 13, "#B33A32", true);
        cancelOption.setGravity(Gravity.CENTER_VERTICAL);
        cancelOption.setPadding(dp(14), dp(13), dp(14), dp(13));
        cancelOption.setBackground(roundedWithStroke(
                "#FCEBE7", 13, "#EBC5BE"));

        cancelOption.setClickable(true);
        cancelOption.setFocusable(true);
        addTopMargin(main, cancelOption, 14);

        AlertDialog dialog = new AlertDialog.Builder(this)
                .setView(main)
                .setNegativeButton("Close", null)
                .create();
        dialogHolder[0] = dialog;

        cancelOption.setOnClickListener(v -> {
            dialog.dismiss();
            confirmCancellation(order);
        });

        dialog.show();

        if (dialog.getWindow() != null) {
            dialog.getWindow().setBackgroundDrawableResource(
                    android.R.color.transparent);
        }
    }

    // ------------------------------------------------
    // STATUS OPTIONS
    // ------------------------------------------------

    private void addStatusOption(
            LinearLayout container,
            String status,
            String description,
            String color,
            OrderData.CafeOrder order,
            AlertDialog[] dialogHolder) {

        LinearLayout option = new LinearLayout(this);
        option.setOrientation(LinearLayout.HORIZONTAL);
        option.setGravity(Gravity.CENTER_VERTICAL);
        option.setPadding(dp(13), dp(12), dp(13), dp(12));
        option.setBackground(roundedWithStroke(
                "#FFFCF7", 14, "#E8D7C4"));

        View indicator = new View(this);
        indicator.setBackground(rounded(color, 20));

        LinearLayout.LayoutParams indicatorParams =
                new LinearLayout.LayoutParams(dp(9), dp(38));
        indicatorParams.setMarginEnd(dp(12));
        option.addView(indicator, indicatorParams);

        LinearLayout textContainer = new LinearLayout(this);
        textContainer.setOrientation(LinearLayout.VERTICAL);

        option.addView(textContainer,
                new LinearLayout.LayoutParams(0, -2, 1));

        textContainer.addView(createText(
                status, 14, BROWN, true));

        TextView statusDescription = createText(
                description, 10, SECONDARY, false);
        addTopMargin(textContainer, statusDescription, 3);

        TextView arrow = createText("›", 25, color, true);
        arrow.setGravity(Gravity.CENTER);
        option.addView(arrow);

        LinearLayout.LayoutParams optionParams =
                new LinearLayout.LayoutParams(-1, -2);
        optionParams.topMargin = dp(9);
        container.addView(option, optionParams);

        option.setClickable(true);
        option.setFocusable(true);

        option.setOnClickListener(v -> {

            if (order.status != null &&
                    order.status.equalsIgnoreCase(status)) {

                Toast.makeText(this,
                        "Order is already " + status,
                        Toast.LENGTH_SHORT).show();
                return;
            }

            updateStatus(order, status);
            if (dialogHolder != null && dialogHolder[0] != null) {
                dialogHolder[0].dismiss();
            }
        });
    }

    // ------------------------------------------------
    // CANCEL ORDER CONFIRMATION
    // ------------------------------------------------

    private void confirmCancellation(OrderData.CafeOrder order) {

        LinearLayout main = new LinearLayout(this);
        main.setOrientation(LinearLayout.VERTICAL);
        main.setGravity(Gravity.CENTER_HORIZONTAL);
        main.setPadding(dp(22), dp(22), dp(22), dp(20));
        main.setBackground(rounded("#FFF8EF", 22));

        TextView warningIcon = createText("!", 25, "#B33A32", true);
        warningIcon.setGravity(Gravity.CENTER);
        warningIcon.setBackground(rounded("#FCEBE7", 40));

        LinearLayout.LayoutParams iconParams =
                new LinearLayout.LayoutParams(dp(58), dp(58));
        iconParams.gravity = Gravity.CENTER;
        main.addView(warningIcon, iconParams);

        TextView heading = createText(
                "Cancel This Order?", 21, BROWN, true);
        heading.setGravity(Gravity.CENTER);
        addTopMargin(main, heading, 15);

        TextView description = createText(
                "Are you sure you want to cancel this order? "
                        + "This action will remove it from active orders.",
                12, "#8B7565", false);
        description.setGravity(Gravity.CENTER);
        addTopMargin(main, description, 8);

        LinearLayout infoCard = new LinearLayout(this);
        infoCard.setOrientation(LinearLayout.VERTICAL);
        infoCard.setPadding(dp(15), dp(13), dp(15), dp(13));
        infoCard.setBackground(rounded("#F3E5D3", 14));
        addTopMargin(main, infoCard, 20);

        infoCard.addView(createText(
                "ORDER TABLE", 10, "#8B7565", true));

        TextView tableValue = createText(
                order.tableName == null ? "Unknown Table" : order.tableName,
                15, BROWN, true);
        addTopMargin(infoCard, tableValue, 5);

        TextView statusValue = createText(
                "Current Status: " + order.status,
                11, "#8B7565", false);
        addTopMargin(infoCard, statusValue, 5);

        LinearLayout buttons = new LinearLayout(this);
        buttons.setOrientation(LinearLayout.HORIZONTAL);
        addTopMargin(main, buttons, 22);

        TextView keepButton = createActionButton(
                "Keep Order", "#F3E5D3", BROWN);

        TextView cancelButton = createActionButton(
                "Cancel Order", "#B33A32", "#FFFFFF");

        buttons.addView(keepButton,
                new LinearLayout.LayoutParams(0, dp(48), 1));

        LinearLayout.LayoutParams cancelParams =
                new LinearLayout.LayoutParams(0, dp(48), 1);
        cancelParams.setMarginStart(dp(10));
        buttons.addView(cancelButton, cancelParams);

        AlertDialog dialog = new AlertDialog.Builder(this)
                .setView(main)
                .create();

        keepButton.setOnClickListener(v -> dialog.dismiss());

        cancelButton.setOnClickListener(v -> {
            dialog.dismiss();
            updateStatus(order, OrderData.CANCELLED);
        });

        dialog.show();

        if (dialog.getWindow() != null) {
            dialog.getWindow().setBackgroundDrawableResource(
                    android.R.color.transparent);
            styleDialogWindow(dialog, 380);
        }
    }

    // ------------------------------------------------
    // UPDATE STATUS
    // ------------------------------------------------

    private void updateStatus(
            OrderData.CafeOrder order, String newStatus) {

        OrderData.updateOrderStatus(order, newStatus);
        if (order != null && order.id != null && !order.id.isEmpty()) {
            ApiClient.updateOrderStatus(order.id, newStatus, null);
        }

        Toast.makeText(
                this,
                newStatus.equals(OrderData.CANCELLED)
                        ? "Order cancelled"
                        : "Order status updated to " + newStatus,
                Toast.LENGTH_SHORT
        ).show();

        refreshOrders();
    }

    // ------------------------------------------------
    // COLOR CONVERSION
    // ------------------------------------------------

    private String colorToHex(int color) {
        return String.format("#%06X", (0xFFFFFF & color));
    }

    // ------------------------------------------------
    // DP CONVERSION
    // ------------------------------------------------

    private int dp(int value) {
        return (int) (value * getResources()
                .getDisplayMetrics().density);
    }
}
