package com.example.cafemanagement;

import android.content.Intent;
import android.os.Bundle;
import android.widget.Toast;

import androidx.activity.EdgeToEdge;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.graphics.Insets;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowInsetsCompat;

public class MainActivity extends AppCompatActivity {

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);

        EdgeToEdge.enable(this);
        setContentView(R.layout.activity_main);

        // Quick Action: New Order
        findViewById(R.id.btnNewOrder).setOnClickListener(v -> {
            Intent intent = new Intent(
                    MainActivity.this,
                    NewOrderActivity.class
            );
            startActivity(intent);
        });

        // Quick Action: Manage Menu
        findViewById(R.id.btnMenu).setOnClickListener(v -> {
            Intent intent = new Intent(
                    MainActivity.this,
                    ManageMenuActivity.class
            );
            startActivity(intent);
        });

//        // Quick Action: Manage Tables
//        findViewById(R.id.btnTables).setOnClickListener(v -> {
//            Intent intent = new Intent(
//                    MainActivity.this,
//                    ManageTablesActivity.class
//            );
//            startActivity(intent);
//        });

        // Quick Action: Manage Inventory
        findViewById(R.id.btnInventory).setOnClickListener(v -> {
            Intent intent = new Intent(
                    MainActivity.this,
                    ManageInventoryActivity.class
            );
            startActivity(intent);
        });

        // Bottom Navigation: Home
        findViewById(R.id.navHome).setOnClickListener(v -> {
            Toast.makeText(
                    MainActivity.this,
                    "Home Selected",
                    Toast.LENGTH_SHORT
            ).show();
        });

        // Bottom Navigation: Orders
        findViewById(R.id.navOrders).setOnClickListener(v -> {
            Toast.makeText(
                    MainActivity.this,
                    "Orders Selected",
                    Toast.LENGTH_SHORT
            ).show();
        });

        // Bottom Navigation: Reports
        findViewById(R.id.navReports).setOnClickListener(v -> {
            Toast.makeText(
                    MainActivity.this,
                    "Reports Selected",
                    Toast.LENGTH_SHORT
            ).show();
        });

        // Bottom Navigation: Profile
        findViewById(R.id.navProfile).setOnClickListener(v -> {
            Toast.makeText(
                    MainActivity.this,
                    "Profile Selected",
                    Toast.LENGTH_SHORT
            ).show();
        });

        // Handle system bar insets
        ViewCompat.setOnApplyWindowInsetsListener(
                findViewById(R.id.main),
                (v, insets) -> {

                    Insets systemBars = insets.getInsets(
                            WindowInsetsCompat.Type.systemBars()
                    );

                    v.setPadding(
                            systemBars.left,
                            systemBars.top,
                            systemBars.right,
                            systemBars.bottom
                    );

                    return insets;
                }
        );
    }
}
