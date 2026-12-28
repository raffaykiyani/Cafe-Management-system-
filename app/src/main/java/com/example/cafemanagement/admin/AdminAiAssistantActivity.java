package com.example.cafemanagement.admin;

import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.content.Intent;
import android.graphics.Color;
import android.os.Bundle;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.EditText;
import android.widget.ImageButton;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.view.GravityCompat;
import androidx.drawerlayout.widget.DrawerLayout;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.example.cafemanagement.LoginActivity;
import com.example.cafemanagement.R;
import com.example.cafemanagement.ai.ChatbotEngine;
import com.example.cafemanagement.ai.FirestoreKnowledgeTools;
import com.example.cafemanagement.ai.UserRole;
import com.example.cafemanagement.api.ApiClient;
import com.example.cafemanagement.api.SessionManager;
import com.google.android.material.navigation.NavigationView;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * Shared role-scoped Cafe House AI Assistant for both Administrator and Staff.
 * Uses the from-scratch ChatbotEngine (SemanticQueryPlanner + FirestoreKnowledgeTools + ReasoningAndDraftingEngine).
 */
public class AdminAiAssistantActivity extends AppCompatActivity {

    private DrawerLayout drawerLayout;
    private RecyclerView recyclerView;
    private EditText edtQuestion;
    private ProgressBar progressBar;
    private TextView txtTypingIndicator;

    private final List<AdminModels.AiChatMessage> messages = new ArrayList<>();
    private final Set<Integer> expandedScopes = new HashSet<>();
    private ChatAdapter adapter;

    private SessionManager session;
    private UserRole userRole = UserRole.STAFF;
    private final ChatbotEngine chatbotEngine = new ChatbotEngine();
    private final FirestoreKnowledgeTools knowledgeTools = new FirestoreKnowledgeTools();

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        ApiClient.init(this);
        session = SessionManager.getInstance(this);
        if (!session.hasValidOrRefreshableSession()) {
            Intent intent = new Intent(this, LoginActivity.class);
            intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TASK);
            startActivity(intent);
            finish();
            return;
        }
        userRole = UserRole.fromRoleString(session.getRole());

        setContentView(R.layout.activity_admin_ai_assistant);
        getWindow().setStatusBarColor(Color.parseColor("#0D0A09"));

        drawerLayout = findViewById(R.id.adminDrawerLayout);
        recyclerView = findViewById(R.id.recyclerAiChat);
        edtQuestion = findViewById(R.id.edtAiQuestion);
        progressBar = findViewById(R.id.progressAiChat);
        txtTypingIndicator = findViewById(R.id.txtAiTypingIndicator);

        TextView txtSubtitle = findViewById(R.id.txtAiSubtitle);
        ImageButton btnMenu = findViewById(R.id.btnAiMenu);
        NavigationView navView = findViewById(R.id.adminNavigationView);

        if (userRole == UserRole.ADMIN) {
            txtSubtitle.setText("AI BUSINESS ASSISTANT · ADMIN");
            AdminNavHelper.setupDrawer(this, drawerLayout, navView, R.id.nav_admin_ai);
            btnMenu.setOnClickListener(v -> drawerLayout.openDrawer(GravityCompat.START));
        } else {
            txtSubtitle.setText("AI SHIFT ASSISTANT · STAFF");
            drawerLayout.setDrawerLockMode(DrawerLayout.LOCK_MODE_LOCKED_CLOSED);
            btnMenu.setImageResource(R.drawable.ic_back_arrow);
            btnMenu.setOnClickListener(v -> finish());
        }

        recyclerView.setLayoutManager(new LinearLayoutManager(this));
        adapter = new ChatAdapter();
        recyclerView.setAdapter(adapter);

        addWelcomeMessage();
        setupStarterChips();

        findViewById(R.id.btnSendAi).setOnClickListener(v -> sendQuestion(edtQuestion.getText().toString()));
        findViewById(R.id.btnClearAiChat).setOnClickListener(v -> {
            messages.clear();
            expandedScopes.clear();
            chatbotEngine.resetContext();
            knowledgeTools.invalidateCache();
            addWelcomeMessage();
        });
    }

    private void addWelcomeMessage() {
        String welcome = (userRole == UserRole.ADMIN)
                ? "Ask me anything about Cafe House—live sales, 30-day forecasts, staff rosters, inventory, tables, math, or handover drafts."
                : "Ask me about live Barista/Kitchen queues, table availability, your shift logs, menu prep/allergens, or handover drafts.";
        messages.add(new AdminModels.AiChatMessage(
                welcome,
                false,
                true,
                System.currentTimeMillis(),
                "Role: " + userRole.name() + " · Ready"
        ));
        adapter.notifyDataSetChanged();
    }

    private void setupStarterChips() {
        TextView c1 = findViewById(R.id.chipAskSales);
        TextView c2 = findViewById(R.id.chipAskBest);
        TextView c3 = findViewById(R.id.chipAskRestock);
        TextView c4 = findViewById(R.id.chipAskMonth);

        if (userRole == UserRole.ADMIN) {
            c1.setText("What are today's sales?");
            c2.setText("Which item sells the most?");
            c3.setText("Low stock & shortages?");
            c4.setText("Forecast & monthly outlook?");
        } else {
            c1.setText("Barista queue now?");
            c2.setText("Table 04 status?");
            c3.setText("My shift status?");
            c4.setText("Draft shift handover");
        }

        c1.setOnClickListener(v -> sendQuestion(c1.getText().toString()));
        c2.setOnClickListener(v -> sendQuestion(c2.getText().toString()));
        c3.setOnClickListener(v -> sendQuestion(c3.getText().toString()));
        c4.setOnClickListener(v -> sendQuestion(c4.getText().toString()));
    }

    private void sendQuestion(String raw) {
        String q = raw != null ? raw.trim() : "";
        if (q.isEmpty()) return;

        edtQuestion.setText("");
        messages.add(new AdminModels.AiChatMessage(q, true, false, System.currentTimeMillis()));
        adapter.notifyDataSetChanged();
        recyclerView.scrollToPosition(messages.size() - 1);

        progressBar.setVisibility(View.VISIBLE);
        if (txtTypingIndicator != null) txtTypingIndicator.setVisibility(View.VISIBLE);

        chatbotEngine.ask(q, session, knowledgeTools, response -> {
            if (isFinishing() || isDestroyed()) return;
            progressBar.setVisibility(View.GONE);
            if (txtTypingIndicator != null) txtTypingIndicator.setVisibility(View.GONE);
            messages.add(new AdminModels.AiChatMessage(
                    response.answer,
                    false,
                    response.rbacDenied,
                    System.currentTimeMillis(),
                    response.dataScopeUsed
            ));
            adapter.notifyDataSetChanged();
            recyclerView.scrollToPosition(messages.size() - 1);
        });
    }

    private class ChatAdapter extends RecyclerView.Adapter<ChatAdapter.VH> {
        @NonNull
        @Override
        public VH onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
            float d = getResources().getDisplayMetrics().density;
            LinearLayout wrapper = new LinearLayout(parent.getContext());
            wrapper.setLayoutParams(new RecyclerView.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT
            ));
            wrapper.setOrientation(LinearLayout.VERTICAL);
            wrapper.setPadding(0, (int) (5 * d), 0, (int) (5 * d));

            TextView bubble = new TextView(parent.getContext());
            int bPad = (int) (12 * d);
            bubble.setPadding(bPad, bPad, bPad, bPad);
            bubble.setTextSize(13.5f);
            bubble.setLineSpacing(4f, 1f);

            LinearLayout metaRow = new LinearLayout(parent.getContext());
            metaRow.setOrientation(LinearLayout.HORIZONTAL);
            metaRow.setPadding((int) (4 * d), (int) (4 * d), (int) (4 * d), 0);

            TextView btnCopy = new TextView(parent.getContext());
            btnCopy.setText("Copy");
            btnCopy.setTextSize(11f);
            btnCopy.setTextColor(Color.parseColor("#C88A4B"));
            btnCopy.setPadding(0, 0, (int) (12 * d), 0);

            TextView btnScope = new TextView(parent.getContext());
            btnScope.setText("Data Scope Used ▾");
            btnScope.setTextSize(11f);
            btnScope.setTextColor(Color.parseColor("#C8B9AC"));

            metaRow.addView(btnCopy);
            metaRow.addView(btnScope);

            TextView txtScopeDetail = new TextView(parent.getContext());
            txtScopeDetail.setTextSize(11f);
            txtScopeDetail.setTextColor(Color.parseColor("#9E8E82"));
            txtScopeDetail.setPadding((int) (4 * d), (int) (2 * d), (int) (4 * d), 0);
            txtScopeDetail.setVisibility(View.GONE);

            wrapper.addView(bubble);
            wrapper.addView(metaRow);
            wrapper.addView(txtScopeDetail);
            return new VH(wrapper, bubble, metaRow, btnCopy, btnScope, txtScopeDetail);
        }

        @Override
        public void onBindViewHolder(@NonNull VH h, int position) {
            AdminModels.AiChatMessage msg = messages.get(position);
            h.bubble.setText(msg.text);
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT
            );
            if (msg.isUser) {
                lp.gravity = Gravity.END;
                h.bubble.setBackgroundResource(R.drawable.bg_order_dark_button);
                h.bubble.setTextColor(Color.parseColor("#0D0A09"));
                h.metaRow.setVisibility(View.GONE);
                h.txtScopeDetail.setVisibility(View.GONE);
            } else {
                lp.gravity = Gravity.START;
                h.bubble.setBackgroundResource(R.drawable.bg_order_filter);
                h.bubble.setTextColor(Color.parseColor("#F5EFE8"));
                h.metaRow.setVisibility(View.VISIBLE);

                h.btnCopy.setOnClickListener(v -> {
                    ClipboardManager cm = (ClipboardManager) getSystemService(Context.CLIPBOARD_SERVICE);
                    if (cm != null) {
                        cm.setPrimaryClip(ClipData.newPlainText("CafeHouseAI", msg.text));
                        Toast.makeText(AdminAiAssistantActivity.this, "Copied reply", Toast.LENGTH_SHORT).show();
                    }
                });

                boolean hasScope = msg.dataScope != null && !msg.dataScope.isEmpty();
                h.btnScope.setVisibility(hasScope ? View.VISIBLE : View.GONE);
                boolean expanded = expandedScopes.contains(position);
                h.txtScopeDetail.setText(msg.dataScope);
                h.txtScopeDetail.setVisibility(hasScope && expanded ? View.VISIBLE : View.GONE);
                h.btnScope.setText(expanded ? "Data Scope Used ▴" : "Data Scope Used ▾");
                h.btnScope.setOnClickListener(v -> {
                    if (expandedScopes.contains(position)) expandedScopes.remove(position);
                    else expandedScopes.add(position);
                    notifyItemChanged(position);
                });
            }
            h.bubble.setLayoutParams(lp);
        }

        @Override
        public int getItemCount() {
            return messages.size();
        }

        class VH extends RecyclerView.ViewHolder {
            final TextView bubble, btnCopy, btnScope, txtScopeDetail;
            final LinearLayout metaRow;

            VH(@NonNull View itemView, TextView bubble, LinearLayout metaRow,
               TextView btnCopy, TextView btnScope, TextView txtScopeDetail) {
                super(itemView);
                this.bubble = bubble;
                this.metaRow = metaRow;
                this.btnCopy = btnCopy;
                this.btnScope = btnScope;
                this.txtScopeDetail = txtScopeDetail;
            }
        }
    }
}
