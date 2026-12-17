package com.example.cafemanagement;

import android.content.Intent;
import android.net.Uri;
import android.os.Bundle;
import android.widget.ArrayAdapter;
import android.widget.Button;
import android.widget.EditText;
import android.widget.ImageView;
import android.widget.Spinner;
import android.widget.TextView;
import android.widget.Toast;

import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.appcompat.app.AppCompatActivity;
import android.graphics.Color;
import android.widget.Button;
import android.view.View;
import androidx.core.view.WindowCompat;

public class AddInventoryItemActivity extends AppCompatActivity {

    private EditText edtInventoryItemName;
    private EditText edtInventoryItemDescription;
    private EditText edtInventoryQuantity;
    private EditText edtInventoryPurchasePrice;
    private EditText edtInventoryMinimumStock;

    private ImageView imgInventoryItemPreview;
    private TextView txtInventoryImageStatus;
    private Spinner spinnerInventoryUnit;

    private Uri selectedImageUri;
    private ActivityResultLauncher<String> imagePickerLauncher;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);

        // Disable edge-to-edge layout for consistent system navigation area
        WindowCompat.setDecorFitsSystemWindows(getWindow(), true);

        // Set bottom navigation bar background to dark chocolate
        getWindow().setNavigationBarColor(Color.parseColor("#35180D"));

        // Force white navigation icons
        getWindow().getDecorView().setSystemUiVisibility(0);

        // Disable automatic navigation bar contrast
        if (android.os.Build.VERSION.SDK_INT >= 29) {
            getWindow().setNavigationBarContrastEnforced(false);
        }

        setContentView(R.layout.activity_add_inventory_item);
        // Fix button appearance
        Button btnChooseImage = findViewById(R.id.btnChooseInventoryImage);
        Button btnSaveItem = findViewById(R.id.btnSaveInventoryItem);
        Button btnCancel = findViewById(R.id.btnCancelInventoryItem);

// Choose Image
        btnChooseImage.setBackgroundTintList(null);
        btnChooseImage.setBackgroundResource(R.drawable.bg_inventory_secondary_button);
        btnChooseImage.setTextColor(Color.parseColor("#35180D"));

// Save
        btnSaveItem.setBackgroundTintList(null);
        btnSaveItem.setBackgroundResource(R.drawable.bg_inventory_primary_button);
        btnSaveItem.setTextColor(Color.parseColor("#FFF8EF"));

// Cancel
        btnCancel.setBackgroundTintList(null);
        btnCancel.setBackgroundResource(R.drawable.bg_inventory_secondary_button);
        btnCancel.setTextColor(Color.parseColor("#35180D"));

        // Connect views
        edtInventoryItemName = findViewById(R.id.edtInventoryItemName);
        edtInventoryItemDescription = findViewById(R.id.edtInventoryItemDescription);
        edtInventoryQuantity = findViewById(R.id.edtInventoryQuantity);
        edtInventoryPurchasePrice = findViewById(R.id.edtInventoryPurchasePrice);
        edtInventoryMinimumStock = findViewById(R.id.edtInventoryMinimumStock);

        imgInventoryItemPreview = findViewById(R.id.imgInventoryItemPreview);
        txtInventoryImageStatus = findViewById(R.id.txtInventoryImageStatus);
        spinnerInventoryUnit = findViewById(R.id.spinnerInventoryUnit);

        Button btnChooseInventoryImage = findViewById(R.id.btnChooseInventoryImage);
        Button btnSaveInventoryItem = findViewById(R.id.btnSaveInventoryItem);
        Button btnCancelInventoryItem = findViewById(R.id.btnCancelInventoryItem);

        // Unit spinner setup
        String[] units = {
                "kg", "grams", "litres", "ml", "pieces", "bottles", "packs"
        };

        ArrayAdapter<String> adapter = new ArrayAdapter<>(
                this,
                android.R.layout.simple_spinner_item,
                units
        );
        adapter.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item);
        spinnerInventoryUnit.setAdapter(adapter);

        // Image picker
        imagePickerLauncher = registerForActivityResult(
                new ActivityResultContracts.GetContent(),
                uri -> {
                    if (uri != null) {
                        selectedImageUri = uri;
                        imgInventoryItemPreview.setPadding(0, 0, 0, 0);
                        imgInventoryItemPreview.setScaleType(ImageView.ScaleType.CENTER_CROP);
                        imgInventoryItemPreview.setImageURI(uri);
                        txtInventoryImageStatus.setText("Inventory item image selected");
                    }
                }
        );

        btnChooseInventoryImage.setOnClickListener(v ->
                imagePickerLauncher.launch("image/*")
        );

        btnSaveInventoryItem.setOnClickListener(v -> saveInventoryItem());
        btnCancelInventoryItem.setOnClickListener(v -> finish());
        findViewById(R.id.btnBackAddInventory).setOnClickListener(v -> finish());
    }

    private void saveInventoryItem() {
        String name = edtInventoryItemName.getText().toString().trim();
        String description = edtInventoryItemDescription.getText().toString().trim();
        String quantityText = edtInventoryQuantity.getText().toString().trim();
        String priceText = edtInventoryPurchasePrice.getText().toString().trim();
        String minStockText = edtInventoryMinimumStock.getText().toString().trim();
        String unit = spinnerInventoryUnit.getSelectedItem().toString();

        if (name.isEmpty()) {
            edtInventoryItemName.setError("Enter item name");
            edtInventoryItemName.requestFocus();
            return;
        }

        if (quantityText.isEmpty()) {
            edtInventoryQuantity.setError("Enter quantity");
            edtInventoryQuantity.requestFocus();
            return;
        }

        if (priceText.isEmpty()) {
            edtInventoryPurchasePrice.setError("Enter purchase price");
            edtInventoryPurchasePrice.requestFocus();
            return;
        }

        if (minStockText.isEmpty()) {
            edtInventoryMinimumStock.setError("Enter minimum stock level");
            edtInventoryMinimumStock.requestFocus();
            return;
        }

        double quantity, price, minStock;
        try {
            quantity = Double.parseDouble(quantityText);
            if (quantity < 0) {
                edtInventoryQuantity.setError("Quantity cannot be negative");
                edtInventoryQuantity.requestFocus();
                return;
            }
        } catch (NumberFormatException e) {
            edtInventoryQuantity.setError("Enter a valid quantity");
            edtInventoryQuantity.requestFocus();
            return;
        }

        try {
            price = Double.parseDouble(priceText);
            if (price <= 0) {
                edtInventoryPurchasePrice.setError("Price must be greater than zero");
                edtInventoryPurchasePrice.requestFocus();
                return;
            }
        } catch (NumberFormatException e) {
            edtInventoryPurchasePrice.setError("Enter a valid price");
            edtInventoryPurchasePrice.requestFocus();
            return;
        }

        try {
            minStock = Double.parseDouble(minStockText);
            if (minStock < 0) {
                edtInventoryMinimumStock.setError("Minimum stock cannot be negative");
                edtInventoryMinimumStock.requestFocus();
                return;
            }
        } catch (NumberFormatException e) {
            edtInventoryMinimumStock.setError("Enter a valid minimum stock");
            edtInventoryMinimumStock.requestFocus();
            return;
        }

        Intent resultIntent = new Intent();
        resultIntent.putExtra("inventory_name", name);
        resultIntent.putExtra("inventory_description", description);
        resultIntent.putExtra("inventory_quantity", quantity);
        resultIntent.putExtra("inventory_unit", unit);
        resultIntent.putExtra("inventory_price", price);
        resultIntent.putExtra("inventory_min_stock", minStock);
        resultIntent.putExtra("inventory_image",
                selectedImageUri != null ? selectedImageUri.toString() : "");

        setResult(RESULT_OK, resultIntent);
        Toast.makeText(this, "Inventory item saved successfully!", Toast.LENGTH_SHORT).show();
        finish();
    }
}
