package com.example.cafemanagement;

import android.os.Bundle;
import android.text.Editable;
import android.text.TextWatcher;
import android.view.View;
import android.widget.Button;
import android.widget.EditText;
import android.widget.TextView;
import android.graphics.Color;
import android.content.res.ColorStateList;

import androidx.appcompat.app.AppCompatActivity;

import java.util.Locale;

public class ManageMenuActivity extends AppCompatActivity {

    private EditText edtSearchMenu;

    private View cardCappuccino;
    private View cardColdCoffee;
    private View cardSandwich;

    private TextView txtNoItems;

    private String selectedCategory = "all";
    private String searchQuery = "";

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_manage_menu);

        // Initialize views
        edtSearchMenu = findViewById(R.id.edtSearchMenu);

        cardCappuccino = findViewById(R.id.cardCappuccino);
        cardColdCoffee = findViewById(R.id.cardColdCoffee);
        cardSandwich = findViewById(R.id.cardSandwich);

        txtNoItems = findViewById(R.id.txtNoItems);

        // Back button
        View btnBack = findViewById(R.id.btnBack);

        if (btnBack != null) {
            btnBack.setOnClickListener(v -> finish());
        }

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
                    CharSequence s, int start, int count, int after) {
            }

            @Override
            public void onTextChanged(
                    CharSequence s, int start, int before, int count) {

                searchQuery = s.toString();
                filterMenuItems();
            }

            @Override
            public void afterTextChanged(Editable s) {
            }
        });

        // Initial display
        filterMenuItems();
    }

    // Filter menu items by category and search text
    private void filterMenuItems() {

        String search = searchQuery.trim().toLowerCase(Locale.ROOT);

        boolean showCappuccino =
                (selectedCategory.equals("all")
                        || selectedCategory.equals("coffee"))
                        && ("cappuccino freshly brewed coffee".contains(search)
                        || search.isEmpty());

        boolean showColdCoffee =
                (selectedCategory.equals("all")
                        || selectedCategory.equals("coffee"))
                        && ("cold coffee chilled coffee delight".contains(search)
                        || search.isEmpty());

        boolean showSandwich =
                (selectedCategory.equals("all")
                        || selectedCategory.equals("meals")
                        || selectedCategory.equals("snacks"))
                        && ("club sandwich fresh and delicious".contains(search)
                        || search.isEmpty());

        // Show or hide cards
        cardCappuccino.setVisibility(
                showCappuccino ? View.VISIBLE : View.GONE);

        cardColdCoffee.setVisibility(
                showColdCoffee ? View.VISIBLE : View.GONE);

        cardSandwich.setVisibility(
                showSandwich ? View.VISIBLE : View.GONE);

        // No results message
        boolean noItemsFound =
                !showCappuccino && !showColdCoffee && !showSandwich;

        txtNoItems.setVisibility(
                noItemsFound ? View.VISIBLE : View.GONE);

        // Update category button appearance
        updateCategoryStyles();
    }

    // Update selected and unselected category colors
    private void updateCategoryStyles() {

        int selectedBackground = Color.parseColor("#382016");
        int unselectedBackground = Color.parseColor("#E7D8C5");

        int selectedText = Color.WHITE;
        int unselectedText = Color.parseColor("#382016");

        setCategoryStyle(
                R.id.btnCategoryAll, "all",
                selectedBackground, unselectedBackground,
                selectedText, unselectedText
        );

        setCategoryStyle(
                R.id.btnCategoryCoffee, "coffee",
                selectedBackground, unselectedBackground,
                selectedText, unselectedText
        );

        setCategoryStyle(
                R.id.btnCategoryTea, "tea",
                selectedBackground, unselectedBackground,
                selectedText, unselectedText
        );

        setCategoryStyle(
                R.id.btnCategorySnacks, "snacks",
                selectedBackground, unselectedBackground,
                selectedText, unselectedText
        );

        setCategoryStyle(
                R.id.btnCategoryMeals, "meals",
                selectedBackground, unselectedBackground,
                selectedText, unselectedText
        );
    }

    // Apply style to an individual category button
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

        boolean isSelected = selectedCategory.equals(category);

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
}
