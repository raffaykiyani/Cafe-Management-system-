package com.example.cafemanagement.ai;

import org.junit.Test;

import java.util.Collections;
import java.util.HashMap;
import java.util.Map;

import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

/**
 * JVM unit tests for Cafe House's from-scratch ChatbotEngine:
 * - Typos & unseen phrasing for Admin and Staff
 * - Multi-turn follow-ups and operational math / what-if prompts
 * - Strict RBAC denial for Staff asking Admin-only financial/roster queries
 * - Empty and offline Firestore states
 */
public class ChatbotEngineTest {

    private AiKnowledgeSnapshot sampleSnapshot(UserRole role, boolean offline) {
        AiKnowledgeSnapshot snap = new AiKnowledgeSnapshot(
                role,
                role == UserRole.ADMIN ? "Raffay" : "Ali",
                System.currentTimeMillis(),
                offline,
                offline ? "Network timeout" : ""
        );
        if (offline) return snap;

        long now = System.currentTimeMillis();
        Map<String, Integer> cappuccinoOrder = new HashMap<>();
        cappuccinoOrder.put("Cappuccino", 2);
        snap.orders.add(new AiKnowledgeSnapshot.OrderRecord(
                1001, "Table 04", "Preparing",
                role == UserRole.ADMIN ? "Paid" : "Hidden",
                role == UserRole.ADMIN ? 1100.0 : 0.0,
                now - 60_000L,
                cappuccinoOrder
        ));

        Map<String, Integer> sandwichOrder = new HashMap<>();
        sandwichOrder.put("Club Sandwich", 1);
        snap.orders.add(new AiKnowledgeSnapshot.OrderRecord(
                1002, "Table 02", "Pending",
                role == UserRole.ADMIN ? "Paid" : "Hidden",
                role == UserRole.ADMIN ? 750.0 : 0.0,
                now - 120_000L,
                sandwichOrder
        ));

        snap.menuItems.add(new AiKnowledgeSnapshot.MenuRecord("Cappuccino", "Coffee", 550.0, true, "Double espresso + steamed milk"));
        snap.menuItems.add(new AiKnowledgeSnapshot.MenuRecord("Club Sandwich", "Kitchen", 750.0, true, "Grilled chicken"));

        snap.tables.add(new AiKnowledgeSnapshot.TableRecord("Table 01", 4, "Available", "Indoor", 0));
        snap.tables.add(new AiKnowledgeSnapshot.TableRecord("Table 04", 4, "Occupied", "Indoor", 2));

        snap.inventoryItems.add(new AiKnowledgeSnapshot.InventoryRecord("Whole Milk", 2.0, 5.0, "liters"));
        snap.shortageReports.add(new AiKnowledgeSnapshot.ShortageRecord("Whole Milk", "Pending", 10.0, "liters"));
        snap.myShifts.add(new AiKnowledgeSnapshot.ShiftRecord("Ali", "Morning", "Active", now - 3600_000L, 0L));

        if (role == UserRole.ADMIN) {
            snap.staffMembers.add(new AiKnowledgeSnapshot.StaffRecord("Ali", "ali@cafe.local", "Barista", "Morning", true, true));
            snap.loyaltyCustomerCount = 12;
            snap.loyaltyTotalPoints = 480;
        }
        return snap;
    }

    private ReasoningAndDraftingEngine.AiResponse askWithSnapshot(ChatbotEngine engine, String query, AiKnowledgeSnapshot snap) {
        final ReasoningAndDraftingEngine.AiResponse[] holder = new ReasoningAndDraftingEngine.AiResponse[1];
        ChatbotEngine testEngine = new ChatbotEngine((role, uid, name, cb) -> cb.onResult(snap), new LocalModelAdapter.NoOp());
        testEngine.ask(query, null, null, resp -> holder[0] = resp);
        return holder[0];
    }

    @Test
    public void adminTypoAndRevenueQuery_computesExactPaidRevenue() {
        AiKnowledgeSnapshot snap = sampleSnapshot(UserRole.ADMIN, false);
        ReasoningAndDraftingEngine.AiResponse resp = askWithSnapshot(
                new ChatbotEngine(),
                "how much revnue did we make toady?",
                snap
        );
        assertFalse(resp.rbacDenied);
        assertTrue(resp.answer.contains("Rs. 1850"));
        assertTrue(resp.dataScopeUsed.contains("Orders (Today)"));
    }

    @Test
    public void staffRbacDenial_blocksRevenueAndStaffRoster() {
        AiKnowledgeSnapshot snap = sampleSnapshot(UserRole.STAFF, false);
        ReasoningAndDraftingEngine.AiResponse revResp = askWithSnapshot(
                new ChatbotEngine(),
                "What is today's total revenue and Z-report?",
                snap
        );
        assertTrue(revResp.rbacDenied);
        assertTrue(revResp.answer.contains("Access Restricted"));

        ReasoningAndDraftingEngine.AiResponse rosterResp = askWithSnapshot(
                new ChatbotEngine(),
                "Show me all staff emails and payroll",
                snap
        );
        assertTrue(rosterResp.rbacDenied);
    }

    @Test
    public void staffOperationalAndMultiTurnFollowUp_worksWithoutHardcodedFaq() {
        AiKnowledgeSnapshot snap = sampleSnapshot(UserRole.STAFF, false);
        final ReasoningAndDraftingEngine.AiResponse[] holder = new ReasoningAndDraftingEngine.AiResponse[1];
        ChatbotEngine engine = new ChatbotEngine((role, uid, name, cb) -> cb.onResult(snap), new LocalModelAdapter.NoOp());

        // Turn 1: Ask about Table 4
        engine.ask("What is happening at Table 4?", null, null, resp -> holder[0] = resp);
        assertFalse(holder[0].rbacDenied);
        assertTrue(holder[0].answer.contains("Table 04"));
        assertTrue(holder[0].answer.contains("Occupied"));

        // Turn 2: Follow-up referencing context ("and what orders are there?")
        engine.ask("and what orders are pending there?", null, null, resp -> holder[0] = resp);
        assertFalse(holder[0].rbacDenied);
        assertTrue(holder[0].answer.contains("Table 04"));
        assertTrue(holder[0].answer.contains("#1001"));
    }

    @Test
    public void whatIfMathAndDrafting_handlesUnseenPrompts() {
        AiKnowledgeSnapshot snap = sampleSnapshot(UserRole.ADMIN, false);
        ReasoningAndDraftingEngine.AiResponse mathResp = askWithSnapshot(
                new ChatbotEngine(),
                "If we sell 10 more Cappuccino how much extra?",
                snap
        );
        assertTrue(mathResp.answer.contains("5500"));

        ReasoningAndDraftingEngine.AiResponse draftResp = askWithSnapshot(
                new ChatbotEngine(),
                "Draft a restock request note for low stock items",
                snap
        );
        assertTrue(draftResp.answer.contains("Whole Milk"));
    }

    @Test
    public void emptyAndOfflineFirestoreStates_handledGracefully() {
        AiKnowledgeSnapshot offlineSnap = sampleSnapshot(UserRole.ADMIN, true);
        ReasoningAndDraftingEngine.AiResponse offlineResp = askWithSnapshot(
                new ChatbotEngine(),
                "Show today's orders",
                offlineSnap
        );
        assertTrue(offlineResp.answer.contains("Unable to reach Cloud Firestore"));

        AiKnowledgeSnapshot emptySnap = new AiKnowledgeSnapshot(UserRole.STAFF, "Ali", System.currentTimeMillis(), false, "");
        ReasoningAndDraftingEngine.AiResponse emptyResp = askWithSnapshot(
                new ChatbotEngine(),
                "Show barista queue",
                emptySnap
        );
        assertTrue(emptyResp.answer.contains("No matching orders"));
    }
}
