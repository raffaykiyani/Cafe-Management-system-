package com.example.cafemanagement;

import android.graphics.Color;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.appcompat.app.AppCompatActivity;
import androidx.cardview.widget.CardView;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.example.cafemanagement.api.ApiClient;
import com.google.firebase.firestore.ListenerRegistration;

import org.json.JSONObject;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;

public class KitchenDisplayActivity extends AppCompatActivity {

    private TextView txtLiveCount;
    private TextView txtEmpty;
    private TextView chipAll;
    private TextView chipBarista;
    private TextView chipKitchen;

    private final List<OrderData.CafeOrder> allActive = new ArrayList<>();
    private final List<OrderData.CafeOrder> visibleOrders = new ArrayList<>();
    private KdsAdapter adapter;
    private ListenerRegistration listenerRegistration;
    private String stationFilter = "all";

    private final Handler timerHandler = new Handler(Looper.getMainLooper());
    private final Runnable timerTicker = new Runnable() {
        @Override
        public void run() {
            adapter.notifyDataSetChanged();
            timerHandler.postDelayed(this, 30_000L);
        }
    };

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        ApiClient.init(this);
        setContentView(R.layout.activity_kitchen_display);
        getWindow().setStatusBarColor(Color.parseColor("#0D0A09"));

        txtLiveCount = findViewById(R.id.txtKdsLiveCount);
        txtEmpty = findViewById(R.id.txtEmptyKds);
        chipAll = findViewById(R.id.chipKdsAll);
        chipBarista = findViewById(R.id.chipKdsBarista);
        chipKitchen = findViewById(R.id.chipKdsKitchen);

        findViewById(R.id.btnBackKds).setOnClickListener(v -> finish());
        chipAll.setOnClickListener(v -> setStation("all"));
        chipBarista.setOnClickListener(v -> setStation("barista"));
        chipKitchen.setOnClickListener(v -> setStation("kitchen"));

        RecyclerView rv = findViewById(R.id.recyclerKdsOrders);
        rv.setLayoutManager(new LinearLayoutManager(this));
        adapter = new KdsAdapter();
        rv.setAdapter(adapter);
    }

    @Override
    protected void onStart() {
        super.onStart();
        listenerRegistration = ApiClient.listenActiveKitchenOrders(new ApiClient.Callback<List<OrderData.CafeOrder>>() {
            @Override
            public void onSuccess(List<OrderData.CafeOrder> result) {
                if (isFinishing() || isDestroyed()) return;
                allActive.clear();
                allActive.addAll(result);
                applyFilter();
            }

            @Override
            public void onError(String message) {
                if (isFinishing() || isDestroyed()) return;
                Toast.makeText(KitchenDisplayActivity.this, message, Toast.LENGTH_SHORT).show();
            }
        });
        timerHandler.postDelayed(timerTicker, 30_000L);
    }

    @Override
    protected void onStop() {
        super.onStop();
        if (listenerRegistration != null) {
            listenerRegistration.remove();
            listenerRegistration = null;
        }
        timerHandler.removeCallbacks(timerTicker);
    }

    private void setStation(String station) {
        stationFilter = station;
        styleChip(chipAll, "all".equals(station));
        styleChip(chipBarista, "barista".equals(station));
        styleChip(chipKitchen, "kitchen".equals(station));
        applyFilter();
    }

    private void styleChip(TextView chip, boolean selected) {
        if (selected) {
            chip.setBackgroundResource(R.drawable.bg_order_dark_button);
            chip.setTextColor(Color.parseColor("#E8DFD5"));
        } else {
            chip.setBackgroundResource(R.drawable.bg_order_filter);
            chip.setTextColor(Color.parseColor("#E8DFD5"));
        }
    }

    private boolean isDrinkItem(String name) {
        String n = name.toLowerCase(Locale.ROOT);
        return n.contains("coffee") || n.contains("cappuccino") || n.contains("latte")
                || n.contains("espresso") || n.contains("tea") || n.contains("chai")
                || n.contains("juice") || n.contains("shake");
    }

    private void applyFilter() {
        visibleOrders.clear();
        for (OrderData.CafeOrder o : allActive) {
            if ("all".equals(stationFilter)) {
                visibleOrders.add(o);
                continue;
            }
            boolean hasDrink = false;
            boolean hasFood = false;
            if (o.items != null) {
                for (String itemName : o.items.keySet()) {
                    if (isDrinkItem(itemName)) hasDrink = true;
                    else hasFood = true;
                }
            }
            if ("barista".equals(stationFilter) && hasDrink) visibleOrders.add(o);
            else if ("kitchen".equals(stationFilter) && hasFood) visibleOrders.add(o);
        }
        txtLiveCount.setText("Live Sync Active • " + visibleOrders.size() + " active order(s)");
        txtEmpty.setVisibility(visibleOrders.isEmpty() ? View.VISIBLE : View.GONE);
        adapter.notifyDataSetChanged();
    }

    private void bumpOrder(OrderData.CafeOrder o) {
        String next;
        if (OrderData.PENDING.equalsIgnoreCase(o.status)) next = OrderData.PREPARING;
        else if (OrderData.PREPARING.equalsIgnoreCase(o.status)) next = OrderData.READY;
        else next = OrderData.COMPLETED;

        ApiClient.updateOrderStatus(o.id, next, new ApiClient.Callback<JSONObject>() {
            @Override
            public void onSuccess(JSONObject result) {
                Toast.makeText(KitchenDisplayActivity.this,
                        "Order #" + o.orderNumber + " → " + next, Toast.LENGTH_SHORT).show();
            }

            @Override
            public void onError(String message) {
                Toast.makeText(KitchenDisplayActivity.this, message, Toast.LENGTH_SHORT).show();
            }
        });
    }

    private class KdsAdapter extends RecyclerView.Adapter<KdsAdapter.VH> {
        @NonNull
        @Override
        public VH onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
            float d = getResources().getDisplayMetrics().density;
            CardView card = new CardView(parent.getContext());
            RecyclerView.LayoutParams lp = new RecyclerView.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            lp.bottomMargin = (int) (10 * d);
            card.setLayoutParams(lp);
            card.setCardBackgroundColor(Color.parseColor("#1B1411"));
            card.setRadius(14 * d);
            card.setCardElevation(0f);

            LinearLayout root = new LinearLayout(parent.getContext());
            root.setOrientation(LinearLayout.VERTICAL);
            int p = (int) (14 * d);
            root.setPadding(p, p, p, p);

            LinearLayout topRow = new LinearLayout(parent.getContext());
            topRow.setOrientation(LinearLayout.HORIZONTAL);
            TextView txtTitle = new TextView(parent.getContext());
            txtTitle.setLayoutParams(new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
            txtTitle.setTextSize(16f);
            txtTitle.setTypeface(null, android.graphics.Typeface.BOLD);
            txtTitle.setTextColor(Color.parseColor("#E8DFD5"));

            TextView txtTimer = new TextView(parent.getContext());
            txtTimer.setTextSize(12f);
            txtTimer.setTypeface(null, android.graphics.Typeface.BOLD);
            int tp = (int) (6 * d);
            txtTimer.setPadding(tp * 2, tp / 2, tp * 2, tp / 2);

            topRow.addView(txtTitle);
            topRow.addView(txtTimer);

            TextView txtItems = new TextView(parent.getContext());
            txtItems.setTextSize(13.5f);
            txtItems.setTextColor(Color.parseColor("#E8DFD5"));
            txtItems.setPadding(0, (int) (8 * d), 0, (int) (10 * d));

            Button btnBump = new Button(parent.getContext());
            btnBump.setAllCaps(false);
            btnBump.setTextColor(Color.WHITE);

            root.addView(topRow);
            root.addView(txtItems);
            root.addView(btnBump);
            card.addView(root);
            return new VH(card, txtTitle, txtTimer, txtItems, btnBump);
        }

        @Override
        public void onBindViewHolder(@NonNull VH h, int position) {
            OrderData.CafeOrder o = visibleOrders.get(position);
            long mins = Math.max(0, (System.currentTimeMillis() - o.createdAt) / 60_000L);
            h.txtTitle.setText("#" + o.orderNumber + " • " + o.tableName + " (" + o.status + ")");
            h.txtTimer.setText(mins + "m wait");

            if (mins >= 10) {
                h.txtTimer.setBackgroundColor(Color.parseColor("#C94A4A"));
                h.txtTimer.setTextColor(Color.WHITE);
            } else if (mins >= 5) {
                h.txtTimer.setBackgroundColor(Color.parseColor("#D97724"));
                h.txtTimer.setTextColor(Color.WHITE);
            } else {
                h.txtTimer.setBackgroundColor(Color.parseColor("#4E8D6A"));
                h.txtTimer.setTextColor(Color.WHITE);
            }

            StringBuilder sb = new StringBuilder();
            if (o.items != null) {
                for (Map.Entry<String, Integer> e : o.items.entrySet()) {
                    sb.append("• ").append(e.getValue()).append("x ").append(e.getKey()).append("\n");
                }
            }
            h.txtItems.setText(sb.toString().trim());

            if (OrderData.PENDING.equalsIgnoreCase(o.status)) {
                h.btnBump.setText("Start Preparing");
                h.btnBump.setBackgroundColor(Color.parseColor("#C88A4B"));
                h.btnBump.setTextColor(Color.parseColor("#0D0A09"));
            } else if (OrderData.PREPARING.equalsIgnoreCase(o.status)) {
                h.btnBump.setText("Mark Ready");
                h.btnBump.setBackgroundColor(Color.parseColor("#4E8D6A"));
                h.btnBump.setTextColor(Color.WHITE);
            } else {
                h.btnBump.setText("Complete & Bump");
                h.btnBump.setBackgroundColor(Color.parseColor("#241B17"));
                h.btnBump.setTextColor(Color.parseColor("#F5EFE8"));
            }
            h.btnBump.setOnClickListener(v -> bumpOrder(o));
        }

        @Override
        public int getItemCount() {
            return visibleOrders.size();
        }

        class VH extends RecyclerView.ViewHolder {
            final TextView txtTitle, txtTimer, txtItems;
            final Button btnBump;

            VH(@NonNull View v, TextView t, TextView tm, TextView it, Button b) {
                super(v);
                txtTitle = t;
                txtTimer = tm;
                txtItems = it;
                btnBump = b;
            }
        }
    }
}
