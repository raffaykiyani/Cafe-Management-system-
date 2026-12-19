package com.example.cafemanagement;

import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.os.Bundle;
import android.view.Gravity;
import android.view.View;
import android.widget.ArrayAdapter;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.Spinner;
import android.widget.TextView;
import android.widget.Toast;

import androidx.appcompat.app.AppCompatActivity;

import com.example.cafemanagement.api.ApiClient;

import org.json.JSONArray;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

public class NewOrderActivity extends AppCompatActivity {

    private static class OrderMenuItem {
        final String name;
        final int price;
        final String category;
        final String imageUrl;

        OrderMenuItem(String name, int price, String category, String imageUrl) {
            this.name = name;
            this.price = price;
            this.category = category == null ? "coffee" : category.trim().toLowerCase(Locale.ROOT);
            this.imageUrl = imageUrl == null ? "" : imageUrl.trim();
        }
    }

    private final List<OrderMenuItem> menuItems = new ArrayList<>();
    private final Map<String, Integer> prices = new LinkedHashMap<>();
    private final Map<String, Integer> cart = new LinkedHashMap<>();

    private Spinner spinnerTable;
    private LinearLayout layoutOrderMenuItems;
    private TextView txtNoOrderMenuItems;
    private TextView txtCartItems;
    private TextView txtTotal;
    private TextView btnClearCart;

    private TextView categoryAll;
    private TextView categoryCoffee;
    private TextView categoryTea;
    private TextView categorySnacks;
    private TextView categoryMeals;

    private String selectedCategory = "all";

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_new_order);

        TableData.initialize();
        seedDefaultMenuItems();

        initializeViews();
        setupCategoryFilters();
        populateTablesSpinner();
        renderMenuItems();
        updateCart();
        setupActions();
    }

    @Override
    protected void onResume() {
        super.onResume();
        syncTablesFromBackend();
        syncMenuFromBackend();
    }

    private void initializeViews() {
        spinnerTable = findViewById(R.id.spinnerTable);
        layoutOrderMenuItems = findViewById(R.id.layoutOrderMenuItems);
        txtNoOrderMenuItems = findViewById(R.id.txtNoOrderMenuItems);
        txtCartItems = findViewById(R.id.txtCartItems);
        txtTotal = findViewById(R.id.txtTotal);
        btnClearCart = findViewById(R.id.btnClearCart);

        categoryAll = findViewById(R.id.categoryAll);
        categoryCoffee = findViewById(R.id.categoryCoffee);
        categoryTea = findViewById(R.id.categoryTea);
        categorySnacks = findViewById(R.id.categorySnacks);
        categoryMeals = findViewById(R.id.categoryMeals);
    }

    private void seedDefaultMenuItems() {
        menuItems.clear();
        prices.clear();
        addMenuItemEntry(new OrderMenuItem("Cappuccino", 450, "coffee", "drawable://item_cappuccino"));
        addMenuItemEntry(new OrderMenuItem("Cold Coffee", 550, "coffee", "drawable://item_cold_coffee"));
        addMenuItemEntry(new OrderMenuItem("Club Sandwich", 650, "meals", "drawable://item_club_sandwich"));
    }

    private void addMenuItemEntry(OrderMenuItem item) {
        menuItems.add(item);
        prices.put(item.name, item.price);
    }

    private void setupCategoryFilters() {
        categoryAll.setOnClickListener(v -> selectCategory("all"));
        categoryCoffee.setOnClickListener(v -> selectCategory("coffee"));
        categoryTea.setOnClickListener(v -> selectCategory("tea"));
        categorySnacks.setOnClickListener(v -> selectCategory("snacks"));
        categoryMeals.setOnClickListener(v -> selectCategory("meals"));
        updateCategoryPillStyles();
    }

    private void selectCategory(String category) {
        selectedCategory = category;
        updateCategoryPillStyles();
        renderMenuItems();
    }

    private void updateCategoryPillStyles() {
        TextView[] pills = {
                categoryAll, categoryCoffee, categoryTea, categorySnacks, categoryMeals
        };
        String[] keys = {
                "all", "coffee", "tea", "snacks", "meals"
        };

        for (int i = 0; i < pills.length; i++) {
            boolean active = selectedCategory.equals(keys[i]);
            pills[i].setBackgroundResource(
                    active ? R.drawable.bg_order_filter_selected : R.drawable.bg_order_filter
            );
            pills[i].setTextColor(Color.parseColor(active ? "#FFF1DE" : "#70412B"));
            pills[i].setTypeface(null, active ? Typeface.BOLD : Typeface.NORMAL);
        }
    }

    private void populateTablesSpinner() {
        String previousSelection = spinnerTable.getSelectedItem() != null
                ? spinnerTable.getSelectedItem().toString()
                : null;

        List<String> tableNames = new ArrayList<>();
        tableNames.add("Select a Table");
        for (TableData.CafeTable table : TableData.tables) {
            if (table != null && table.name != null && !table.name.trim().isEmpty()) {
                tableNames.add(table.name.trim());
            }
        }

        ArrayAdapter<String> adapter = new ArrayAdapter<>(
                this,
                android.R.layout.simple_spinner_item,
                tableNames
        );
        adapter.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item);
        spinnerTable.setAdapter(adapter);

        if (previousSelection != null) {
            int idx = tableNames.indexOf(previousSelection);
            if (idx >= 0) {
                spinnerTable.setSelection(idx);
            }
        }
    }

    private void syncTablesFromBackend() {
        ApiClient.syncTables(new ApiClient.Callback<List<TableData.CafeTable>>() {
            @Override
            public void onSuccess(List<TableData.CafeTable> result) {
                if (!isFinishing() && !isDestroyed()) {
                    populateTablesSpinner();
                }
            }

            @Override
            public void onError(String message) {
                // Keep local TableData.tables fallback
            }
        });
    }

    private void syncMenuFromBackend() {
        ApiClient.fetchMenu(new ApiClient.Callback<JSONArray>() {
            @Override
            public void onSuccess(JSONArray items) {
                if (isFinishing() || isDestroyed()) return;
                if (items == null || items.length() == 0) {
                    return;
                }

                List<OrderMenuItem> loaded = new ArrayList<>();
                Map<String, Integer> loadedPrices = new LinkedHashMap<>();

                for (int i = 0; i < items.length(); i++) {
                    JSONObject obj = items.optJSONObject(i);
                    if (obj == null) continue;
                    if (!obj.optBoolean("available", true)) continue;

                    String name = obj.optString("name", "").trim();
                    int price = (int) Math.round(obj.optDouble("price", 0));
                    String category = obj.optString("category", "coffee");
                    String imageUrl = obj.optString("imageUrl", "");

                    if (!name.isEmpty() && price > 0) {
                        loaded.add(new OrderMenuItem(name, price, category, imageUrl));
                        loadedPrices.put(name, price);
                    }
                }

                if (!loaded.isEmpty()) {
                    menuItems.clear();
                    menuItems.addAll(loaded);
                    prices.clear();
                    prices.putAll(loadedPrices);

                    // Remove cart items that no longer exist on the menu
                    List<String> staleKeys = new ArrayList<>();
                    for (String key : cart.keySet()) {
                        if (!prices.containsKey(key)) {
                            staleKeys.add(key);
                        }
                    }
                    for (String stale : staleKeys) {
                        cart.remove(stale);
                    }

                    renderMenuItems();
                    updateCart();
                }
            }

            @Override
            public void onError(String message) {
                // Keep offline starter menu visible
            }
        });
    }

    private void renderMenuItems() {
        layoutOrderMenuItems.removeAllViews();

        int visibleCount = 0;
        for (OrderMenuItem item : menuItems) {
            boolean matches = selectedCategory.equals("all")
                    || selectedCategory.equals(item.category);
            if (!matches) continue;

            layoutOrderMenuItems.addView(createMenuItemCard(item));
            visibleCount++;
        }

        txtNoOrderMenuItems.setVisibility(visibleCount == 0 ? View.VISIBLE : View.GONE);
    }

    private View createMenuItemCard(OrderMenuItem item) {
        LinearLayout card = new LinearLayout(this);
        card.setOrientation(LinearLayout.HORIZONTAL);
        card.setGravity(Gravity.CENTER_VERTICAL);
        card.setBackgroundResource(R.drawable.bg_menu_card);
        card.setElevation(dp(2));
        card.setPadding(dp(11), dp(11), dp(11), dp(11));

        LinearLayout.LayoutParams cardParams = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
        );
        cardParams.bottomMargin = dp(10);
        card.setLayoutParams(cardParams);

        ImageView img = new ImageView(this);
        img.setScaleType(ImageView.ScaleType.CENTER_CROP);
        img.setBackgroundResource(R.drawable.bg_icon_badge);
        img.setClipToOutline(true);
        bindItemImage(img, item);
        card.addView(img, new LinearLayout.LayoutParams(dp(56), dp(56)));

        LinearLayout info = new LinearLayout(this);
        info.setOrientation(LinearLayout.VERTICAL);
        info.setPadding(dp(12), 0, dp(8), 0);
        card.addView(info, new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1));

        TextView txtName = new TextView(this);
        txtName.setText(item.name);
        txtName.setTextColor(Color.parseColor("#35180D"));
        txtName.setTextSize(15);
        txtName.setTypeface(null, Typeface.BOLD);
        info.addView(txtName);

        TextView txtPrice = new TextView(this);
        txtPrice.setText("Rs. " + item.price);
        txtPrice.setTextColor(Color.parseColor("#A66B35"));
        txtPrice.setTextSize(13);
        txtPrice.setTypeface(null, Typeface.BOLD);
        LinearLayout.LayoutParams priceParams = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
        );
        priceParams.topMargin = dp(3);
        info.addView(txtPrice, priceParams);

        int qtyInCart = cart.containsKey(item.name) ? cart.get(item.name) : 0;

        LinearLayout controls = new LinearLayout(this);
        controls.setOrientation(LinearLayout.HORIZONTAL);
        controls.setGravity(Gravity.CENTER_VERTICAL);

        if (qtyInCart > 0) {
            TextView btnMinus = createStepperButton("−", "#F3E5D3", "#35180D");
            btnMinus.setOnClickListener(v -> decrementItem(item.name));
            controls.addView(btnMinus, new LinearLayout.LayoutParams(dp(34), dp(34)));

            TextView txtQty = new TextView(this);
            txtQty.setText(String.valueOf(qtyInCart));
            txtQty.setTextColor(Color.parseColor("#35180D"));
            txtQty.setTextSize(14);
            txtQty.setTypeface(null, Typeface.BOLD);
            txtQty.setGravity(Gravity.CENTER);
            controls.addView(txtQty, new LinearLayout.LayoutParams(dp(28), dp(34)));

            TextView btnPlus = createStepperButton("+", "#35180D", "#FFF1DE");
            btnPlus.setOnClickListener(v -> addItem(item.name));
            controls.addView(btnPlus, new LinearLayout.LayoutParams(dp(34), dp(34)));
        } else {
            TextView btnAdd = createStepperButton("+ Add", "#35180D", "#FFF1DE");
            btnAdd.setTextSize(12);
            btnAdd.setOnClickListener(v -> addItem(item.name));
            controls.addView(btnAdd, new LinearLayout.LayoutParams(dp(86), dp(38)));
        }

        card.addView(controls);
        return card;
    }

    private TextView createStepperButton(String label, String bgHex, String textHex) {
        TextView btn = new TextView(this);
        btn.setText(label);
        btn.setTextColor(Color.parseColor(textHex));
        btn.setTextSize(16);
        btn.setTypeface(null, Typeface.BOLD);
        btn.setGravity(Gravity.CENTER);
        btn.setClickable(true);
        btn.setFocusable(true);

        GradientDrawable bg = new GradientDrawable();
        bg.setColor(Color.parseColor(bgHex));
        bg.setCornerRadius(dp(10));
        btn.setBackground(bg);
        return btn;
    }

    private void bindItemImage(ImageView imageView, OrderMenuItem item) {
        if (item.imageUrl.startsWith("drawable://")) {
            String resName = item.imageUrl.substring("drawable://".length());
            int resId = getResources().getIdentifier(resName, "drawable", getPackageName());
            if (resId != 0) {
                imageView.setImageResource(resId);
                return;
            }
        } else if (!item.imageUrl.isEmpty() && !item.imageUrl.startsWith("http")) {
            try {
                imageView.setImageURI(Uri.parse(item.imageUrl));
                if (imageView.getDrawable() != null) {
                    return;
                }
            } catch (Exception ignored) {
                // Fall back to built-in drawable
            }
        }

        String lower = item.name.toLowerCase(Locale.ROOT);
        if (lower.contains("cold coffee")) {
            imageView.setImageResource(R.drawable.item_cold_coffee);
        } else if (lower.contains("sandwich")) {
            imageView.setImageResource(R.drawable.item_club_sandwich);
        } else {
            imageView.setImageResource(R.drawable.item_cappuccino);
        }
    }

    private void setupActions() {
        findViewById(R.id.btnBack).setOnClickListener(v -> finish());

        btnClearCart.setOnClickListener(v -> {
            cart.clear();
            renderMenuItems();
            updateCart();
        });

        findViewById(R.id.btnPlaceOrder).setOnClickListener(v -> placeOrder());
    }

    private void placeOrder() {
        if (spinnerTable.getSelectedItem() == null) {
            Toast.makeText(this, "Please select a table", Toast.LENGTH_SHORT).show();
            return;
        }

        String selectedTable = spinnerTable.getSelectedItem().toString();
        if (selectedTable.equals("Select a Table")) {
            Toast.makeText(this, "Please select a table", Toast.LENGTH_SHORT).show();
            return;
        }

        if (cart.isEmpty()) {
            Toast.makeText(this, "Please add items first", Toast.LENGTH_SHORT).show();
            return;
        }

        int total = 0;
        Map<String, Integer> itemsCopy = new LinkedHashMap<>();
        Map<String, Integer> pricesCopy = new LinkedHashMap<>();

        for (Map.Entry<String, Integer> entry : cart.entrySet()) {
            String itemName = entry.getKey();
            int qty = entry.getValue() == null ? 0 : entry.getValue();
            int unitPrice = prices.containsKey(itemName) ? prices.get(itemName) : 0;
            if (qty > 0) {
                itemsCopy.put(itemName, qty);
                pricesCopy.put(itemName, unitPrice);
                total += qty * unitPrice;
            }
        }

        final int finalTotal = total;

        // Persist order to Python + Firebase backend (falls back to local cache if offline)
        ApiClient.createOrder(
                selectedTable,
                itemsCopy,
                pricesCopy,
                finalTotal,
                new ApiClient.Callback<OrderData.CafeOrder>() {
                    @Override
                    public void onSuccess(OrderData.CafeOrder created) {
                        if (isFinishing() || isDestroyed()) return;
                        Toast.makeText(NewOrderActivity.this,
                                "Order #" + created.orderNumber + " saved!\n"
                                        + "Table: " + selectedTable
                                        + "\nTotal: Rs. " + finalTotal,
                                Toast.LENGTH_LONG).show();
                        cart.clear();
                        renderMenuItems();
                        updateCart();
                        finish();
                    }

                    @Override
                    public void onError(String message) {
                        if (isFinishing() || isDestroyed()) return;
                        OrderData.orders.add(
                                new OrderData.CafeOrder(
                                        selectedTable,
                                        itemsCopy,
                                        finalTotal,
                                        pricesCopy
                                )
                        );
                        Toast.makeText(NewOrderActivity.this,
                                "Saved locally (Firebase offline)\n"
                                        + "Table: " + selectedTable
                                        + "\nTotal: Rs. " + finalTotal,
                                Toast.LENGTH_LONG).show();
                        cart.clear();
                        renderMenuItems();
                        updateCart();
                        finish();
                    }
                }
        );
    }

    private void addItem(String itemName) {
        int currentQuantity = cart.containsKey(itemName) ? cart.get(itemName) : 0;
        cart.put(itemName, currentQuantity + 1);
        renderMenuItems();
        updateCart();
    }

    private void decrementItem(String itemName) {
        int currentQuantity = cart.containsKey(itemName) ? cart.get(itemName) : 0;
        if (currentQuantity <= 1) {
            cart.remove(itemName);
        } else {
            cart.put(itemName, currentQuantity - 1);
        }
        renderMenuItems();
        updateCart();
    }

    private void updateCart() {
        if (cart.isEmpty()) {
            txtCartItems.setText("No items added yet");
            txtTotal.setText("Rs. 0");
            btnClearCart.setVisibility(View.GONE);
            return;
        }

        StringBuilder summary = new StringBuilder();
        int total = 0;

        for (Map.Entry<String, Integer> entry : cart.entrySet()) {
            String item = entry.getKey();
            int quantity = entry.getValue();
            int price = prices.containsKey(item) ? prices.get(item) : 0;
            int subtotal = quantity * price;
            total += subtotal;

            summary.append(item)
                    .append(" x ")
                    .append(quantity)
                    .append(" = Rs. ")
                    .append(subtotal)
                    .append("\n\n");
        }

        txtCartItems.setText(summary.toString().trim());
        txtTotal.setText("Rs. " + total);
        btnClearCart.setVisibility(View.VISIBLE);
    }

    private int dp(int value) {
        return (int) (value * getResources().getDisplayMetrics().density + 0.5f);
    }
}
