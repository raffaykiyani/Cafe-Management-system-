package com.example.cafemanagement;

import android.content.Intent;
import android.net.Uri;
import android.os.Bundle;
import android.text.Editable;
import android.text.TextWatcher;
import android.graphics.Color;
import android.content.res.ColorStateList;
import android.graphics.Typeface;
import android.view.View;
import android.view.Gravity;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.EditText;
import android.widget.TextView;
import android.widget.LinearLayout;
import android.widget.ImageView;
import android.widget.Toast;
import android.text.InputType;

import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.appcompat.app.AppCompatActivity;
import androidx.appcompat.app.AlertDialog;

import com.example.cafemanagement.api.ApiClient;

import org.json.JSONArray;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.Locale;

public class ManageMenuActivity extends AppCompatActivity {

    private EditText edtSearchMenu;

    private View cardCappuccino;
    private View cardColdCoffee;
    private View cardSandwich;

    private TextView txtNoItems;

    private TextView txtCappuccinoName;
    private TextView txtCappuccinoDescription;
    private TextView txtCappuccinoPrice;

    private TextView txtColdCoffeeName;
    private TextView txtColdCoffeeDescription;
    private TextView txtColdCoffeePrice;

    private TextView txtSandwichName;
    private TextView txtSandwichDescription;
    private TextView txtSandwichPrice;

    private boolean cappuccinoDeleted = false;
    private boolean coldCoffeeDeleted = false;
    private boolean sandwichDeleted = false;

    private String selectedCategory = "all";
    private String searchQuery = "";

    private ActivityResultLauncher<Intent> addProductLauncher;

    private final ArrayList<NewMenuItem> newMenuItems =
            new ArrayList<>();

    private static class NewMenuItem {

        String id;
        LinearLayout card;
        TextView name;
        TextView description;
        TextView price;
        String category;
        Uri imageUri;
    }

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_manage_menu);

        // Connect XML views

        edtSearchMenu = findViewById(R.id.edtSearchMenu);

        cardCappuccino = findViewById(R.id.cardCappuccino);
        cardColdCoffee = findViewById(R.id.cardColdCoffee);
        cardSandwich = findViewById(R.id.cardSandwich);

        txtNoItems = findViewById(R.id.txtNoItems);

        txtCappuccinoName = findViewById(R.id.txtCappuccinoName);
        txtCappuccinoDescription =
                findViewById(R.id.txtCappuccinoDescription);
        txtCappuccinoPrice = findViewById(R.id.txtCappuccinoPrice);

        txtColdCoffeeName = findViewById(R.id.txtColdCoffeeName);
        txtColdCoffeeDescription =
                findViewById(R.id.txtColdCoffeeDescription);
        txtColdCoffeePrice = findViewById(R.id.txtColdCoffeePrice);

        txtSandwichName = findViewById(R.id.txtSandwichName);
        txtSandwichDescription =
                findViewById(R.id.txtSandwichDescription);
        txtSandwichPrice = findViewById(R.id.txtSandwichPrice);

        // Register Add Product screen result launcher

        addProductLauncher = registerForActivityResult(
                new ActivityResultContracts.StartActivityForResult(),
                result -> {

                    if (result.getResultCode() == RESULT_OK
                            && result.getData() != null) {

                        Intent data = result.getData();

                        String name =
                                data.getStringExtra("product_name");

                        String description =
                                data.getStringExtra("product_description");

                        double price =
                                data.getDoubleExtra("product_price", 0);

                        String category =
                                data.getStringExtra("product_category");

                        String image =
                                data.getStringExtra("product_image");

                        if (name != null
                                && description != null
                                && category != null) {

                            String safeImage = image == null ? "" : image;
                            Uri parsedUri = safeImage.isEmpty() ? null : Uri.parse(safeImage);

                            NewMenuItem addedItem = addNewMenuCard(
                                    name,
                                    description,
                                    String.format(
                                            Locale.US,
                                            "%.2f",
                                            price
                                    ),
                                    category.toLowerCase(Locale.ROOT),
                                    parsedUri
                            );

                            ApiClient.createMenuItem(
                                    name,
                                    description,
                                    price,
                                    category.toLowerCase(Locale.ROOT),
                                    safeImage,
                                    new ApiClient.Callback<JSONObject>() {
                                        @Override
                                        public void onSuccess(JSONObject created) {
                                            addedItem.id = created.optString("id", null);
                                        }

                                        @Override
                                        public void onError(String message) {
                                        }
                                    }
                            );

                            Toast.makeText(
                                    this,
                                    "Product added successfully!",
                                    Toast.LENGTH_SHORT
                            ).show();
                        }
                    }
                }
        );

        // Back button

        View btnBack = findViewById(R.id.btnBack);
        btnBack.setOnClickListener(v -> finish());

        // Existing Edit buttons

        boolean isAdmin = com.example.cafemanagement.api.SessionManager.getInstance(this).isAdmin();

        Button btnEditCappuccino =
                findViewById(R.id.btnEditCappuccino);

        Button btnEditColdCoffee =
                findViewById(R.id.btnEditColdCoffee);

        Button btnEditSandwich =
                findViewById(R.id.btnEditSandwich);

        if (isAdmin) {
            btnEditCappuccino.setOnClickListener(v ->
                    showEditDialog(
                            "Edit Cappuccino",
                            "menu-cappuccino",
                            txtCappuccinoName,
                            txtCappuccinoDescription,
                            txtCappuccinoPrice
                    )
            );

            btnEditColdCoffee.setOnClickListener(v ->
                    showEditDialog(
                            "Edit Cold Coffee",
                            "menu-cold-coffee",
                            txtColdCoffeeName,
                            txtColdCoffeeDescription,
                            txtColdCoffeePrice
                    )
            );

            btnEditSandwich.setOnClickListener(v ->
                    showEditDialog(
                            "Edit Club Sandwich",
                            "menu-club-sandwich",
                            txtSandwichName,
                            txtSandwichDescription,
                            txtSandwichPrice
                    )
            );

            attachStaticDeleteButton(
                    cardCappuccino,
                    btnEditCappuccino,
                    "Cappuccino",
                    () -> {
                        cappuccinoDeleted = true;
                        cardCappuccino.setVisibility(View.GONE);
                        ApiClient.deleteMenuItem("menu-cappuccino", null);
                        filterMenuItems();
                    }
            );

            attachStaticDeleteButton(
                    cardColdCoffee,
                    btnEditColdCoffee,
                    "Cold Coffee",
                    () -> {
                        coldCoffeeDeleted = true;
                        cardColdCoffee.setVisibility(View.GONE);
                        ApiClient.deleteMenuItem("menu-cold-coffee", null);
                        filterMenuItems();
                    }
            );

            attachStaticDeleteButton(
                    cardSandwich,
                    btnEditSandwich,
                    "Club Sandwich",
                    () -> {
                        sandwichDeleted = true;
                        cardSandwich.setVisibility(View.GONE);
                        ApiClient.deleteMenuItem("menu-club-sandwich", null);
                        filterMenuItems();
                    }
            );
        } else {
            btnEditCappuccino.setText("Report");
            btnEditCappuccino.setOnClickListener(v -> reportUnavailableMenuItem("Cappuccino"));
            btnEditColdCoffee.setText("Report");
            btnEditColdCoffee.setOnClickListener(v -> reportUnavailableMenuItem("Cold Coffee"));
            btnEditSandwich.setText("Report");
            btnEditSandwich.setOnClickListener(v -> reportUnavailableMenuItem("Club Sandwich"));
        }

        // Open separate Add New Product screen (Administrator only)
        View btnAddMenu = findViewById(R.id.btnAddMenuItem);
        if (!isAdmin) {
            btnAddMenu.setVisibility(View.GONE);
        }
        btnAddMenu.setOnClickListener(v -> {

            Intent intent = new Intent(
                    ManageMenuActivity.this,
                    AddMenuItemActivity.class
            );

            addProductLauncher.launch(intent);
        });

        // Category buttons

        findViewById(R.id.btnCategoryAll).setOnClickListener(v -> {
            selectedCategory = "all";
            filterMenuItems();
        });

        findViewById(R.id.btnCategoryCoffee).setOnClickListener(v -> {
            selectedCategory = "coffee";
            filterMenuItems();
        });

        findViewById(R.id.btnCategoryTea).setOnClickListener(v -> {
            selectedCategory = "tea";
            filterMenuItems();
        });

        findViewById(R.id.btnCategorySnacks).setOnClickListener(v -> {
            selectedCategory = "snacks";
            filterMenuItems();
        });

        findViewById(R.id.btnCategoryMeals).setOnClickListener(v -> {
            selectedCategory = "meals";
            filterMenuItems();
        });

        // Search functionality

        edtSearchMenu.addTextChangedListener(new TextWatcher() {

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

                searchQuery = s.toString();
                filterMenuItems();
            }

            @Override
            public void afterTextChanged(Editable s) {
            }
        });

        filterMenuItems();
        syncMenuFromBackend();
    }

    @Override
    protected void onResume() {
        super.onResume();
        syncMenuFromBackend();
    }

    private void syncMenuFromBackend() {
        ApiClient.fetchMenu(new ApiClient.Callback<JSONArray>() {
            @Override
            public void onSuccess(JSONArray items) {
                if (isFinishing() || isDestroyed()) return;
                if (items.length() == 0) {
                    ApiClient.initializeMenu(null);
                    return;
                }

                boolean foundCappuccino = false;
                boolean foundColdCoffee = false;
                boolean foundSandwich = false;
                ArrayList<String> backendDynamicIds = new ArrayList<>();

                for (int i = 0; i < items.length(); i++) {
                    JSONObject obj = items.optJSONObject(i);
                    if (obj == null) continue;
                    String id = obj.optString("id", "");
                    String name = obj.optString("name", "");
                    String desc = obj.optString("description", "");
                    double price = obj.optDouble("price", 0);
                    String category = obj.optString("category", "coffee").toLowerCase(Locale.ROOT);
                    String imageUrl = obj.optString("imageUrl", "");
                    String formattedPrice = String.format(Locale.US, "%.2f", price);

                    if ("menu-cappuccino".equals(id)) {
                        foundCappuccino = true;
                        txtCappuccinoName.setText(name);
                        txtCappuccinoDescription.setText(desc);
                        txtCappuccinoPrice.setText("Rs. " + formattedPrice);
                    } else if ("menu-cold-coffee".equals(id)) {
                        foundColdCoffee = true;
                        txtColdCoffeeName.setText(name);
                        txtColdCoffeeDescription.setText(desc);
                        txtColdCoffeePrice.setText("Rs. " + formattedPrice);
                    } else if ("menu-club-sandwich".equals(id)) {
                        foundSandwich = true;
                        txtSandwichName.setText(name);
                        txtSandwichDescription.setText(desc);
                        txtSandwichPrice.setText("Rs. " + formattedPrice);
                    } else {
                        backendDynamicIds.add(id);
                        NewMenuItem existingMatch = null;
                        for (NewMenuItem existing : newMenuItems) {
                            if (id.equals(existing.id)) {
                                existingMatch = existing;
                                break;
                            }
                        }
                        if (existingMatch != null) {
                            existingMatch.name.setText(name);
                            existingMatch.description.setText(desc);
                            existingMatch.price.setText("Rs. " + formattedPrice);
                            existingMatch.category = category;
                        } else {
                            Uri uri = (imageUrl != null && !imageUrl.isEmpty()
                                    && !imageUrl.startsWith("drawable://"))
                                    ? Uri.parse(imageUrl) : null;
                            NewMenuItem card = addNewMenuCard(name, desc, formattedPrice, category, uri);
                            card.id = id;
                        }
                    }
                }

                cappuccinoDeleted = !foundCappuccino;
                coldCoffeeDeleted = !foundColdCoffee;
                sandwichDeleted = !foundSandwich;

                for (int i = newMenuItems.size() - 1; i >= 0; i--) {
                    NewMenuItem existing = newMenuItems.get(i);
                    if (existing.id != null && !existing.id.isEmpty()
                            && !backendDynamicIds.contains(existing.id)) {
                        ViewGroup parent = (ViewGroup) existing.card.getParent();
                        if (parent != null) {
                            parent.removeView(existing.card);
                        }
                        newMenuItems.remove(i);
                    }
                }

                filterMenuItems();
            }

            @Override
            public void onError(String message) {
                // Keep built-in static menu items visible when offline
            }
        });
    }

    // Add Delete button beside an existing Edit button

    private void attachStaticDeleteButton(
            View cardView,
            Button editButton,
            String productName,
            Runnable deleteAction) {

        LinearLayout card = (LinearLayout) cardView;

        // Remove Edit button temporarily so both buttons
        // can be placed inside one vertical action layout.

        card.removeView(editButton);

        LinearLayout actions = new LinearLayout(this);
        actions.setOrientation(LinearLayout.VERTICAL);
        actions.setGravity(Gravity.CENTER);

        LinearLayout.LayoutParams actionParams =
                new LinearLayout.LayoutParams(
                        dp(60),
                        ViewGroup.LayoutParams.WRAP_CONTENT
                );

        actions.setLayoutParams(actionParams);

        // Existing Edit button

        editButton.setText("Edit");
        editButton.setAllCaps(false);
        editButton.setTextSize(10);
        editButton.setMinWidth(0);
        editButton.setMinimumHeight(0);
        editButton.setPadding(0, 0, 0, 0);

        editButton.setLayoutParams(
                new LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT,
                        dp(34)
                )
        );

        actions.addView(editButton);

        // New Delete button

        Button deleteButton = createDeleteButton();

        LinearLayout.LayoutParams deleteParams =
                new LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT,
                        dp(34)
                );

        deleteParams.topMargin = dp(5);

        deleteButton.setLayoutParams(deleteParams);

        deleteButton.setOnClickListener(v ->
                showDeleteConfirmation(productName, deleteAction)
        );

        actions.addView(deleteButton);

        card.addView(actions);
    }

    // Create a consistent Delete button

    private Button createDeleteButton() {

        Button button = new Button(this);

        button.setText("Delete");
        button.setAllCaps(false);
        button.setTextSize(10);

        button.setTextColor(
                Color.parseColor("#A33C3C")
        );

        button.setBackgroundTintList(
                ColorStateList.valueOf(
                        Color.parseColor("#FBEAEA")
                )
        );

        button.setMinWidth(0);
        button.setMinimumHeight(0);
        button.setPadding(0, 0, 0, 0);

        return button;
    }

    // Confirmation dialog before deleting a product

    private void showDeleteConfirmation(
            String productName,
            Runnable deleteAction) {

        new AlertDialog.Builder(this)
                .setTitle("Delete Product?")
                .setMessage(
                        "Are you sure you want to delete "
                                + productName
                                + " from your menu?"
                )
                .setNegativeButton(
                        "Cancel",
                        (dialog, which) -> dialog.dismiss()
                )
                .setPositiveButton(
                        "Delete",
                        (dialog, which) -> {

                            deleteAction.run();

                            Toast.makeText(
                                    this,
                                    productName + " deleted successfully",
                                    Toast.LENGTH_SHORT
                            ).show();
                        }
                )
                .show();
    }

    // Create a styled input field

    private EditText createInput(String hint) {

        EditText editText = new EditText(this);

        editText.setHint(hint);
        editText.setTextSize(14);

        editText.setPadding(
                dp(10),
                dp(10),
                dp(10),
                dp(10)
        );

        return editText;
    }

    // Add new product card with actual gallery image

    private NewMenuItem addNewMenuCard(
            String name,
            String description,
            String price,
            String category,
            Uri imageUri) {

        NewMenuItem item = new NewMenuItem();

        LinearLayout card = new LinearLayout(this);
        item.card = card;

        card.setOrientation(LinearLayout.HORIZONTAL);
        card.setGravity(Gravity.CENTER_VERTICAL);
        card.setPadding(dp(10), dp(10), dp(10), dp(10));

        card.setBackgroundResource(R.drawable.bg_menu_card);

        LinearLayout.LayoutParams cardParams =
                new LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT,
                        ViewGroup.LayoutParams.WRAP_CONTENT
                );

        cardParams.topMargin = dp(12);
        card.setLayoutParams(cardParams);

        // Product image

        ImageView image = new ImageView(this);

        LinearLayout.LayoutParams imageParams =
                new LinearLayout.LayoutParams(
                        dp(82),
                        dp(94)
                );

        image.setLayoutParams(imageParams);
        image.setScaleType(ImageView.ScaleType.CENTER_CROP);
        if (imageUri != null) {
            try {
                image.setImageURI(imageUri);
                if (image.getDrawable() == null) {
                    image.setImageResource(R.drawable.item_cappuccino);
                }
            } catch (Exception ignored) {
                image.setImageResource(R.drawable.item_cappuccino);
            }
        } else {
            image.setImageResource(R.drawable.item_cappuccino);
        }

        item.imageUri = imageUri;

        card.addView(image);

        // Product information

        LinearLayout details = new LinearLayout(this);
        details.setOrientation(LinearLayout.VERTICAL);

        LinearLayout.LayoutParams detailsParams =
                new LinearLayout.LayoutParams(
                        0,
                        ViewGroup.LayoutParams.WRAP_CONTENT,
                        1
                );

        detailsParams.setMargins(dp(10), 0, dp(8), 0);
        details.setLayoutParams(detailsParams);

        item.name = createProductText(name, 15, true);

        item.description =
                createProductText(description, 11, false);

        item.price =
                createProductText("Rs. " + price, 16, true);

        item.description.setPadding(0, dp(4), 0, 0);
        item.price.setPadding(0, dp(7), 0, 0);

        item.price.setTextColor(
                Color.parseColor("#A66B35")
        );

        details.addView(item.name);
        details.addView(item.description);
        details.addView(item.price);

        card.addView(details);

        // Action buttons layout

        LinearLayout actions = new LinearLayout(this);
        actions.setOrientation(LinearLayout.VERTICAL);
        actions.setGravity(Gravity.CENTER);

        LinearLayout.LayoutParams actionsParams =
                new LinearLayout.LayoutParams(
                        dp(60),
                        ViewGroup.LayoutParams.WRAP_CONTENT
                );

        actions.setLayoutParams(actionsParams);

        // Edit button

        Button editButton = new Button(this);

        editButton.setText("Edit");
        editButton.setAllCaps(false);
        editButton.setTextSize(10);

        editButton.setTextColor(
                Color.parseColor("#35180D")
        );

        editButton.setBackgroundTintList(
                ColorStateList.valueOf(
                        Color.parseColor("#F3E5D3")
                )
        );

        editButton.setMinWidth(0);
        editButton.setMinimumHeight(0);
        editButton.setPadding(0, 0, 0, 0);

        editButton.setLayoutParams(
                new LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT,
                        dp(34)
                )
        );

        boolean isAdmin = com.example.cafemanagement.api.SessionManager.getInstance(this).isAdmin();
        if (isAdmin) {
            editButton.setOnClickListener(v ->
                    showEditDialog(
                            "Edit " + item.name.getText().toString(),
                            item.id,
                            item.name,
                            item.description,
                            item.price
                    )
            );
        } else {
            editButton.setText("Report");
            editButton.setOnClickListener(v ->
                    reportUnavailableMenuItem(item.name.getText().toString())
            );
        }

        actions.addView(editButton);

        // Delete button (Administrator only)
        Button deleteButton = createDeleteButton();
        if (!isAdmin) {
            deleteButton.setVisibility(View.GONE);
        }

        LinearLayout.LayoutParams deleteParams =
                new LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT,
                        dp(34)
                );

        deleteParams.topMargin = dp(5);

        deleteButton.setLayoutParams(deleteParams);

        deleteButton.setOnClickListener(v ->
                showDeleteConfirmation(
                        item.name.getText().toString(),
                        () -> {

                            ViewGroup parent =
                                    (ViewGroup) item.card.getParent();

                            if (parent != null) {
                                parent.removeView(item.card);
                            }

                            if (item.id != null && !item.id.isEmpty()) {
                                ApiClient.deleteMenuItem(item.id, null);
                            }

                            newMenuItems.remove(item);

                            filterMenuItems();
                        }
                )
        );

        actions.addView(deleteButton);

        card.addView(actions);

        // Insert card after existing products

        LinearLayout parent =
                (LinearLayout) cardSandwich.getParent();

        int position = parent.indexOfChild(cardSandwich) + 1;

        for (NewMenuItem existingItem : newMenuItems) {

            int existingPosition =
                    parent.indexOfChild(existingItem.card);

            if (existingPosition >= position) {
                position = existingPosition + 1;
            }
        }

        parent.addView(card, position);

        item.category = category;

        newMenuItems.add(item);

        filterMenuItems();
        return item;
    }

    // Create product text views

    private TextView createProductText(
            String value,
            int size,
            boolean bold) {

        TextView textView = new TextView(this);

        textView.setText(value);
        textView.setTextSize(size);

        textView.setTextColor(
                Color.parseColor("#35180D")
        );

        if (bold) {
            textView.setTypeface(
                    null,
                    Typeface.BOLD
            );
        }

        return textView;
    }

    // Convert dp to pixels

    private int dp(int value) {

        return (int) (
                value * getResources()
                        .getDisplayMetrics().density + 0.5f
        );
    }

    // Edit existing or newly added product

    private void showEditDialog(
            String title,
            String itemId,
            TextView nameView,
            TextView descriptionView,
            TextView priceView) {

        LinearLayout layout = new LinearLayout(this);
        layout.setOrientation(LinearLayout.VERTICAL);

        layout.setPadding(
                dp(20),
                dp(10),
                dp(20),
                dp(5)
        );

        EditText edtName = createInput("Item name");
        edtName.setSingleLine(true);
        edtName.setText(nameView.getText().toString());

        EditText edtDescription =
                createInput("Item description");

        edtDescription.setText(
                descriptionView.getText().toString()
        );

        EditText edtPrice = createInput("Price in Rs.");
        edtPrice.setSingleLine(true);

        edtPrice.setInputType(
                InputType.TYPE_CLASS_NUMBER
                        | InputType.TYPE_NUMBER_FLAG_DECIMAL
        );

        String currentPrice = priceView.getText().toString()
                .replace("Rs.", "").trim();

        edtPrice.setText(currentPrice);

        android.widget.CheckBox chkAvailable = new android.widget.CheckBox(this);
        chkAvailable.setText("Available (Active on Menu)");
        chkAvailable.setChecked(true);

        layout.addView(edtName);
        layout.addView(edtDescription);
        layout.addView(edtPrice);
        layout.addView(chkAvailable);

        AlertDialog dialog = new AlertDialog.Builder(this)
                .setTitle(title)
                .setView(layout)
                .setNegativeButton(
                        "Cancel",
                        (d, which) -> d.dismiss()
                )
                .setPositiveButton("Save Changes", null)
                .create();

        dialog.setOnShowListener(d -> {

            dialog.getButton(AlertDialog.BUTTON_POSITIVE)
                    .setOnClickListener(v -> {

                        String name = edtName.getText()
                                .toString().trim();

                        String description = edtDescription.getText()
                                .toString().trim();

                        String price = edtPrice.getText()
                                .toString().trim();

                        if (name.isEmpty()) {
                            edtName.setError("Enter item name");
                            return;
                        }

                        if (description.isEmpty()) {
                            edtDescription.setError(
                                    "Enter description"
                            );
                            return;
                        }

                        double priceValue;

                        try {
                            priceValue = Double.parseDouble(price);

                        } catch (NumberFormatException e) {
                            edtPrice.setError("Enter a valid price");
                            return;
                        }

                        if (priceValue <= 0) {
                            edtPrice.setError(
                                    "Price must be greater than zero"
                            );
                            return;
                        }

                        nameView.setText(name);
                        descriptionView.setText(description);
                        priceView.setText("Rs. " + price);

                        if (itemId != null && !itemId.isEmpty()) {
                            ApiClient.updateMenuItem(itemId, name, description, priceValue, null);
                            ApiClient.toggleMenuItemAvailability(itemId, chkAvailable.isChecked(), null);
                        }

                        dialog.dismiss();

                        filterMenuItems();
                    });
        });

        dialog.show();
    }

    // Filter all menu products

    private void filterMenuItems() {

        String search = searchQuery.trim()
                .toLowerCase(Locale.ROOT);

        boolean showCappuccino =
                !cappuccinoDeleted
                        && (selectedCategory.equals("all")
                        || selectedCategory.equals("coffee"))
                        && matchesSearch(
                        txtCappuccinoName,
                        txtCappuccinoDescription,
                        search
                );

        boolean showColdCoffee =
                !coldCoffeeDeleted
                        && (selectedCategory.equals("all")
                        || selectedCategory.equals("coffee"))
                        && matchesSearch(
                        txtColdCoffeeName,
                        txtColdCoffeeDescription,
                        search
                );

        boolean showSandwich =
                !sandwichDeleted
                        && (selectedCategory.equals("all")
                        || selectedCategory.equals("meals")
                        || selectedCategory.equals("snacks"))
                        && matchesSearch(
                        txtSandwichName,
                        txtSandwichDescription,
                        search
                );

        cardCappuccino.setVisibility(
                showCappuccino ? View.VISIBLE : View.GONE
        );

        cardColdCoffee.setVisibility(
                showColdCoffee ? View.VISIBLE : View.GONE
        );

        cardSandwich.setVisibility(
                showSandwich ? View.VISIBLE : View.GONE
        );

        boolean anyVisible =
                showCappuccino || showColdCoffee || showSandwich;

        // Filter dynamically added products

        for (NewMenuItem item : newMenuItems) {

            boolean categoryMatches =
                    selectedCategory.equals("all")
                            || selectedCategory.equals(item.category);

            boolean searchMatches = matchesSearch(
                    item.name,
                    item.description,
                    search
            );

            boolean visible = categoryMatches && searchMatches;

            item.card.setVisibility(
                    visible ? View.VISIBLE : View.GONE
            );

            if (visible) {
                anyVisible = true;
            }
        }

        txtNoItems.setVisibility(
                anyVisible ? View.GONE : View.VISIBLE
        );

        updateCategoryStyles();
    }

    // Search by product name or description

    private boolean matchesSearch(
            TextView name,
            TextView description,
            String search) {

        String itemName = name.getText().toString()
                .toLowerCase(Locale.ROOT);

        String itemDescription = description.getText().toString()
                .toLowerCase(Locale.ROOT);

        return search.isEmpty()
                || itemName.contains(search)
                || itemDescription.contains(search);
    }

    // Update category button appearance

    private void updateCategoryStyles() {

        int selectedBackground =
                Color.parseColor("#35180D");

        int unselectedBackground =
                Color.parseColor("#F3E5D3");

        int selectedText = Color.parseColor("#FFF1DE");

        int unselectedText =
                Color.parseColor("#70412B");

        setCategoryStyle(
                R.id.btnCategoryAll,
                "all",
                selectedBackground,
                unselectedBackground,
                selectedText,
                unselectedText
        );

        setCategoryStyle(
                R.id.btnCategoryCoffee,
                "coffee",
                selectedBackground,
                unselectedBackground,
                selectedText,
                unselectedText
        );

        setCategoryStyle(
                R.id.btnCategoryTea,
                "tea",
                selectedBackground,
                unselectedBackground,
                selectedText,
                unselectedText
        );

        setCategoryStyle(
                R.id.btnCategorySnacks,
                "snacks",
                selectedBackground,
                unselectedBackground,
                selectedText,
                unselectedText
        );

        setCategoryStyle(
                R.id.btnCategoryMeals,
                "meals",
                selectedBackground,
                unselectedBackground,
                selectedText,
                unselectedText
        );
    }

    private void setCategoryStyle(
            int buttonId,
            String category,
            int selectedBackground,
            int unselectedBackground,
            int selectedText,
            int unselectedText) {

        Button button = findViewById(buttonId);

        if (button == null) {
            return;
        }

        boolean isSelected =
                selectedCategory.equals(category);

        button.setBackgroundTintList(
                ColorStateList.valueOf(
                        isSelected
                                ? selectedBackground
                                : unselectedBackground
                )
        );

        button.setTextColor(
                isSelected ? selectedText : unselectedText
        );
    }

    private void reportUnavailableMenuItem(String itemName) {
        new AlertDialog.Builder(this)
                .setTitle("Report Unavailable Item")
                .setMessage("Notify the Administrator that '" + itemName + "' is currently unavailable?")
                .setNegativeButton("Cancel", null)
                .setPositiveButton("Report", (d, w) -> ApiClient.createShortageReport(
                        itemName,
                        0,
                        "menu",
                        1,
                        "Reported unavailable by Staff",
                        new ApiClient.Callback<com.example.cafemanagement.admin.AdminModels.ShortageReport>() {
                            @Override
                            public void onSuccess(com.example.cafemanagement.admin.AdminModels.ShortageReport result) {
                                Toast.makeText(ManageMenuActivity.this,
                                        "Reported '" + itemName + "' to Administrator.",
                                        Toast.LENGTH_SHORT).show();
                            }

                            @Override
                            public void onError(String message) {
                                Toast.makeText(ManageMenuActivity.this, message, Toast.LENGTH_SHORT).show();
                            }
                        }
                ))
                .show();
    }
}
