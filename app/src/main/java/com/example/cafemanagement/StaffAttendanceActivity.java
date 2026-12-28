package com.example.cafemanagement;

import android.content.Intent;
import android.graphics.Color;
import android.os.Bundle;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ArrayAdapter;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.Spinner;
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

import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import java.util.Locale;
import java.util.TimeZone;

public class StaffAttendanceActivity extends AppCompatActivity {

    private ProgressBar progressBar;
    private TextView txtStatus;
    private TextView txtEmpty;
    private Spinner spinnerShift;
    private Button btnClockAction;

    private final List<FeatureModels.ShiftRecord> logs = new ArrayList<>();
    private ShiftAdapter adapter;
    private FeatureModels.ShiftRecord activeShift;
    private boolean isAdmin;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        ApiClient.init(this);
        SessionManager session = SessionManager.getInstance(this);
        if (!session.hasValidOrRefreshableSession()) {
            Toast.makeText(this, "Please sign in to access Staff Attendance.", Toast.LENGTH_SHORT).show();
            Intent intent = new Intent(this, LoginActivity.class);
            intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TASK);
            startActivity(intent);
            finish();
            return;
        }
        isAdmin = session.canViewAllShiftLogs();

        setContentView(R.layout.activity_staff_attendance);
        getWindow().setStatusBarColor(Color.parseColor("#0D0A09"));

        progressBar = findViewById(R.id.progressAttendance);
        txtStatus = findViewById(R.id.txtMyShiftStatus);
        txtEmpty = findViewById(R.id.txtEmptyShifts);
        spinnerShift = findViewById(R.id.spinnerShiftSelect);
        btnClockAction = findViewById(R.id.btnClockAction);

        TextView txtTitle = findViewById(R.id.txtShiftHistoryTitle);
        txtTitle.setText(isAdmin ? "All Staff Shift Logs" : "My Shift History");

        findViewById(R.id.btnBackAttendance).setOnClickListener(v -> finish());

        String[] shifts = {"Morning", "Afternoon", "Evening"};
        CafeDialogHelper.styleSpinner(this, spinnerShift, shifts);

        RecyclerView rv = findViewById(R.id.recyclerShiftLogs);
        rv.setLayoutManager(new LinearLayoutManager(this));
        adapter = new ShiftAdapter();
        rv.setAdapter(adapter);

        btnClockAction.setOnClickListener(v -> {
            if (activeShift == null) {
                clockIn();
            } else {
                clockOut();
            }
        });

        loadShifts();
    }

    private void loadShifts() {
        progressBar.setVisibility(View.VISIBLE);
        ApiClient.fetchShiftLogs(isAdmin, new ApiClient.Callback<List<FeatureModels.ShiftRecord>>() {
            @Override
            public void onSuccess(List<FeatureModels.ShiftRecord> result) {
                if (isFinishing() || isDestroyed()) return;
                progressBar.setVisibility(View.GONE);
                logs.clear();
                logs.addAll(result);

                String myUid = SessionManager.getInstance(StaffAttendanceActivity.this).getUid();
                activeShift = null;
                for (FeatureModels.ShiftRecord r : logs) {
                    if (myUid.equals(r.staffUid) && "Active".equalsIgnoreCase(r.status)) {
                        activeShift = r;
                        break;
                    }
                }
                updateClockUi();
                adapter.notifyDataSetChanged();
                txtEmpty.setVisibility(logs.isEmpty() ? View.VISIBLE : View.GONE);
            }

            @Override
            public void onError(String message) {
                if (isFinishing() || isDestroyed()) return;
                progressBar.setVisibility(View.GONE);
                Toast.makeText(StaffAttendanceActivity.this, message, Toast.LENGTH_SHORT).show();
            }
        });
    }

    private void updateClockUi() {
        if (activeShift == null) {
            txtStatus.setText("Current Shift: Not Clocked In");
            spinnerShift.setEnabled(true);
            btnClockAction.setText("Clock In");
            btnClockAction.setBackgroundColor(Color.parseColor("#4E8D6A"));
        } else {
            txtStatus.setText("Clocked In (" + activeShift.shiftName + " Shift)");
            spinnerShift.setEnabled(false);
            btnClockAction.setText("Clock Out");
            btnClockAction.setBackgroundColor(Color.parseColor("#C94A4A"));
        }
    }

    private void clockIn() {
        progressBar.setVisibility(View.VISIBLE);
        ApiClient.clockInStaff(spinnerShift.getSelectedItem().toString(),
                new ApiClient.Callback<FeatureModels.ShiftRecord>() {
                    @Override
                    public void onSuccess(FeatureModels.ShiftRecord result) {
                        if (isFinishing() || isDestroyed()) return;
                        progressBar.setVisibility(View.GONE);
                        Toast.makeText(StaffAttendanceActivity.this,
                                "Clocked in successfully.", Toast.LENGTH_SHORT).show();
                        loadShifts();
                    }

                    @Override
                    public void onError(String message) {
                        if (isFinishing() || isDestroyed()) return;
                        progressBar.setVisibility(View.GONE);
                        Toast.makeText(StaffAttendanceActivity.this, message, Toast.LENGTH_SHORT).show();
                    }
                });
    }

    private void clockOut() {
        progressBar.setVisibility(View.VISIBLE);
        ApiClient.clockOutStaff(activeShift.id, new ApiClient.Callback<JSONObject>() {
            @Override
            public void onSuccess(JSONObject result) {
                if (isFinishing() || isDestroyed()) return;
                progressBar.setVisibility(View.GONE);
                Toast.makeText(StaffAttendanceActivity.this,
                        "Clocked out successfully.", Toast.LENGTH_SHORT).show();
                loadShifts();
            }

            @Override
            public void onError(String message) {
                if (isFinishing() || isDestroyed()) return;
                progressBar.setVisibility(View.GONE);
                Toast.makeText(StaffAttendanceActivity.this, message, Toast.LENGTH_SHORT).show();
            }
        });
    }

    private void confirmAdminClockOut(FeatureModels.ShiftRecord s) {
        if (!SessionManager.getInstance(this).canManageAnyShift()) return;
        AlertDialog dialog = new AlertDialog.Builder(this)
                .setTitle("Clock Out Staff")
                .setMessage("End active " + s.shiftName + " shift for " + s.staffName + "?")
                .setNegativeButton("Cancel", null)
                .setPositiveButton("Clock Out", (d, w) -> {
                    progressBar.setVisibility(View.VISIBLE);
                    ApiClient.clockOutStaff(s.id, new ApiClient.Callback<JSONObject>() {
                        @Override
                        public void onSuccess(JSONObject result) {
                            if (isFinishing() || isDestroyed()) return;
                            progressBar.setVisibility(View.GONE);
                            Toast.makeText(StaffAttendanceActivity.this,
                                    "Shift clocked out.", Toast.LENGTH_SHORT).show();
                            loadShifts();
                        }

                        @Override
                        public void onError(String message) {
                            if (isFinishing() || isDestroyed()) return;
                            progressBar.setVisibility(View.GONE);
                            Toast.makeText(StaffAttendanceActivity.this, message, Toast.LENGTH_SHORT).show();
                        }
                    });
                })
                .create();
        CafeDialogHelper.showStyled(dialog, true);
    }

    private class ShiftAdapter extends RecyclerView.Adapter<ShiftAdapter.VH> {
        private final SimpleDateFormat fmt;

        ShiftAdapter() {
            fmt = new SimpleDateFormat("dd MMM, hh:mm a", Locale.US);
            fmt.setTimeZone(TimeZone.getTimeZone("Asia/Karachi"));
        }

        @NonNull
        @Override
        public VH onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
            float d = getResources().getDisplayMetrics().density;
            CardView card = new CardView(parent.getContext());
            RecyclerView.LayoutParams lp = new RecyclerView.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            lp.bottomMargin = (int) (8 * d);
            card.setLayoutParams(lp);
            card.setCardBackgroundColor(Color.parseColor("#1B1411"));
            card.setRadius(12 * d);
            card.setCardElevation(0f);

            LinearLayout root = new LinearLayout(parent.getContext());
            root.setOrientation(LinearLayout.VERTICAL);
            int p = (int) (12 * d);
            root.setPadding(p, p, p, p);

            TextView txtTop = new TextView(parent.getContext());
            txtTop.setTextSize(14.5f);
            txtTop.setTypeface(null, android.graphics.Typeface.BOLD);
            txtTop.setTextColor(Color.parseColor("#F5EFE8"));

            TextView txtTimes = new TextView(parent.getContext());
            txtTimes.setTextSize(12.5f);
            txtTimes.setTextColor(Color.parseColor("#C8B9AC"));
            txtTimes.setPadding(0, (int) (4 * d), 0, 0);

            root.addView(txtTop);
            root.addView(txtTimes);
            card.addView(root);
            return new VH(card, txtTop, txtTimes);
        }

        @Override
        public void onBindViewHolder(@NonNull VH h, int position) {
            FeatureModels.ShiftRecord s = logs.get(position);
            h.txtTop.setText(s.staffName + " (" + s.staffRole + ") • " + s.shiftName + " [" + s.status + "]");
            String inStr = s.clockInAt > 0 ? fmt.format(new Date(s.clockInAt)) : "-";
            String outStr = s.clockOutAt > 0 ? fmt.format(new Date(s.clockOutAt)) : "Active";
            h.txtTimes.setText("In: " + inStr + "   •   Out: " + outStr);
            if (isAdmin && "Active".equalsIgnoreCase(s.status)) {
                h.itemView.setOnClickListener(v -> confirmAdminClockOut(s));
            } else {
                h.itemView.setOnClickListener(null);
            }
        }

        @Override
        public int getItemCount() {
            return logs.size();
        }

        class VH extends RecyclerView.ViewHolder {
            final TextView txtTop, txtTimes;

            VH(@NonNull View v, TextView t1, TextView t2) {
                super(v);
                txtTop = t1;
                txtTimes = t2;
            }
        }
    }
}
