"""Seed initial Firestore data matching the CafeManagement Android app.

Usage (from backend/):
    .venv\\Scripts\\python.exe scripts\\seed_firestore.py
"""

from __future__ import annotations

import sys
from pathlib import Path

BACKEND_ROOT = Path(__file__).resolve().parent.parent
if str(BACKEND_ROOT) not in sys.path:
    sys.path.insert(0, str(BACKEND_ROOT))

from app.firebase_client import firebase_manager
from app.schemas.inventory import InventoryItemCreate
from app.services import inventory_service, menu_service, table_service

STARTER_INVENTORY = [
    InventoryItemCreate(
        name="Arabica Coffee Beans",
        description="Medium roast whole espresso beans",
        quantity=6.0,
        unit="kg",
        price=3200.0,
        minimumStock=2.0,
    ),
    InventoryItemCreate(
        name="Fresh Whole Milk",
        description="Daily dairy supply for lattes and cappuccinos",
        quantity=4.0,
        unit="litres",
        price=220.0,
        minimumStock=5.0,
    ),
    InventoryItemCreate(
        name="Sandwich Bread Loaves",
        description="Sliced white & whole-wheat sandwich loaves",
        quantity=3.0,
        unit="packs",
        price=180.0,
        minimumStock=6.0,
    ),
    InventoryItemCreate(
        name="White Sugar",
        description="Fine granulated sugar for beverages",
        quantity=10.0,
        unit="kg",
        price=160.0,
        minimumStock=3.0,
    ),
]


def main() -> None:
    firebase_manager.initialize()
    db = firebase_manager.get_db()
    print(f"Seeding database in '{firebase_manager.mode}' mode...")

    tables = table_service.ensure_default_tables(db)
    print(f"Tables ready: {len(tables)}")

    menu_items = menu_service.ensure_default_menu(db)
    print(f"Menu items ready: {len(menu_items)}")

    existing_inv = inventory_service.list_inventory_items(db)
    if existing_inv.summary.totalItems == 0:
        for item in STARTER_INVENTORY:
            inventory_service.create_inventory_item(db, item)
        print(f"Seeded {len(STARTER_INVENTORY)} starter inventory items.")
    else:
        print(f"Inventory already populated ({existing_inv.summary.totalItems} items).")

    print("Seeding complete!")


if __name__ == "__main__":
    main()
