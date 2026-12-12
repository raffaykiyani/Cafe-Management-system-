package com.example.cafemanagement;

import java.util.ArrayList;

public class InventoryData {

    public static final ArrayList<InventoryItem> items =
            new ArrayList<>();

    public static class InventoryItem {

        public String name;
        public String unit;
        public double quantity;
        public double price;
        public double minimumStock;

        public InventoryItem(
                String name,
                double quantity,
                String unit,
                double price,
                double minimumStock
        ) {
            this.name = name;
            this.quantity = quantity;
            this.unit = unit;
            this.price = price;
            this.minimumStock = minimumStock;
        }
    }

    public static int getLowStockCount() {

        int count = 0;

        for (InventoryItem item : items) {

            if (item.quantity <= item.minimumStock) {
                count++;
            }
        }

        return count;
    }
}
