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

import java.util.Locale;

public class AddMenuItemActivity extends AppCompatActivity {

    private EditText edtProductName;
    private EditText edtProductDescription;
    private EditText edtProductPrice;

    private ImageView imgProductPreview;
    private TextView txtImageStatus;
    private Spinner spinnerProductCategory;

    private Uri selectedImageUri;

    private ActivityResultLauncher<String> imagePickerLauncher;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_add_menu_item2);

        // Connect XML views
        edtProductName = findViewById(R.id.edtProductName);
        edtProductDescription = findViewById(R.id.edtProductDescription);
        edtProductPrice = findViewById(R.id.edtProductPrice);

        imgProductPreview = findViewById(R.id.imgProductPreview);
        txtImageStatus = findViewById(R.id.txtImageStatus);

        spinnerProductCategory = findViewById(R.id.spinnerProductCategory);

        Button btnChooseImage = findViewById(R.id.btnChooseImage);
        Button btnSaveProduct = findViewById(R.id.btnSaveProduct);
        Button btnCancelProduct = findViewById(R.id.btnCancelProduct);

        // Configure category dropdown
        String[] categories = {
                "Coffee",
                "Tea",
                "Snacks",
                "Meals"
        };

        ArrayAdapter<String> adapter = new ArrayAdapter<>(
                this,
                android.R.layout.simple_spinner_item,
                categories
        );

        adapter.setDropDownViewResource(
                android.R.layout.simple_spinner_dropdown_item
        );

        spinnerProductCategory.setAdapter(adapter);

        // Open gallery
        imagePickerLauncher = registerForActivityResult(
                new ActivityResultContracts.GetContent(),
                uri -> {
                    if (uri != null) {
                        selectedImageUri = uri;

                        imgProductPreview.setImageURI(uri);
                        txtImageStatus.setText("Product image selected");
                    }
                }
        );

        btnChooseImage.setOnClickListener(v ->
                imagePickerLauncher.launch("image/*")
        );

        // Save product
        btnSaveProduct.setOnClickListener(v -> saveProduct());

        // Cancel and return
        btnCancelProduct.setOnClickListener(v -> finish());

        // Back button
        findViewById(R.id.btnBackAddProduct).setOnClickListener(v -> finish());
    }

    private void saveProduct() {

        String name = edtProductName.getText().toString().trim();

        String description = edtProductDescription.getText()
                .toString().trim();

        String priceText = edtProductPrice.getText()
                .toString().trim();

        String category = spinnerProductCategory.getSelectedItem()
                .toString();

        // Validate product name
        if (name.isEmpty()) {
            edtProductName.setError("Enter product name");
            edtProductName.requestFocus();
            return;
        }

        // Validate description
        if (description.isEmpty()) {
            edtProductDescription.setError("Enter product description");
            edtProductDescription.requestFocus();
            return;
        }

        // Validate price
        if (priceText.isEmpty()) {
            edtProductPrice.setError("Enter product price");
            edtProductPrice.requestFocus();
            return;
        }

        double price;

        try {
            price = Double.parseDouble(priceText);

            if (price <= 0) {
                edtProductPrice.setError("Price must be greater than zero");
                edtProductPrice.requestFocus();
                return;
            }

        } catch (NumberFormatException e) {
            edtProductPrice.setError("Enter a valid price");
            edtProductPrice.requestFocus();
            return;
        }

        // Validate image
        if (selectedImageUri == null) {
            Toast.makeText(
                    this,
                    "Please select a product image",
                    Toast.LENGTH_SHORT
            ).show();
            return;
        }

        // Prepare product information
        Intent resultIntent = new Intent();

        resultIntent.putExtra("product_name", name);
        resultIntent.putExtra("product_description", description);
        resultIntent.putExtra("product_price", price);
        resultIntent.putExtra("product_category", category);
        resultIntent.putExtra("product_image", selectedImageUri.toString());

        // Return product to Manage Menu screen
        setResult(RESULT_OK, resultIntent);

        Toast.makeText(
                this,
                "Product details saved successfully!",
                Toast.LENGTH_SHORT
        ).show();

        finish();
    }
}
