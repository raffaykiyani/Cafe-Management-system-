package com.example.cafemanagement.ai;

import com.example.cafemanagement.api.SessionManager;

/**
 * Main orchestrator for Cafe House's from-scratch, role-scoped AI Assistant.
 */
public final class ChatbotEngine {

    public interface ResponseCallback {
        void onResponse(ReasoningAndDraftingEngine.AiResponse response);
    }

    private final SemanticQueryPlanner planner = new SemanticQueryPlanner();
    private final ReasoningAndDraftingEngine reasoner = new ReasoningAndDraftingEngine();
    private final SemanticQueryPlanner.ConversationContext context = new SemanticQueryPlanner.ConversationContext();
    private final FirestoreKnowledgeTools.SnapshotProvider snapshotProvider;
    private final LocalModelAdapter localModel;

    public ChatbotEngine() {
        this(null, new LocalModelAdapter.NoOp());
    }

    public ChatbotEngine(FirestoreKnowledgeTools.SnapshotProvider snapshotProvider, LocalModelAdapter localModel) {
        this.snapshotProvider = snapshotProvider;
        this.localModel = localModel != null ? localModel : new LocalModelAdapter.NoOp();
    }

    public void resetContext() {
        context.clear();
    }

    public void ask(String rawQuestion, SessionManager session, FirestoreKnowledgeTools liveTools, ResponseCallback callback) {
        UserRole role = session != null ? UserRole.fromRoleString(session.getRole()) : UserRole.STAFF;
        String uid = session != null ? session.getUid() : "";
        String name = session != null ? session.getName() : "Team Member";

        FirestoreKnowledgeTools.SnapshotCallback onSnap = snap -> {
            SemanticQueryPlanner.QueryPlan plan = planner.plan(rawQuestion, snap, context);
            context.recordTurn(rawQuestion == null ? "" : rawQuestion.trim(), plan);
            ReasoningAndDraftingEngine.AiResponse resp = reasoner.reason(plan, snap, localModel);
            callback.onResponse(resp);
        };

        if (snapshotProvider != null) {
            snapshotProvider.fetchSnapshot(role, uid, name, onSnap);
        } else {
            liveTools.fetchLiveSnapshot(session, onSnap);
        }
    }
}
