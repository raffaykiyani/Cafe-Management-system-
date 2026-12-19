
package com.example.cafemanagement;

import android.content.Intent;
import android.content.res.ColorStateList;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.os.Bundle;
import android.text.Editable;
import android.text.TextWatcher;
import android.text.InputType;
import android.view.Gravity;
import android.view.View;
import android.widget.ArrayAdapter;
import android.widget.Button;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.Spinner;
import android.widget.TextView;
import android.widget.Toast;

import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.appcompat.app.AlertDialog;
import androidx.appcompat.app.AppCompatActivity;

import com.example.cafemanagement.api.ApiClient;

import java.util.List;
import java.util.Locale;

public class ManageInventoryActivity extends AppCompatActivity {

    private LinearLayout layoutInventoryItems;
    private EditText edtInventorySearch;
    private TextView txtTotalItems;
    private TextView txtLowStock;
    private TextView txtInventoryValue;
    private TextView txtInventoryEmpty;

    // Premium coffee theme
    private final int COFFEE = Color.rgb(53, 24, 13);
    private final int DARK_COFFEE = Color.rgb(42, 18, 10);
    private final int BROWN = Color.rgb(112, 78, 57);
    private final int CREAM = Color.rgb(255, 248, 239);
    private final int BEIGE = Color.rgb(243, 229, 211);
    private final int MUTED = Color.rgb(128, 107, 91);
    private final int RED = Color.rgb(174, 58, 58);
    private final int AMBER = Color.rgb(190, 119, 35);
    private final int GREEN = Color.rgb(92, 116, 76);

    private ActivityResultLauncher<Intent> addInventoryLauncher;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_manage_inventory_activity);

        addInventoryLauncher = registerForActivityResult(
                new ActivityResultContracts.StartActivityForResult(),
                result -> {

                    if (result.getResultCode() == RESULT_OK
                            && result.getData() != null) {

                        Intent data = result.getData();

                        String name = data.getStringExtra("inventory_name");
                        String description = data.getStringExtra("inventory_description");
                        String unit = data.getStringExtra("inventory_unit");
                        String imageUrl = data.getStringExtra("inventory_image");

                        double quantity = data.getDoubleExtra(
                                "inventory_quantity", 0);

                        double price = data.getDoubleExtra(
                                "inventory_price", 0);

                        double minStock = data.getDoubleExtra(
                                "inventory_min_stock", 0);

                        InventoryData.InventoryItem newItem = new InventoryData.InventoryItem(
                                name,
                                quantity,
                                unit,
                                price,
                                minStock
                        );
                        newItem.description = description != null ? description : "";
                        newItem.imageUrl = imageUrl != null ? imageUrl : "";
                        InventoryData.items.add(newItem);

                        ApiClient.createInventoryItem(
                                name, description, quantity, unit, price, minStock, imageUrl,
                                new ApiClient.Callback<InventoryData.InventoryItem>() {
                                    @Override
                                    public void onSuccess(InventoryData.InventoryItem saved) {
                                        newItem.id = saved.id;
                                    }

                                    @Override
                                    public void onError(String message) {
                                    }
                                }
                        );

                        refreshInventory();
                    }
                }
        );

        initializeViews();
        setupListeners();
        refreshInventory();
    }

    @Override
    protected void onResume() {
        super.onResume();

        if (layoutInventoryItems != null) {
            refreshInventory();
            ApiClient.syncInventory(new ApiClient.Callback<List<InventoryData.InventoryItem>>() {
                @Override
                public void onSuccess(List<InventoryData.InventoryItem> result) {
                    if (!isFinishing() && !isDestroyed()) {
                        refreshInventory();
                    }
                }

                @Override
                public void onError(String message) {
                }
            });
        }
    }

    private void initializeViews() {

        layoutInventoryItems =
                findViewById(R.id.layoutInventoryItems);

        edtInventorySearch =
                findViewById(R.id.edtInventorySearch);

        txtTotalItems =
                findViewById(R.id.txtTotalItems);

        txtLowStock =
                findViewById(R.id.txtLowStock);

        txtInventoryValue =
                findViewById(R.id.txtInventoryValue);

        txtInventoryEmpty =
                findViewById(R.id.txtInventoryEmpty);
    }

    private void setupListeners() {

        findViewById(R.id.btnBackInventory)
                .setOnClickListener(v -> finish());

        View btnAddInv = findViewById(R.id.btnAddInventoryItem);
        if (!com.example.cafemanagement.api.SessionManager.getInstance(this).isAdmin()) {
            btnAddInv.setVisibility(View.GONE);
        }
        btnAddInv.setOnClickListener(v -> {

                    Intent intent = new Intent(
                            ManageInventoryActivity.this,
                            AddInventoryItemActivity.class
                    );

                    addInventoryLauncher.launch(intent);
                });

        edtInventorySearch.addTextChangedListener(
                new TextWatcher() {

                    @Override
                    public void beforeTextChanged(
                            CharSequence s,
                            int start,
                            int count,
                            int after) {
                    }

                    @Override
                    public void onTextChanged(
                            CharSequence s,
                            int start,
                            int before,
                            int count) {

                        displayInventory(s.toString());
                    }

                    @Override
                    public void afterTextChanged(Editable s) {
                    }
                }
        );
    }

    // Add and edit inventory item
    private void showInventoryDialog(
            InventoryData.InventoryItem existingItem,
            int position) {

        boolean isEditing = existingItem != null;

        LinearLayout form = new LinearLayout(this);
        form.setOrientation(LinearLayout.VERTICAL);
        form.setPadding(24, 12, 24, 8);

        EditText edtName =
                createInput("Ingredient / supply name");

        EditText edtQuantity =
                createNumberInput("Available quantity");

        EditText edtPrice =
                createNumberInput("Purchase price per unit");

        EditText edtMinimum =
                createNumberInput("Minimum stock level");

        Spinner spinnerUnit = new Spinner(this);

        String[] units = {
                "kg", "grams", "litres", "ml",
                "pieces", "bottles", "packs"
        };

        ArrayAdapter<String> adapter =
                new ArrayAdapter<>(
                        this,
                        android.R.layout.simple_spinner_item,
                        units
                );

        adapter.setDropDownViewResource(
                android.R.layout.simple_spinner_dropdown_item
        );

        spinnerUnit.setAdapter(adapter);

        if (isEditing) {

            edtName.setText(existingItem.name);

            edtQuantity.setText(
                    String.valueOf(existingItem.quantity));

            edtPrice.setText(
                    String.valueOf(existingItem.price));

            edtMinimum.setText(
                    String.valueOf(existingItem.minimumStock));

            for (int i = 0; i < units.length; i++) {

                if (units[i].equals(existingItem.unit)) {
                    spinnerUnit.setSelection(i);
                    break;
                }
            }
        }

        boolean isAdmin = com.example.cafemanagement.api.SessionManager.getInstance(this).isAdmin();
        if (isEditing && !isAdmin) {
            edtName.setEnabled(false);
            edtPrice.setEnabled(false);
            edtMinimum.setEnabled(false);
            spinnerUnit.setEnabled(false);
        }

        addFormLabel(form, "ITEM NAME");
        form.addView(edtName);

        addFormLabel(form, "AVAILABLE QUANTITY");
        form.addView(edtQuantity);

        addFormLabel(form, "UNIT");
        form.addView(spinnerUnit);

        addFormLabel(form, "PURCHASE PRICE PER UNIT (PKR)");
        form.addView(edtPrice);

        addFormLabel(form, "MINIMUM STOCK ALERT LEVEL");
        form.addView(edtMinimum);

        AlertDialog dialog = new AlertDialog.Builder(this)
                .setTitle(isEditing
                        ? "Edit Inventory Item"
                        : "Add Inventory Item")
                .setView(form)
                .setNegativeButton("Cancel", null)
                .setPositiveButton(
                        isEditing ? "Save Changes" : "Add Item",
                        null
                )
                .create();

        dialog.setOnShowListener(d -> {

            dialog.getButton(AlertDialog.BUTTON_POSITIVE)
                    .setTextColor(COFFEE);

            dialog.getButton(AlertDialog.BUTTON_POSITIVE)
                    .setTypeface(null, Typeface.BOLD);

            dialog.getButton(AlertDialog.BUTTON_NEGATIVE)
                    .setTextColor(MUTED);

            dialog.getButton(AlertDialog.BUTTON_NEGATIVE)
                    .setTypeface(null, Typeface.BOLD);

            dialog.getButton(AlertDialog.BUTTON_POSITIVE)
                    .setOnClickListener(v -> {

                        String name =
                                edtName.getText().toString().trim();

                        String quantityText =
                                edtQuantity.getText().toString().trim();

                        String priceText =
                                edtPrice.getText().toString().trim();

                        String minimumText =
                                edtMinimum.getText().toString().trim();

                        if (name.isEmpty()
                                || quantityText.isEmpty()
                                || priceText.isEmpty()
                                || minimumText.isEmpty()) {

                            Toast.makeText(
                                    this,
                                    "Please complete all fields.",
                                    Toast.LENGTH_SHORT
                            ).show();

                            return;
                        }

                        try {

                            double quantity =
                                    Double.parseDouble(quantityText);

                            double price =
                                    Double.parseDouble(priceText);

                            double minimum =
                                    Double.parseDouble(minimumText);

                            if (quantity < 0
                                    || price <= 0
                                    || minimum < 0) {

                                Toast.makeText(
                                        this,
                                        "Enter valid positive values.",
                                        Toast.LENGTH_SHORT
                                ).show();

                                return;
                            }

                            String unit =
                                    spinnerUnit.getSelectedItem().toString();

                            if (isEditing) {

                                existingItem.name = name;
                                existingItem.quantity = quantity;
                                existingItem.unit = unit;
                                existingItem.price = price;
                                existingItem.minimumStock = minimum;

                                ApiClient.updateInventoryItem(existingItem, null);

                                Toast.makeText(
                                        this,
                                        "Inventory item updated.",
                                        Toast.LENGTH_SHORT
                                ).show();

                            } else {

                                InventoryData.InventoryItem created =
                                        new InventoryData.InventoryItem(
                                                name,
                                                quantity,
                                                unit,
                                                price,
                                                minimum
                                        );
                                InventoryData.items.add(created);

                                ApiClient.createInventoryItem(
                                        name, "", quantity, unit, price, minimum, "",
                                        new ApiClient.Callback<InventoryData.InventoryItem>() {
                                            @Override
                                            public void onSuccess(InventoryData.InventoryItem saved) {
                                                created.id = saved.id;
                                            }

                                            @Override
                                            public void onError(String message) {
                                            }
                                        }
                                );

                                Toast.makeText(
                                        this,
                                        "Inventory item added.",
                                        Toast.LENGTH_SHORT
                                ).show();
                            }

                            refreshInventory();
                            dialog.dismiss();

                        } catch (NumberFormatException e) {

                            Toast.makeText(
                                    this,
                                    "Please enter valid numbers.",
                                    Toast.LENGTH_SHORT
                            ).show();
                        }
                    });
        });

        dialog.show();
    }

    private EditText createInput(String hint) {

        EditText editText = new EditText(this);

        editText.setHint(hint);
        editText.setSingleLine(true);
        editText.setTextSize(14);
        editText.setTextColor(COFFEE);
        editText.setHintTextColor(MUTED);

        return editText;
    }

    private EditText createNumberInput(String hint) {

        EditText editText = createInput(hint);

        editText.setInputType(
                InputType.TYPE_CLASS_NUMBER
                        | InputType.TYPE_NUMBER_FLAG_DECIMAL
        );

        return editText;
    }

    private void addFormLabel(
            LinearLayout parent,
            String label) {

        TextView textView = new TextView(this);

        textView.setText(label);
        textView.setTextColor(BROWN);
        textView.setTextSize(10);
        textView.setLetterSpacing(0.08f);
        textView.setTypeface(null, Typeface.BOLD);

        LinearLayout.LayoutParams params =
                new LinearLayout.LayoutParams(
                        LinearLayout.LayoutParams.MATCH_PARENT,
                        LinearLayout.LayoutParams.WRAP_CONTENT
                );

        params.topMargin = 14;
        params.bottomMargin = 4;

        parent.addView(textView, params);
    }

    // Update inventory statistics
    private void refreshInventory() {

        int lowStockCount =
                InventoryData.getLowStockCount();

        double totalValue = 0;

        for (InventoryData.InventoryItem item
                : InventoryData.items) {

            totalValue += item.quantity * item.price;
        }

        txtTotalItems.setText(
                String.valueOf(InventoryData.items.size()));

        txtLowStock.setText(
                String.valueOf(lowStockCount));

        txtInventoryValue.setText(
                String.format(
                        Locale.getDefault(),
                        "Rs. %,.0f",
                        totalValue
                )
        );

        displayInventory(
                edtInventorySearch.getText().toString()
        );
    }

    // Search and display inventory items
    private void displayInventory(String searchQuery) {

        layoutInventoryItems.removeAllViews();

        String query =
                searchQuery.trim().toLowerCase(Locale.ROOT);

        int visibleCount = 0;

        for (int i = 0; i < InventoryData.items.size(); i++) {

            InventoryData.InventoryItem item =
                    InventoryData.items.get(i);

            if (!item.name.toLowerCase(Locale.ROOT)
                    .contains(query)) {
                continue;
            }

            layoutInventoryItems.addView(
                    createInventoryCard(item, i)
            );

            visibleCount++;
        }

        txtInventoryEmpty.setVisibility(
                visibleCount == 0
                        ? View.VISIBLE
                        : View.GONE
        );

        if (InventoryData.items.isEmpty()) {

            txtInventoryEmpty.setText(
                    "Your inventory is empty.\n"
                            + "Add your first café supply to get started."
            );

        } else {

            txtInventoryEmpty.setText(
                    "No matching inventory items found."
            );
        }
    }

    // Premium coffee-themed inventory card
    private View createInventoryCard(
            InventoryData.InventoryItem item,
            int position) {

        LinearLayout card = new LinearLayout(this);

        card.setOrientation(LinearLayout.VERTICAL);
        card.setPadding(18, 17, 18, 16);

        card.setBackground(
                createCardBackground(CREAM, BEIGE, 20)
        );

        LinearLayout.LayoutParams cardParams =
                new LinearLayout.LayoutParams(
                        LinearLayout.LayoutParams.MATCH_PARENT,
                        LinearLayout.LayoutParams.WRAP_CONTENT
                );

        cardParams.bottomMargin = 14;

        card.setLayoutParams(cardParams);
        card.setElevation(3);

        LinearLayout topRow = new LinearLayout(this);

        topRow.setOrientation(LinearLayout.HORIZONTAL);
        topRow.setGravity(Gravity.CENTER_VERTICAL);

        LinearLayout details = new LinearLayout(this);
        details.setOrientation(LinearLayout.VERTICAL);

        LinearLayout.LayoutParams detailsParams =
                new LinearLayout.LayoutParams(
                        0,
                        LinearLayout.LayoutParams.WRAP_CONTENT,
                        1
                );

        TextView name = new TextView(this);

        name.setText(item.name);
        name.setTextColor(COFFEE);
        name.setTextSize(16);
        name.setTypeface(null, Typeface.BOLD);

        TextView quantity = new TextView(this);

        quantity.setText(
                String.format(
                        Locale.getDefault(),
                        "%.2f %s available",
                        item.quantity,
                        item.unit
                )
        );

        quantity.setTextColor(MUTED);
        quantity.setTextSize(12);
        quantity.setPadding(0, 6, 0, 0);

        details.addView(name);
        details.addView(quantity);

        topRow.addView(details, detailsParams);

        boolean critical = item.minimumStock > 0
                && item.quantity <= item.minimumStock * 0.5;

        boolean low = item.quantity <= item.minimumStock;

        TextView status = new TextView(this);

        status.setText(
                critical
                        ? "CRITICAL"
                        : low
                          ? "LOW STOCK"
                          : "IN STOCK"
        );

        status.setTextSize(9);
        status.setTypeface(null, Typeface.BOLD);
        status.setPadding(11, 8, 11, 8);

        status.setTextColor(
                critical ? RED : low ? AMBER : GREEN
        );

        status.setBackground(
                createRoundedBackground(
                        critical
                                ? Color.rgb(253, 232, 232)
                                : low
                                  ? Color.rgb(255, 244, 222)
                                  : Color.rgb(229, 237, 218),
                        20
                )
        );

        topRow.addView(status);
        card.addView(topRow);

        View divider = new View(this);

        divider.setBackgroundColor(
                Color.rgb(229, 216, 199)
        );

        LinearLayout.LayoutParams dividerParams =
                new LinearLayout.LayoutParams(
                        LinearLayout.LayoutParams.MATCH_PARENT,
                        1
                );

        dividerParams.topMargin = 14;
        dividerParams.bottomMargin = 12;

        card.addView(divider, dividerParams);

        TextView price = new TextView(this);

        price.setText(
                String.format(
                        Locale.getDefault(),
                        "Unit price: Rs. %,.2f     |     Stock value: Rs. %,.2f",
                        item.price,
                        item.quantity * item.price
                )
        );

        price.setTextColor(BROWN);
        price.setTextSize(11);

        card.addView(price);

        TextView minimum = new TextView(this);

        minimum.setText(
                String.format(
                        Locale.getDefault(),
                        "Minimum stock level: %.2f %s",
                        item.minimumStock,
                        item.unit
                )
        );

        minimum.setTextColor(MUTED);
        minimum.setTextSize(11);
        minimum.setPadding(0, 6, 0, 0);

        card.addView(minimum);

        LinearLayout actions = new LinearLayout(this);

        actions.setOrientation(LinearLayout.HORIZONTAL);
        actions.setGravity(Gravity.END);
        actions.setPadding(0, 13, 0, 0);

        Button editButton =
                createActionButton("Edit", COFFEE);

        boolean isAdmin = com.example.cafemanagement.api.SessionManager.getInstance(this).isAdmin();
        Button deleteButton =
                createActionButton(isAdmin ? "Delete" : "Shortage", isAdmin ? RED : Color.parseColor("#E58B32"));

        LinearLayout.LayoutParams actionParams =
                new LinearLayout.LayoutParams(100, 42);

        actionParams.setMarginStart(8);

        actions.addView(editButton, actionParams);
        actions.addView(deleteButton, actionParams);

        editButton.setOnClickListener(v ->
                showInventoryDialog(item, position)
        );

        deleteButton.setOnClickListener(v -> {
            if (isAdmin) {
                showDeleteConfirmation(item, position);
            } else {
                showReportShortageDialog(item);
            }
        });

        card.addView(actions);

        return card;
    }

    private Button createActionButton(
            String text,
            int color) {

        Button button = new Button(this);

        button.setText(text);
        button.setAllCaps(false);
        button.setTextSize(12);
        button.setTypeface(null, Typeface.BOLD);
        button.setTextColor(color);

        button.setBackgroundTintList(null);

        button.setBackground(
                createRoundedBackground(
                        color == RED
                                ? Color.rgb(253, 232, 232)
                                : BEIGE,
                        12
                )
        );

        return button;
    }

    private GradientDrawable createRoundedBackground(
            int color,
            int radius) {

        GradientDrawable drawable =
                new GradientDrawable();

        drawable.setColor(color);

        drawable.setCornerRadius(
                radius * getResources()
                        .getDisplayMetrics().density
        );

        return drawable;
    }

    private GradientDrawable createCardBackground(
            int fillColor,
            int strokeColor,
            int radius) {

        GradientDrawable drawable =
                new GradientDrawable();

        drawable.setColor(fillColor);

        drawable.setCornerRadius(
                radius * getResources()
                        .getDisplayMetrics().density
        );

        drawable.setStroke(
                (int) (1 * getResources()
                        .getDisplayMetrics().density),
                strokeColor
        );

        return drawable;
    }

    // Delete confirmation
    private void showDeleteConfirmation(
            InventoryData.InventoryItem item,
            int position) {

        AlertDialog dialog =
                new AlertDialog.Builder(this)
                        .setTitle("Delete Inventory Item")
                        .setMessage(
                                "Are you sure you want to delete "
                                        + item.name + "?"
                        )
                        .setNegativeButton(
                                "Cancel",
                                (d, which) -> d.dismiss()
                        )
                        .setPositiveButton(
                                "Delete",
                                (d, which) -> {

                                    InventoryData.items.remove(item);
                                    if (item.id != null && !item.id.isEmpty()) {
                                        ApiClient.deleteInventoryItem(item.id, null);
                                    }

                                    refreshInventory();

                                    Toast.makeText(
                                            this,
                                            "Inventory item deleted.",
                                            Toast.LENGTH_SHORT
                                    ).show();
                                }
                        )
                        .create();

        dialog.setOnShowListener(d -> {

            dialog.getButton(AlertDialog.BUTTON_POSITIVE)
                    .setTextColor(RED);

            dialog.getButton(AlertDialog.BUTTON_POSITIVE)
                    .setTypeface(null, Typeface.BOLD);

            dialog.getButton(AlertDialog.BUTTON_NEGATIVE)
                    .setTextColor(MUTED);
        });

        dialog.show();
    }

    private void showReportShortageDialog(InventoryData.InventoryItem item) {
        LinearLayout layout = new LinearLayout(this);
        layout.setOrientation(LinearLayout.VERTICAL);
        int pad = (int) (20 * getResources().getDisplayMetrics().density);
        layout.setPadding(pad, pad / 2, pad, 0);

        EditText edtReq = createNumberInput("Requested Restock Quantity (" + item.unit + ")");
        EditText edtNotes = new EditText(this);
        edtNotes.setHint("Notes (optional, e.g. damaged/expired/low)");
        layout.addView(edtReq);
        layout.addView(edtNotes);

        new AlertDialog.Builder(this)
                .setTitle("Report Shortage: " + item.name)
                .setView(layout)
                .setNegativeButton("Cancel", null)
                .setPositiveButton("Submit", (d, w) -> {
                    double reqQty = 0;
                    try {
                        reqQty = Double.parseDouble(edtReq.getText().toString().trim());
                    } catch (Exception ignored) {}
                    if (reqQty <= 0) reqQty = Math.max(1, item.minimumStock);
                    ApiClient.createShortageReport(
                            item.name,
                            item.quantity,
                            item.unit,
                            reqQty,
                            edtNotes.getText().toString().trim(),
                            new ApiClient.Callback<com.example.cafemanagement.admin.AdminModels.ShortageReport>() {
                                @Override
                                public void onSuccess(com.example.cafemanagement.admin.AdminModels.ShortageReport result) {
                                    Toast.makeText(ManageInventoryActivity.this,
                                            "Shortage report submitted.", Toast.LENGTH_SHORT).show();
                                }

                                @Override
                                public void onError(String message) {
                                    Toast.makeText(ManageInventoryActivity.this, message, Toast.LENGTH_SHORT).show();
                                }
                            }
                    );
                })
                .show();
    }
}
