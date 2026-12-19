"""Comprehensive API tests covering every Android screen's backend workflow."""

from __future__ import annotations

from datetime import date, timedelta

import pytest
from fastapi.testclient import TestClient

from app.firebase_client import firebase_manager
from app.main import app


@pytest.fixture(autouse=True)
def reset_memory_db():
    firebase_manager.reset_for_testing(use_memory=True)
    yield
    firebase_manager.reset_for_testing(use_memory=True)


@pytest.fixture()
def client() -> TestClient:
    with TestClient(app) as test_client:
        yield test_client


def _tomorrow() -> str:
    return (date.today() + timedelta(days=1)).strftime("%Y-%m-%d")


def _register_headers(client: TestClient, email: str, role: str) -> dict[str, str]:
    res = client.post(
        "/api/v1/auth/register",
        json={
            "name": f"Test {role}",
            "email": email,
            "password": "Password123!",
            "role": role,
        },
    )
    assert res.status_code == 201
    return {"Authorization": f"Bearer {res.json()['accessToken']}"}


def test_health_check(client: TestClient):
    res = client.get("/health")
    assert res.status_code == 200
    body = res.json()
    assert body["status"] == "ok"
    assert body["firebaseProjectId"] == "ai-cafe-management-system"
    assert body["storageMode"] == "memory"


def test_dashboard_initial_state(client: TestClient):
    res = client.get("/api/v1/dashboard")
    assert res.status_code == 200
    body = res.json()
    assert body["totalTables"] == 12
    assert body["occupiedTables"] == 4
    assert body["availableTables"] == 8
    assert body["todayOrders"] == 0
    assert body["lowStockCount"] == 0
    assert body["recentOrders"] == []


def test_orders_full_lifecycle_payment_and_bill(client: TestClient):
    # Create an order
    create_res = client.post(
        "/api/v1/orders",
        json={
            "tableName": "Table 02",
            "items": {"Cappuccino": 2, "Club Sandwich": 1},
            "itemPrices": {"Cappuccino": 450, "Club Sandwich": 650},
            "total": 1550,
        },
    )
    assert create_res.status_code == 201
    order = create_res.json()
    assert order["orderNumber"] == 1001
    assert order["total"] == 1550.0
    assert order["status"] == "Pending"
    assert order["paymentStatus"] == "Unpaid"
    order_id = order["id"]

    # Update status Pending -> Preparing -> Ready
    r1 = client.patch(f"/api/v1/orders/{order_id}/status", json={"status": "Preparing"})
    assert r1.status_code == 200
    assert r1.json()["status"] == "Preparing"

    r2 = client.patch(f"/api/v1/orders/{order_id}/status", json={"status": "Ready"})
    assert r2.status_code == 200
    assert r2.json()["status"] == "Ready"

    # Record payment
    pay_res = client.post(
        f"/api/v1/orders/{order_id}/payment", json={"paymentMethod": "Card"}
    )
    assert pay_res.status_code == 200
    paid = pay_res.json()
    assert paid["paymentStatus"] == "Paid"
    assert paid["paymentMethod"] == "Card"
    assert paid["paidAt"] > 0

    # Duplicate payment rejected
    dup_pay = client.post(
        f"/api/v1/orders/{order_id}/payment", json={"paymentMethod": "Cash"}
    )
    assert dup_pay.status_code == 409

    # Generate invoice/bill
    bill_res = client.get(f"/api/v1/orders/{order_id}/bill")
    assert bill_res.status_code == 200
    bill = bill_res.json()
    assert bill["orderNumber"] == 1001
    assert bill["total"] == 1550.0
    assert len(bill["lineItems"]) == 2

    # Dashboard reflects order & revenue
    dash = client.get("/api/v1/dashboard").json()
    assert dash["todayOrders"] == 1
    assert dash["readyOrders"] == 1
    assert dash["todayRevenue"] == 1550.0
    assert len(dash["recentOrders"]) == 1

    # List orders & filter
    list_res = client.get("/api/v1/orders", params={"status": "Ready", "scope": "today"})
    assert list_res.status_code == 200
    assert len(list_res.json()["orders"]) == 1
    assert list_res.json()["statistics"]["revenue"] == 1550.0

    # Cancel a second order and verify payment is forbidden
    o2 = client.post(
        "/api/v1/orders",
        json={
            "tableName": "Table 03",
            "items": {"Cold Coffee": 1},
            "itemPrices": {"Cold Coffee": 550},
        },
    ).json()
    assert o2["orderNumber"] == 1002
    client.patch(f"/api/v1/orders/{o2['id']}/status", json={"status": "Cancelled"})
    bad_pay = client.post(
        f"/api/v1/orders/{o2['id']}/payment", json={"paymentMethod": "Cash"}
    )
    assert bad_pay.status_code == 400


def test_menu_crud_and_filtering(client: TestClient):
    admin_headers = _register_headers(client, "admin_menu@cafehouse.local", "Administrator")
    init = client.post("/api/v1/menu/initialize")
    assert init.status_code == 200
    assert init.json()["total"] == 3

    created = client.post(
        "/api/v1/menu",
        headers=admin_headers,
        json={
            "name": "Green Tea",
            "description": "Freshly brewed organic green tea.",
            "price": 250,
            "category": "Tea",
            "imageUrl": "content://sample/green_tea",
        },
    )
    assert created.status_code == 201
    item_id = created.json()["id"]
    assert created.json()["category"] == "tea"

    tea_only = client.get("/api/v1/menu", params={"category": "tea"}).json()
    assert tea_only["total"] == 1
    assert tea_only["items"][0]["name"] == "Green Tea"

    updated = client.put(
        f"/api/v1/menu/{item_id}", headers=admin_headers, json={"price": 290}
    )
    assert updated.status_code == 200
    assert updated.json()["price"] == 290.0

    deleted = client.delete(f"/api/v1/menu/{item_id}", headers=admin_headers)
    assert deleted.status_code == 200
    assert deleted.json()["deleted"] is True


def test_inventory_crud_and_low_stock_alerts(client: TestClient):
    admin_headers = _register_headers(client, "admin_inv@cafehouse.local", "Administrator")
    # Critical item (quantity <= 50% of minStock)
    r1 = client.post(
        "/api/v1/inventory",
        headers=admin_headers,
        json={
            "name": "Espresso Beans",
            "quantity": 1.0,
            "unit": "kg",
            "price": 3000,
            "minimumStock": 4.0,
        },
    )
    assert r1.status_code == 201
    assert r1.json()["stockStatus"] == "CRITICAL"

    # Healthy item
    r2 = client.post(
        "/api/v1/inventory",
        headers=admin_headers,
        json={
            "name": "Milk",
            "quantity": 10.0,
            "unit": "litres",
            "price": 220,
            "minimumStock": 4.0,
        },
    )
    assert r2.status_code == 201
    assert r2.json()["stockStatus"] == "IN STOCK"

    listed = client.get("/api/v1/inventory").json()
    assert listed["summary"]["totalItems"] == 2
    assert listed["summary"]["lowStockCount"] == 1
    assert listed["summary"]["criticalStockCount"] == 1
    assert listed["summary"]["totalInventoryValue"] == 5200.0

    # Update milk quantity down to low stock
    milk_id = r2.json()["id"]
    upd = client.put(f"/api/v1/inventory/{milk_id}", json={"quantity": 3.5})
    assert upd.status_code == 200
    assert upd.json()["stockStatus"] == "LOW STOCK"

    # Dashboard reflects 2 low stock items
    dash = client.get("/api/v1/dashboard").json()
    assert dash["lowStockCount"] == 2

    # Delete item
    assert (
        client.delete(f"/api/v1/inventory/{milk_id}", headers=admin_headers).status_code
        == 200
    )


def test_tables_and_reservations_rules(client: TestClient):
    admin_headers = _register_headers(client, "admin_tbl@cafehouse.local", "Administrator")
    # Initialize default 12 tables
    tables_res = client.get("/api/v1/tables")
    assert tables_res.status_code == 200
    assert tables_res.json()["statistics"]["total"] == 12

    tomorrow = _tomorrow()

    # Create a new table with an initial reservation
    new_table = client.post(
        "/api/v1/tables",
        headers=admin_headers,
        json={
            "name": "Table 13",
            "seats": 6,
            "location": "Terrace",
            "initialReservation": {
                "customerName": "Ayesha Khan",
                "guests": 4,
                "date": tomorrow,
                "startTime": "18:00",
                "endTime": "20:00",
            },
        },
    )
    assert new_table.status_code == 201
    t13 = new_table.json()
    assert t13["status"] == "Reserved"

    # Duplicate table name fails
    dup = client.post(
        "/api/v1/tables",
        headers=admin_headers,
        json={"name": "table 13", "seats": 4, "location": "Indoor"},
    )
    assert dup.status_code == 409

    # Overlapping reservation fails
    overlap = client.post(
        "/api/v1/reservations",
        json={
            "tableName": "Table 13",
            "customerName": "Ali",
            "guests": 2,
            "date": tomorrow,
            "startTime": "19:00",
            "endTime": "21:00",
        },
    )
    assert overlap.status_code == 409

    # Non-overlapping reservation succeeds
    second = client.post(
        "/api/v1/reservations",
        json={
            "tableName": "Table 13",
            "customerName": "Ali",
            "guests": 2,
            "date": tomorrow,
            "startTime": "20:00",
            "endTime": "21:30",
        },
    )
    assert second.status_code == 201

    # Cannot mark Reserved table Available while active reservations exist
    bad_status = client.patch(
        f"/api/v1/tables/{t13['id']}/status", json={"status": "Available"}
    )
    assert bad_status.status_code == 400

    # Cancel both reservations -> Table 13 returns to Available
    all_res = client.get("/api/v1/reservations", params={"table_name": "Table 13"}).json()
    assert len(all_res["reservations"]) == 2
    for res_item in all_res["reservations"]:
        c = client.post(f"/api/v1/reservations/{res_item['id']}/cancel")
        assert c.status_code == 200
        assert c.json()["status"] == "Cancelled"

    refreshed = client.get("/api/v1/tables", params={"search": "Table 13"}).json()
    assert refreshed["tables"][0]["status"] == "Available"


def test_reports_and_ai_summary(client: TestClient):
    o = client.post(
        "/api/v1/orders",
        json={
            "tableName": "Table 01",
            "items": {"Cappuccino": 3, "Cold Coffee": 1},
            "itemPrices": {"Cappuccino": 450, "Cold Coffee": 550},
        },
    ).json()
    client.patch(f"/api/v1/orders/{o['id']}/status", json={"status": "Completed"})
    client.post(f"/api/v1/orders/{o['id']}/payment", json={"paymentMethod": "Cash"})

    report = client.get("/api/v1/reports", params={"period": "today"}).json()
    assert report["summary"]["totalOrders"] == 1
    assert report["summary"]["completedOrders"] == 1
    assert report["summary"]["totalRevenue"] == 1900.0
    assert report["bestSellingItems"][0]["name"] == "Cappuccino"
    assert report["bestSellingItems"][0]["quantity"] == 3

    ai = client.post("/api/v1/reports/ai-summary", json={"period": "today"}).json()
    assert "Cappuccino" in ai["summary"]
    assert len(ai["highlights"]) >= 1
    assert len(ai["recommendations"]) >= 1


def test_staff_profile_and_logout(client: TestClient):
    profile = client.get("/api/v1/staff/profile").json()
    assert profile["name"] == "Staff Member"
    assert profile["initial"] == "S"

    updated = client.put(
        "/api/v1/staff/profile",
        json={"name": "Bilal Ahmed", "phone": "0300-1234567", "shift": "Evening"},
    ).json()
    assert updated["name"] == "Bilal Ahmed"
    assert updated["phone"] == "0300-1234567"
    assert updated["initial"] == "B"

    logout_res = client.post("/api/v1/staff/logout").json()
    assert logout_res["success"] is True


def test_jwt_register_login_refresh_and_logout(client: TestClient):
    # Default demo login works out of the box
    demo_login = client.post(
        "/api/v1/auth/login",
        json={"email": "staff@cafehouse.local", "password": "Cafe@1234"},
    )
    assert demo_login.status_code == 200
    demo_data = demo_login.json()
    assert demo_data["tokenType"] == "Bearer"
    assert demo_data["accessToken"]
    assert demo_data["refreshToken"]
    assert demo_data["user"]["email"] == "staff@cafehouse.local"

    # Register a new staff account
    reg = client.post(
        "/api/v1/auth/register",
        json={
            "name": "Zara Malik",
            "email": "zara@cafehouse.local",
            "password": "StrongPassword1!",
            "role": "Shift Manager",
        },
    )
    assert reg.status_code == 201
    tokens = reg.json()
    access_token = tokens["accessToken"]
    refresh_token = tokens["refreshToken"]
    assert tokens["user"]["name"] == "Zara Malik"
    assert tokens["user"]["role"] == "Shift Manager"
    assert tokens["user"]["initial"] == "Z"

    # Duplicate email fails with 409
    dup = client.post(
        "/api/v1/auth/register",
        json={
            "name": "Another",
            "email": "ZARA@cafehouse.local",
            "password": "Password123",
        },
    )
    assert dup.status_code == 409

    # Wrong password rejected with 401
    bad_pw = client.post(
        "/api/v1/auth/login",
        json={"email": "zara@cafehouse.local", "password": "WrongPassword"},
    )
    assert bad_pw.status_code == 401

    # /auth/me validates Bearer JWT and returns authenticated user
    headers = {"Authorization": f"Bearer {access_token}"}
    me = client.get("/api/v1/auth/me", headers=headers)
    assert me.status_code == 200
    assert me.json()["email"] == "zara@cafehouse.local"

    # /auth/me without token fails with 401
    assert client.get("/api/v1/auth/me").status_code == 401

    # Refresh token issues a fresh access token
    refreshed = client.post(
        "/api/v1/auth/refresh",
        json={"refreshToken": refresh_token},
    )
    assert refreshed.status_code == 200
    new_access = refreshed.json()["accessToken"]
    assert new_access
    assert client.get(
        "/api/v1/staff/profile",
        headers={"Authorization": f"Bearer {new_access}"},
    ).json()["name"] == "Zara Malik"

    # Logout revokes session -> previously valid JWTs are immediately rejected with 401
    lo = client.post(
        "/api/v1/auth/logout",
        headers={"Authorization": f"Bearer {new_access}"},
    )
    assert lo.status_code == 200
    assert lo.json()["tokensRevoked"] is True

    revoked_check = client.get(
        "/api/v1/auth/me",
        headers={"Authorization": f"Bearer {new_access}"},
    )
    assert revoked_check.status_code == 401

    revoked_refresh = client.post(
        "/api/v1/auth/refresh",
        json={"refreshToken": refresh_token},
    )
    assert revoked_refresh.status_code == 401


def test_staff_permissions_and_server_order_pricing(client: TestClient):
    staff_headers = _register_headers(client, "staff_perm@cafehouse.local", "staff")
    admin_headers = _register_headers(client, "admin_perm@cafehouse.local", "Administrator")

    # Initialize menu & create one inventory item + table as Admin
    client.post("/api/v1/menu/initialize")
    inv = client.post(
        "/api/v1/inventory",
        headers=admin_headers,
        json={"name": "Sugar", "quantity": 5.0, "unit": "kg", "price": 150, "minimumStock": 2.0},
    ).json()
    tbl = client.post(
        "/api/v1/tables",
        headers=admin_headers,
        json={"name": "Table 99", "seats": 4, "location": "Indoor"},
    ).json()

    # Staff cannot create/edit/delete menu items
    assert client.post(
        "/api/v1/menu",
        headers=staff_headers,
        json={"name": "Hack", "description": "x", "price": 1, "category": "coffee"},
    ).status_code == 403
    assert client.put(
        "/api/v1/menu/menu-cappuccino", headers=staff_headers, json={"price": 1}
    ).status_code == 403
    assert client.delete("/api/v1/menu/menu-cappuccino", headers=staff_headers).status_code == 403

    # Staff cannot add/edit/delete tables (but can update operational status)
    assert client.post(
        "/api/v1/tables",
        headers=staff_headers,
        json={"name": "Table X", "seats": 2, "location": "Indoor"},
    ).status_code == 403
    assert client.put(
        f"/api/v1/tables/{tbl['id']}", headers=staff_headers, json={"seats": 10}
    ).status_code == 403
    assert client.delete(f"/api/v1/tables/{tbl['id']}", headers=staff_headers).status_code == 403
    assert client.patch(
        f"/api/v1/tables/{tbl['id']}/status",
        headers=staff_headers,
        json={"status": "Occupied"},
    ).status_code == 200

    # Staff cannot add/delete inventory or change minimumStock
    assert client.post(
        "/api/v1/inventory",
        headers=staff_headers,
        json={"name": "Salt", "quantity": 1, "unit": "kg", "price": 50, "minimumStock": 1},
    ).status_code == 403
    assert client.put(
        f"/api/v1/inventory/{inv['id']}",
        headers=staff_headers,
        json={"minimumStock": 99.0},
    ).status_code == 403
    assert client.delete(f"/api/v1/inventory/{inv['id']}", headers=staff_headers).status_code == 403

    # Staff cannot change own role
    assert client.put(
        "/api/v1/staff/profile",
        headers=staff_headers,
        json={"role": "Administrator"},
    ).status_code == 403

    # Order creation uses server-side menu prices (ignores tampered client prices/total)
    order_res = client.post(
        "/api/v1/orders",
        headers=staff_headers,
        json={
            "tableName": "Table 99",
            "items": {"Cappuccino": 2},
            "itemPrices": {"Cappuccino": 1},
            "total": 2,
        },
    )
    assert order_res.status_code == 201
    assert order_res.json()["total"] == 900.0
    assert order_res.json()["itemPrices"]["Cappuccino"] == 450.0


def test_admin_ai_assistant_from_scratch(client: TestClient):
    staff_headers = _register_headers(client, "staff_ai@cafehouse.local", "staff")
    admin_headers = _register_headers(client, "admin_ai@cafehouse.local", "Administrator")

    # Staff is blocked from Administrator AI Assistant
    assert client.post(
        "/api/v1/assistant/ask",
        headers=staff_headers,
        json={"question": "What are today's sales?"},
    ).status_code == 403

    # Seed an order + payment
    client.post("/api/v1/menu/initialize")
    order = client.post(
        "/api/v1/orders",
        headers=staff_headers,
        json={"tableName": "Table 01", "items": {"Cappuccino": 2}},
    ).json()
    client.post(
        f"/api/v1/orders/{order['id']}/payment",
        headers=staff_headers,
        json={"paymentMethod": "Cash"},
    )

    # Supported questions return real Firestore-backed answers
    sales_res = client.post(
        "/api/v1/assistant/ask",
        headers=admin_headers,
        json={"question": "What are today's sales?"},
    )
    assert sales_res.status_code == 200
    assert "900" in sales_res.json()["answer"]

    menu_res = client.post(
        "/api/v1/assistant/ask",
        headers=admin_headers,
        json={"question": "Which item sells the most?"},
    )
    assert menu_res.status_code == 200
    assert "Cappuccino" in menu_res.json()["answer"]

    # Unsupported question is handled honestly
    unk_res = client.post(
        "/api/v1/assistant/ask",
        headers=admin_headers,
        json={"question": "What is the weather in Tokyo?"},
    )
    assert unk_res.status_code == 200
    assert unk_res.json()["intent"] == "unsupported"
