package com.example.cafemanagement;

import android.content.Intent;
import android.graphics.Color;
import android.os.Bundle;
import android.text.Editable;
import android.text.InputType;
import android.text.TextWatcher;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.appcompat.app.AlertDialog;
import androidx.appcompat.app.AppCompatActivity;
import androidx.cardview.widget.CardView;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.example.cafemanagement.api.ApiClient;
import com.example.cafemanagement.api.SessionManager;

import org.json.JSONObject;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

public class CustomerLoyaltyActivity extends AppCompatActivity {

    private ProgressBar progressBar;
    private TextView txtEmpty;
    private final List<FeatureModels.Customer> allCustomers = new ArrayList<>();
    private final List<FeatureModels.Customer> visibleCustomers = new ArrayList<>();
    private CustomerAdapter adapter;
    private String searchQuery = "";
    private boolean canDeleteCustomer;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        ApiClient.init(this);
        SessionManager session = SessionManager.getInstance(this);
        if (!session.canManageLoyaltyCustomers()) {
            Toast.makeText(this, "Please sign in to access Customer Loyalty.", Toast.LENGTH_SHORT).show();
            Intent intent = new Intent(this, LoginActivity.class);
            intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TASK);
            startActivity(intent);
            finish();
            return;
        }
        canDeleteCustomer = session.canDeleteLoyaltyCustomer();
        setContentView(R.layout.activity_customer_loyalty);
        getWindow().setStatusBarColor(Color.parseColor("#0D0A09"));

        progressBar = findViewById(R.id.progressLoyalty);
        txtEmpty = findViewById(R.id.txtEmptyCustomers);

        findViewById(R.id.btnBackLoyalty).setOnClickListener(v -> finish());
        findViewById(R.id.btnAddCustomer).setOnClickListener(v -> showAddCustomerDialog());

        EditText edtSearch = findViewById(R.id.edtSearchCustomer);
        edtSearch.addTextChangedListener(new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int start, int count, int after) {}
            @Override public void onTextChanged(CharSequence s, int start, int before, int count) {
                searchQuery = s != null ? s.toString().trim().toLowerCase(Locale.ROOT) : "";
                applyFilter();
            }
            @Override public void afterTextChanged(Editable s) {}
        });

        RecyclerView rv = findViewById(R.id.recyclerCustomers);
        rv.setLayoutManager(new LinearLayoutManager(this));
        adapter = new CustomerAdapter();
        rv.setAdapter(adapter);

        loadCustomers();
    }

    private void loadCustomers() {
        progressBar.setVisibility(View.VISIBLE);
        ApiClient.fetchAllCustomers(new ApiClient.Callback<List<FeatureModels.Customer>>() {
            @Override
            public void onSuccess(List<FeatureModels.Customer> result) {
                if (isFinishing() || isDestroyed()) return;
                progressBar.setVisibility(View.GONE);
                allCustomers.clear();
                allCustomers.addAll(result);
                applyFilter();
            }

            @Override
            public void onError(String message) {
                if (isFinishing() || isDestroyed()) return;
                progressBar.setVisibility(View.GONE);
                Toast.makeText(CustomerLoyaltyActivity.this, message, Toast.LENGTH_SHORT).show();
            }
        });
    }

    private void applyFilter() {
        visibleCustomers.clear();
        for (FeatureModels.Customer c : allCustomers) {
            if (!searchQuery.isEmpty()) {
                boolean match = c.name.toLowerCase(Locale.ROOT).contains(searchQuery)
                        || c.phone.toLowerCase(Locale.ROOT).contains(searchQuery);
                if (!match) continue;
            }
            visibleCustomers.add(c);
        }
        adapter.notifyDataSetChanged();
        txtEmpty.setVisibility(visibleCustomers.isEmpty() ? View.VISIBLE : View.GONE);
    }

    private void showAddCustomerDialog() {
        LinearLayout layout = CafeDialogHelper.createFormContainer(this);
        EditText edtName = CafeDialogHelper.addInput(this, layout, "CUSTOMER NAME", "Enter full name", "", InputType.TYPE_CLASS_TEXT);
        EditText edtPhone = CafeDialogHelper.addInput(this, layout, "PHONE NUMBER", "03001234567", "", InputType.TYPE_CLASS_PHONE);

        AlertDialog dialog = new AlertDialog.Builder(this)
                .setTitle("Register Loyalty Customer")
                .setView(layout)
                .setNegativeButton("Cancel", null)
                .setPositiveButton("Register", (d, w) -> {
                    progressBar.setVisibility(View.VISIBLE);
                    ApiClient.registerCustomer(
                            edtName.getText().toString(),
                            edtPhone.getText().toString(),
                            new ApiClient.Callback<FeatureModels.Customer>() {
                                @Override
                                public void onSuccess(FeatureModels.Customer result) {
                                    if (isFinishing() || isDestroyed()) return;
                                    progressBar.setVisibility(View.GONE);
                                    Toast.makeText(CustomerLoyaltyActivity.this,
                                            "Customer registered.", Toast.LENGTH_SHORT).show();
                                    loadCustomers();
                                }

                                @Override
                                public void onError(String message) {
                                    if (isFinishing() || isDestroyed()) return;
                                    progressBar.setVisibility(View.GONE);
                                    Toast.makeText(CustomerLoyaltyActivity.this, message, Toast.LENGTH_SHORT).show();
                                }
                            });
                })
                .create();
        CafeDialogHelper.showStyled(dialog);
    }

    private void showAwardPointsDialog(FeatureModels.Customer c) {
        LinearLayout layout = CafeDialogHelper.createFormContainer(this);
        EditText edtAmount = CafeDialogHelper.addInput(
                this, layout, "ORDER AMOUNT (RS.)", "1 pt per Rs. 100 spent", "",
                InputType.TYPE_CLASS_NUMBER | InputType.TYPE_NUMBER_FLAG_DECIMAL);

        AlertDialog dialog = new AlertDialog.Builder(this)
                .setTitle("Award Points: " + c.name)
                .setView(layout)
                .setNegativeButton("Cancel", null)
                .setPositiveButton("Award", (d, w) -> {
                    double amt = 0;
                    try {
                        amt = Double.parseDouble(edtAmount.getText().toString().trim());
                    } catch (Exception ignored) {}
                    if (amt <= 0) {
                        Toast.makeText(this, "Enter valid order amount.", Toast.LENGTH_SHORT).show();
                        return;
                    }
                    ApiClient.awardLoyaltyPoints(c.id, amt, new ApiClient.Callback<FeatureModels.Customer>() {
                        @Override
                        public void onSuccess(FeatureModels.Customer updated) {
                            Toast.makeText(CustomerLoyaltyActivity.this,
                                    "Points updated: " + updated.points + " pts", Toast.LENGTH_SHORT).show();
                            loadCustomers();
                        }

                        @Override
                        public void onError(String message) {
                            Toast.makeText(CustomerLoyaltyActivity.this, message, Toast.LENGTH_SHORT).show();
                        }
                    });
                })
                .create();
        CafeDialogHelper.showStyled(dialog);
    }

    private void showRedeemPointsDialog(FeatureModels.Customer c) {
        LinearLayout layout = CafeDialogHelper.createFormContainer(this);
        EditText edtPts = CafeDialogHelper.addInput(
                this, layout, "POINTS TO REDEEM", "Available: " + c.points + " pts", "",
                InputType.TYPE_CLASS_NUMBER);

        AlertDialog dialog = new AlertDialog.Builder(this)
                .setTitle("Redeem Points: " + c.name)
                .setView(layout)
                .setNegativeButton("Cancel", null)
                .setPositiveButton("Redeem", (d, w) -> {
                    int pts = 0;
                    try {
                        pts = Integer.parseInt(edtPts.getText().toString().trim());
                    } catch (Exception ignored) {}
                    ApiClient.redeemLoyaltyPoints(c.id, pts, new ApiClient.Callback<FeatureModels.Customer>() {
                        @Override
                        public void onSuccess(FeatureModels.Customer updated) {
                            Toast.makeText(CustomerLoyaltyActivity.this,
                                    "Redeemed! Remaining: " + updated.points + " pts", Toast.LENGTH_SHORT).show();
                            loadCustomers();
                        }

                        @Override
                        public void onError(String message) {
                            Toast.makeText(CustomerLoyaltyActivity.this, message, Toast.LENGTH_SHORT).show();
                        }
                    });
                })
                .create();
        CafeDialogHelper.showStyled(dialog);
    }

    private void confirmDeleteCustomer(FeatureModels.Customer c) {
        if (!SessionManager.getInstance(this).canDeleteLoyaltyCustomer()) {
            Toast.makeText(this, "Only Administrators can delete loyalty customers.", Toast.LENGTH_SHORT).show();
            return;
        }
        AlertDialog dialog = new AlertDialog.Builder(this)
                .setTitle("Delete Customer")
                .setMessage("Remove " + c.name + " (" + c.phone + ") from loyalty records?")
                .setNegativeButton("Cancel", null)
                .setPositiveButton("Delete", (d, w) -> {
                    progressBar.setVisibility(View.VISIBLE);
                    ApiClient.deleteCustomer(c.id, new ApiClient.Callback<JSONObject>() {
                        @Override
                        public void onSuccess(JSONObject result) {
                            if (isFinishing() || isDestroyed()) return;
                            progressBar.setVisibility(View.GONE);
                            Toast.makeText(CustomerLoyaltyActivity.this,
                                    "Customer removed.", Toast.LENGTH_SHORT).show();
                            loadCustomers();
                        }

                        @Override
                        public void onError(String message) {
                            if (isFinishing() || isDestroyed()) return;
                            progressBar.setVisibility(View.GONE);
                            Toast.makeText(CustomerLoyaltyActivity.this, message, Toast.LENGTH_SHORT).show();
                        }
                    });
                })
                .create();
        CafeDialogHelper.showStyled(dialog, true);
    }

    private class CustomerAdapter extends RecyclerView.Adapter<CustomerAdapter.VH> {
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

            TextView txtName = new TextView(parent.getContext());
            txtName.setTextSize(16f);
            txtName.setTextColor(Color.parseColor("#F5EFE8"));
            txtName.setTypeface(null, android.graphics.Typeface.BOLD);

            TextView txtInfo = new TextView(parent.getContext());
            txtInfo.setTextSize(13f);
            txtInfo.setTextColor(Color.parseColor("#C8B9AC"));

            LinearLayout btns = new LinearLayout(parent.getContext());
            btns.setOrientation(LinearLayout.HORIZONTAL);
            btns.setPadding(0, (int) (10 * d), 0, 0);

            Button btnAward = new Button(parent.getContext());
            btnAward.setText("Award Pts");
            btnAward.setAllCaps(false);
            btnAward.setMaxLines(1);
            btnAward.setEllipsize(android.text.TextUtils.TruncateAt.END);
            btnAward.setPadding((int) (6 * d), 0, (int) (6 * d), 0);
            btnAward.setTextSize(12f);
            btnAward.setBackgroundColor(Color.parseColor("#241B17"));
            btnAward.setTextColor(Color.parseColor("#F5EFE8"));

            Button btnRedeem = new Button(parent.getContext());
            btnRedeem.setText("Redeem");
            btnRedeem.setAllCaps(false);
            btnRedeem.setMaxLines(1);
            btnRedeem.setPadding((int) (6 * d), 0, (int) (6 * d), 0);
            btnRedeem.setTextSize(12f);
            btnRedeem.setBackgroundColor(Color.parseColor("#C88A4B"));
            btnRedeem.setTextColor(Color.parseColor("#0D0A09"));

            Button btnDelete = new Button(parent.getContext());
            btnDelete.setText("Delete");
            btnDelete.setAllCaps(false);
            btnDelete.setMaxLines(1);
            btnDelete.setPadding((int) (6 * d), 0, (int) (6 * d), 0);
            btnDelete.setTextSize(12f);
            btnDelete.setBackgroundColor(Color.parseColor("#A63A32"));
            btnDelete.setTextColor(Color.WHITE);

            LinearLayout.LayoutParams bLp = new LinearLayout.LayoutParams(0, (int) (40 * d), 1f);
            bLp.setMarginEnd((int) (6 * d));
            LinearLayout.LayoutParams bLp2 = new LinearLayout.LayoutParams(0, (int) (38 * d), 1f);
            if (canDeleteCustomer) {
                bLp2.setMarginEnd((int) (6 * d));
            }
            LinearLayout.LayoutParams bLp3 = new LinearLayout.LayoutParams(0, (int) (38 * d), 0.85f);

            btns.addView(btnAward, bLp);
            btns.addView(btnRedeem, bLp2);
            if (canDeleteCustomer) {
                btns.addView(btnDelete, bLp3);
            } else {
                btnDelete.setVisibility(View.GONE);
            }
            root.addView(txtName);
            root.addView(txtInfo);
            root.addView(btns);
            card.addView(root);
            return new VH(card, txtName, txtInfo, btnAward, btnRedeem, btnDelete);
        }

        @Override
        public void onBindViewHolder(@NonNull VH h, int position) {
            FeatureModels.Customer c = visibleCustomers.get(position);
            h.txtName.setText(c.name + "  •  " + c.points + " pts");
            h.txtInfo.setText(String.format(Locale.US, "%s  •  %d visit(s)  •  Rs. %.0f spent",
                    c.phone, c.visits, c.totalSpent));
            h.btnAward.setOnClickListener(v -> showAwardPointsDialog(c));
            h.btnRedeem.setOnClickListener(v -> showRedeemPointsDialog(c));
            h.btnDelete.setOnClickListener(v -> confirmDeleteCustomer(c));
        }

        @Override
        public int getItemCount() {
            return visibleCustomers.size();
        }

        class VH extends RecyclerView.ViewHolder {
            final TextView txtName, txtInfo;
            final Button btnAward, btnRedeem, btnDelete;

            VH(@NonNull View v, TextView n, TextView i, Button a, Button r, Button del) {
                super(v);
                txtName = n;
                txtInfo = i;
                btnAward = a;
                btnRedeem = r;
                btnDelete = del;
            }
        }
    }
}
