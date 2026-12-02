
package com.example.cafemanagement;

import android.os.Bundle;
import android.widget.Button;
import android.widget.TextView;
import android.widget.Toast;

import androidx.appcompat.app.AppCompatActivity;

import java.util.LinkedHashMap;
import java.util.Map;

public class NewOrderActivity extends AppCompatActivity {

    // Store menu item prices
    private final Map<String, Integer> prices = new LinkedHashMap<>();

    // Store quantities of selected items
    private final Map<String, Integer> cart = new LinkedHashMap<>();

    private TextView txtCartItems;
    private TextView txtTotal;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_new_order);

        // Connect XML components
        txtCartItems = findViewById(R.id.txtCartItems);
        txtTotal = findViewById(R.id.txtTotal);

        Button btnCappuccino = findViewById(R.id.btnAddCappuccino);
        Button btnColdCoffee = findViewById(R.id.btnAddColdCoffee);
        Button btnSandwich = findViewById(R.id.btnAddSandwich);

        // Menu prices (temporary sample data)
        prices.put("Cappuccino", 450);
        prices.put("Cold Coffee", 550);
        prices.put("Club Sandwich", 650);

        // Add item click listeners
        btnCappuccino.setOnClickListener(v ->
                addItem("Cappuccino"));

        btnColdCoffee.setOnClickListener(v ->
                addItem("Cold Coffee"));

        btnSandwich.setOnClickListener(v ->
                addItem("Club Sandwich"));

        // Back button
        findViewById(R.id.btnBack).setOnClickListener(v ->
                finish());

        // Place order (temporary test action)
        findViewById(R.id.btnPlaceOrder).setOnClickListener(v -> {

            if (cart.isEmpty()) {
                Toast.makeText(this,
                        "Please add items first",
                        Toast.LENGTH_SHORT).show();
            } else {
                Toast.makeText(this,
                        "Order prepared successfully!",
                        Toast.LENGTH_SHORT).show();
            }

        });

    }

    // Add item to cart
    private void addItem(String itemName) {

        int currentQuantity = cart.containsKey(itemName)
                ? cart.get(itemName) : 0;

        cart.put(itemName, currentQuantity + 1);

        updateCart();

    }

    // Update order summary and total
    private void updateCart() {

        StringBuilder summary = new StringBuilder();

        int total = 0;

        for (String item : cart.keySet()) {

            int quantity = cart.get(item);
            int price = prices.get(item);

            int subtotal = quantity * price;

            total += subtotal;

            summary.append(item)
                    .append(" x ")
                    .append(quantity)
                    .append(" = Rs. ")
                    .append(subtotal)
                    .append("\n\n");

        }

        txtCartItems.setText(summary.toString());

        txtTotal.setText("Rs. " + total);

    }

}
