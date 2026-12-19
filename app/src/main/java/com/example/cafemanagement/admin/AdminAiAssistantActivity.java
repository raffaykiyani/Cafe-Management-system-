package com.example.cafemanagement.admin;

import android.graphics.Color;
import android.os.Bundle;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.view.GravityCompat;
import androidx.drawerlayout.widget.DrawerLayout;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.example.cafemanagement.R;
import com.example.cafemanagement.api.ApiClient;
import com.google.android.material.navigation.NavigationView;

import java.util.ArrayList;
import java.util.List;

public class AdminAiAssistantActivity extends AppCompatActivity {

    private DrawerLayout drawerLayout;
    private RecyclerView recyclerView;
    private EditText edtQuestion;
    private ProgressBar progressBar;

    private final List<AdminModels.AiChatMessage> messages = new ArrayList<>();
    private ChatAdapter adapter;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        if (!AdminNavHelper.ensureAdminOrRedirect(this)) return;

        setContentView(R.layout.activity_admin_ai_assistant);
        getWindow().setStatusBarColor(Color.parseColor("#35180D"));

        drawerLayout = findViewById(R.id.adminDrawerLayout);
        recyclerView = findViewById(R.id.recyclerAiChat);
        edtQuestion = findViewById(R.id.edtAiQuestion);
        progressBar = findViewById(R.id.progressAiChat);

        NavigationView navView = findViewById(R.id.adminNavigationView);
        AdminNavHelper.setupDrawer(this, drawerLayout, navView, R.id.nav_admin_ai);

        findViewById(R.id.btnAiMenu).setOnClickListener(v ->
                drawerLayout.openDrawer(GravityCompat.START));

        recyclerView.setLayoutManager(new LinearLayoutManager(this));
        adapter = new ChatAdapter();
        recyclerView.setAdapter(adapter);

        messages.add(new AdminModels.AiChatMessage(
                "Ask me about today's sales, best-selling menu items, low-stock inventory, or monthly performance. Answers are computed live from Cloud Firestore.",
                false,
                true,
                System.currentTimeMillis()
        ));
        adapter.notifyDataSetChanged();

        findViewById(R.id.btnSendAi).setOnClickListener(v -> sendQuestion(edtQuestion.getText().toString()));
        findViewById(R.id.btnClearAiChat).setOnClickListener(v -> {
            messages.clear();
            messages.add(new AdminModels.AiChatMessage(
                    "Conversation cleared. Ask me about today's sales, weekly comparisons, menu performance, inventory, or reservations.",
                    false,
                    true,
                    System.currentTimeMillis()
            ));
            adapter.notifyDataSetChanged();
        });
        findViewById(R.id.chipAskSales).setOnClickListener(v -> sendQuestion("What are today's sales?"));
        findViewById(R.id.chipAskBest).setOnClickListener(v -> sendQuestion("Which menu item sells the most?"));
        findViewById(R.id.chipAskRestock).setOnClickListener(v -> sendQuestion("Which inventory items need restocking?"));
        findViewById(R.id.chipAskMonth).setOnClickListener(v -> sendQuestion("How is the café performing this month?"));
    }

    private void sendQuestion(String raw) {
        String q = raw != null ? raw.trim() : "";
        if (q.isEmpty()) return;

        edtQuestion.setText("");
        messages.add(new AdminModels.AiChatMessage(q, true, false, System.currentTimeMillis()));
        adapter.notifyDataSetChanged();
        recyclerView.scrollToPosition(messages.size() - 1);

        progressBar.setVisibility(View.VISIBLE);
        ApiClient.answerAdminBusinessQuestion(q, new ApiClient.Callback<String>() {
            @Override
            public void onSuccess(String answer) {
                if (isFinishing() || isDestroyed()) return;
                progressBar.setVisibility(View.GONE);
                messages.add(new AdminModels.AiChatMessage(
                        answer,
                        false,
                        false,
                        System.currentTimeMillis()
                ));
                adapter.notifyDataSetChanged();
                recyclerView.scrollToPosition(messages.size() - 1);
            }

            @Override
            public void onError(String message) {
                if (isFinishing() || isDestroyed()) return;
                progressBar.setVisibility(View.GONE);
                messages.add(new AdminModels.AiChatMessage(
                        "Unable to load analytics: " + message,
                        false,
                        true,
                        System.currentTimeMillis()
                ));
                adapter.notifyDataSetChanged();
                recyclerView.scrollToPosition(messages.size() - 1);
            }
        });
    }

    private class ChatAdapter extends RecyclerView.Adapter<ChatAdapter.VH> {
        @NonNull
        @Override
        public VH onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
            LinearLayout wrapper = new LinearLayout(parent.getContext());
            wrapper.setLayoutParams(new RecyclerView.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT
            ));
            wrapper.setOrientation(LinearLayout.VERTICAL);
            int pad = (int) (4 * getResources().getDisplayMetrics().density);
            wrapper.setPadding(0, pad, 0, pad);

            TextView bubble = new TextView(parent.getContext());
            int bPad = (int) (12 * getResources().getDisplayMetrics().density);
            bubble.setPadding(bPad, bPad, bPad, bPad);
            bubble.setTextSize(13.5f);
            wrapper.addView(bubble);
            return new VH(wrapper, bubble);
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
                h.bubble.setTextColor(Color.parseColor("#FFF1DE"));
            } else {
                lp.gravity = Gravity.START;
                h.bubble.setBackgroundResource(R.drawable.bg_order_filter);
                h.bubble.setTextColor(Color.parseColor("#35180D"));
            }
            h.bubble.setLayoutParams(lp);
        }

        @Override
        public int getItemCount() {
            return messages.size();
        }

        class VH extends RecyclerView.ViewHolder {
            final TextView bubble;

            VH(@NonNull View itemView, TextView bubble) {
                super(itemView);
                this.bubble = bubble;
            }
        }
    }
}
