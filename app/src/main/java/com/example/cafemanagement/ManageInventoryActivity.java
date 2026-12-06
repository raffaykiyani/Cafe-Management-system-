package com.example.cafemanagement;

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

import androidx.appcompat.app.AlertDialog;
import androidx.appcompat.app.AppCompatActivity;

import java.util.ArrayList;
import java.util.Locale;

public class ManageInventoryActivity extends AppCompatActivity {

    private final ArrayList<InventoryItem> inventoryItems = new ArrayList<>();

    private LinearLayout layoutInventoryItems;
    private EditText edtInventorySearch;
    private TextView txtTotalItems;
    private TextView txtLowStock;
    private TextView txtInventoryValue;
    private TextView txtInventoryEmpty;

    private final int TEAL = Color.rgb(7, 136, 121);
    private final int DARK_TEAL = Color.rgb(8, 116, 102);
    private final int DARK_TEXT = Color.rgb(32, 61, 52);
    private final int MUTED = Color.rgb(123, 141, 133);
    private final int RED = Color.rgb(174, 58, 58);
    private final int AMBER = Color.rgb(190, 119, 35);

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_manage_inventory_activity);

        initializeViews();
        setupListeners();
        refreshInventory();
    }

    private void initializeViews() {
        layoutInventoryItems = findViewById(R.id.layoutInventoryItems);
        edtInventorySearch = findViewById(R.id.edtInventorySearch);
        txtTotalItems = findViewById(R.id.txtTotalItems);
        txtLowStock = findViewById(R.id.txtLowStock);
        txtInventoryValue = findViewById(R.id.txtInventoryValue);
        txtInventoryEmpty = findViewById(R.id.txtInventoryEmpty);
    }

    private void setupListeners() {
        findViewById(R.id.btnBackInventory).setOnClickListener(v -> finish());

        findViewById(R.id.btnAddInventoryItem).setOnClickListener(
                v -> showInventoryDialog(null, -1)
        );

        edtInventorySearch.addTextChangedListener(new TextWatcher() {
            @Override
            public void beforeTextChanged(CharSequence s, int start, int count, int after) {
            }

            @Override
            public void onTextChanged(CharSequence s, int start, int before, int count) {
                displayInventory(s.toString());
            }

            @Override
            public void afterTextChanged(Editable s) {
            }
        });
    }

    // Inventory item model
    private static class InventoryItem {
        String name;
        String unit;
        double quantity;
        double price;
        double minimumStock;

        InventoryItem(String name, double quantity, String unit,
                      double price, double minimumStock) {
            this.name = name;
            this.quantity = quantity;
            this.unit = unit;
            this.price = price;
            this.minimumStock = minimumStock;
        }
    }

    // Add and edit inventory item
    private void showInventoryDialog(InventoryItem existingItem, int position) {

        boolean isEditing = existingItem != null;

        LinearLayout form = new LinearLayout(this);
        form.setOrientation(LinearLayout.VERTICAL);
        form.setPadding(24, 12, 24, 4);

        EditText edtName = createInput("Ingredient / supply name");
        EditText edtQuantity = createNumberInput("Available quantity");
        EditText edtPrice = createNumberInput("Purchase price per unit");
        EditText edtMinimum = createNumberInput("Minimum stock level");

        Spinner spinnerUnit = new Spinner(this);

        String[] units = {
                "kg", "grams", "litres", "ml", "pieces", "bottles", "packs"
        };

        ArrayAdapter<String> adapter = new ArrayAdapter<>(
                this,
                android.R.layout.simple_spinner_dropdown_item,
                units
        );

        spinnerUnit.setAdapter(adapter);

        if (isEditing) {
            edtName.setText(existingItem.name);
            edtQuantity.setText(String.valueOf(existingItem.quantity));
            edtPrice.setText(String.valueOf(existingItem.price));
            edtMinimum.setText(String.valueOf(existingItem.minimumStock));

            for (int i = 0; i < units.length; i++) {
                if (units[i].equals(existingItem.unit)) {
                    spinnerUnit.setSelection(i);
                    break;
                }
            }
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
                .setTitle(isEditing ? "Edit Inventory Item" : "Add Inventory Item")
                .setView(form)
                .setNegativeButton("Cancel", (d, which) -> d.dismiss())
                .setPositiveButton(isEditing ? "Save Changes" : "Add Item", null)
                .create();

        dialog.setOnShowListener(d -> {
            dialog.getButton(AlertDialog.BUTTON_POSITIVE).setTextColor(TEAL);
            dialog.getButton(AlertDialog.BUTTON_NEGATIVE).setTextColor(MUTED);

            dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(v -> {

                String name = edtName.getText().toString().trim();
                String quantityText = edtQuantity.getText().toString().trim();
                String priceText = edtPrice.getText().toString().trim();
                String minimumText = edtMinimum.getText().toString().trim();

                if (name.isEmpty() || quantityText.isEmpty()
                        || priceText.isEmpty() || minimumText.isEmpty()) {
                    Toast.makeText(this,
                            "Please complete all fields.",
                            Toast.LENGTH_SHORT).show();
                    return;
                }

                try {
                    double quantity = Double.parseDouble(quantityText);
                    double price = Double.parseDouble(priceText);
                    double minimum = Double.parseDouble(minimumText);

                    if (quantity < 0 || price <= 0 || minimum < 0) {
                        Toast.makeText(this,
                                "Enter valid positive values.",
                                Toast.LENGTH_SHORT).show();
                        return;
                    }

                    String unit = spinnerUnit.getSelectedItem().toString();

                    if (isEditing) {
                        existingItem.name = name;
                        existingItem.quantity = quantity;
                        existingItem.unit = unit;
                        existingItem.price = price;
                        existingItem.minimumStock = minimum;

                        Toast.makeText(this,
                                "Inventory item updated.",
                                Toast.LENGTH_SHORT).show();

                    } else {
                        inventoryItems.add(new InventoryItem(
                                name, quantity, unit, price, minimum
                        ));

                        Toast.makeText(this,
                                "Inventory item added.",
                                Toast.LENGTH_SHORT).show();
                    }

                    refreshInventory();
                    dialog.dismiss();

                } catch (NumberFormatException e) {
                    Toast.makeText(this,
                            "Please enter valid numbers.",
                            Toast.LENGTH_SHORT).show();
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
        editText.setTextColor(DARK_TEXT);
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

    private void addFormLabel(LinearLayout parent, String label) {
        TextView textView = new TextView(this);
        textView.setText(label);
        textView.setTextColor(DARK_TEAL);
        textView.setTextSize(10);
        textView.setTypeface(null, Typeface.BOLD);

        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
        );
        params.topMargin = 12;
        params.bottomMargin = 3;
        parent.addView(textView, params);
    }

    // Update dashboard statistics and inventory list
    private void refreshInventory() {
        int lowStockCount = 0;
        double totalValue = 0;

        for (InventoryItem item : inventoryItems) {
            if (item.quantity <= item.minimumStock) {
                lowStockCount++;
            }

            totalValue += item.quantity * item.price;
        }

        txtTotalItems.setText(String.valueOf(inventoryItems.size()));
        txtLowStock.setText(String.valueOf(lowStockCount));

        txtInventoryValue.setText(
                String.format(Locale.getDefault(), "Rs. %,.0f", totalValue)
        );

        displayInventory(edtInventorySearch.getText().toString());
    }

    // Search and display inventory cards
    private void displayInventory(String searchQuery) {
        layoutInventoryItems.removeAllViews();

        String query = searchQuery.trim().toLowerCase(Locale.ROOT);
        int visibleCount = 0;

        for (int i = 0; i < inventoryItems.size(); i++) {
            InventoryItem item = inventoryItems.get(i);

            if (!item.name.toLowerCase(Locale.ROOT).contains(query)) {
                continue;
            }

            layoutInventoryItems.addView(createInventoryCard(item, i));
            visibleCount++;
        }

        txtInventoryEmpty.setVisibility(
                visibleCount == 0 ? View.VISIBLE : View.GONE
        );

        if (inventoryItems.isEmpty()) {
            txtInventoryEmpty.setText(
                    "Your inventory is empty.\nAdd your first café supply to get started."
            );
        } else {
            txtInventoryEmpty.setText("No matching inventory items found.");
        }
    }

    // Create premium inventory item card
    private View createInventoryCard(InventoryItem item, int position) {

        LinearLayout card = new LinearLayout(this);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setPadding(16, 16, 16, 14);
        card.setBackground(createRoundedBackground(Color.WHITE, 18));

        LinearLayout.LayoutParams cardParams = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
        );
        cardParams.bottomMargin = 13;
        card.setLayoutParams(cardParams);
        card.setElevation(3);

        LinearLayout topRow = new LinearLayout(this);
        topRow.setOrientation(LinearLayout.HORIZONTAL);
        topRow.setGravity(Gravity.CENTER_VERTICAL);

        LinearLayout details = new LinearLayout(this);
        details.setOrientation(LinearLayout.VERTICAL);

        LinearLayout.LayoutParams detailsParams = new LinearLayout.LayoutParams(
                0, LinearLayout.LayoutParams.WRAP_CONTENT, 1
        );

        TextView name = new TextView(this);
        name.setText(item.name);
        name.setTextColor(DARK_TEXT);
        name.setTextSize(16);
        name.setTypeface(null, Typeface.BOLD);

        TextView quantity = new TextView(this);
        quantity.setText(
                String.format(Locale.getDefault(), "%.2f %s available",
                        item.quantity, item.unit)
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
        status.setText(critical ? "CRITICAL" : low ? "LOW STOCK" : "IN STOCK");
        status.setTextSize(9);
        status.setTypeface(null, Typeface.BOLD);
        status.setPadding(10, 7, 10, 7);
        status.setTextColor(critical ? RED : low ? AMBER : DARK_TEAL);
        status.setBackground(createRoundedBackground(
                critical ? Color.rgb(253, 232, 232)
                        : low ? Color.rgb(255, 244, 222)
                          : Color.rgb(220, 237, 231),
                20
        ));

        topRow.addView(status);
        card.addView(topRow);

        View divider = new View(this);
        divider.setBackgroundColor(Color.rgb(235, 241, 238));

        LinearLayout.LayoutParams dividerParams = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, 1
        );
        dividerParams.topMargin = 13;
        dividerParams.bottomMargin = 11;
        card.addView(divider, dividerParams);

        TextView price = new TextView(this);
        price.setText(String.format(Locale.getDefault(),
                "Unit price: Rs. %,.2f     |     Stock value: Rs. %,.2f",
                item.price, item.quantity * item.price));
        price.setTextColor(MUTED);
        price.setTextSize(11);
        card.addView(price);

        TextView minimum = new TextView(this);
        minimum.setText(String.format(Locale.getDefault(),
                "Minimum stock level: %.2f %s",
                item.minimumStock, item.unit));
        minimum.setTextColor(MUTED);
        minimum.setTextSize(11);
        minimum.setPadding(0, 5, 0, 0);
        card.addView(minimum);

        LinearLayout actions = new LinearLayout(this);
        actions.setOrientation(LinearLayout.HORIZONTAL);
        actions.setGravity(Gravity.END);
        actions.setPadding(0, 12, 0, 0);

        Button editButton = createActionButton("Edit", TEAL);
        Button deleteButton = createActionButton("Delete", RED);

        LinearLayout.LayoutParams actionParams = new LinearLayout.LayoutParams(
                100, 40
        );
        actionParams.setMarginStart(8);

        actions.addView(editButton, actionParams);
        actions.addView(deleteButton, actionParams);

        editButton.setOnClickListener(v ->
                showInventoryDialog(item, position)
        );

        deleteButton.setOnClickListener(v ->
                showDeleteConfirmation(item, position)
        );

        card.addView(actions);

        return card;
    }

    private Button createActionButton(String text, int color) {
        Button button = new Button(this);
        button.setText(text);
        button.setAllCaps(false);
        button.setTextSize(12);
        button.setTextColor(color);
        button.setBackgroundTintList(
                ColorStateList.valueOf(
                        color == RED
                                ? Color.rgb(253, 232, 232)
                                : Color.rgb(220, 237, 231)
                )
        );
        return button;
    }

    private GradientDrawable createRoundedBackground(int color, int radius) {
        GradientDrawable drawable = new GradientDrawable();
        drawable.setColor(color);
        drawable.setCornerRadius(radius * getResources().getDisplayMetrics().density);
        return drawable;
    }

    // Confirm before deleting
    private void showDeleteConfirmation(InventoryItem item, int position) {

        new AlertDialog.Builder(this)
                .setTitle("Delete Inventory Item")
                .setMessage("Are you sure you want to delete "
                        + item.name + "?")
                .setNegativeButton("Cancel", (dialog, which) ->
                        dialog.dismiss())
                .setPositiveButton("Delete", (dialog, which) -> {

                    inventoryItems.remove(item);
                    refreshInventory();

                    Toast.makeText(this,
                            "Inventory item deleted.",
                            Toast.LENGTH_SHORT).show();
                })
                .show();
    }
}
