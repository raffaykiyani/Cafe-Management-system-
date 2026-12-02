
package com.example.cafemanagement;

import android.os.Bundle;
import android.widget.Button;
import android.widget.TextView;
import android.widget.Toast;
import android.widget.ArrayAdapter;
import android.widget.Spinner;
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
        // Table selection
        Spinner spinnerTable = findViewById(R.id.spinnerTable);

        String[] tables = {
                "Select a Table",
                "Table 01",
                "Table 02",
                "Table 03",
                "Table 04",
                "Table 05",
                "Table 06",
                "Table 07",
                "Table 08",
                "Table 09",
                "Table 10",
                "Table 11",
                "Table 12"
        };

        ArrayAdapter<String> adapter = new ArrayAdapter<>(
                this,
                android.R.layout.simple_spinner_item,
                tables
        );

        adapter.setDropDownViewResource(
                android.R.layout.simple_spinner_dropdown_item
        );

        spinnerTable.setAdapter(adapter);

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

            String selectedTable = spinnerTable.getSelectedItem().toString();

            // Check table selection
            if (selectedTable.equals("Select a Table")) {

                Toast.makeText(this,
                        "Please select a table",
                        Toast.LENGTH_SHORT).show();

                return;
            }

            // Check cart
            if (cart.isEmpty()) {

                Toast.makeText(this,
                        "Please add items first",
                        Toast.LENGTH_SHORT).show();

                return;
            }

            // Calculate final amount
            int total = 0;

            for (String item : cart.keySet()) {
                total += cart.get(item) * prices.get(item);
            }

            Toast.makeText(this,
                    "Order prepared!\nTable: " + selectedTable +
                            "\nTotal: Rs. " + total,
                    Toast.LENGTH_LONG).show();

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
