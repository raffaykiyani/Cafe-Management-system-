package com.example.cafemanagement;

import android.app.AlertDialog;
import android.os.Bundle;
import android.text.Editable;
import android.text.TextWatcher;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.view.Gravity;
import android.view.View;
import android.widget.Button;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.RadioGroup;
import android.widget.TextView;
import android.widget.Toast;

import androidx.appcompat.app.AppCompatActivity;

import com.example.cafemanagement.api.ApiClient;

import java.text.ParseException;
import java.util.List;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;

public class ManageReservationsActivity extends AppCompatActivity {

    private EditText edtSearch;
    private RadioGroup reservationFilters;
    private LinearLayout layoutReservations;

    private TextView txtTotal;
    private TextView txtActive;
    private TextView txtCancelled;
    private TextView txtEmpty;

    private String currentFilter = "All";

    private final int teal = Color.parseColor("#35180D");
    private final int darkTeal = Color.parseColor("#638B48");
    private final int darkText = Color.parseColor("#35180D");
    private final int secondaryText = Color.parseColor("#806B5B");

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_manage_reservations);

        TableData.initialize();

        bindViews();
        setupListeners();
        renderReservations();
    }

    private void bindViews() {

        edtSearch = findViewById(R.id.edtReservationSearch);
        reservationFilters = findViewById(R.id.reservationFilters);

        layoutReservations = findViewById(R.id.layoutReservationsContainer);

        txtTotal = findViewById(R.id.txtReservationTotal);
        txtActive = findViewById(R.id.txtReservationActive);
        txtCancelled = findViewById(R.id.txtReservationCancelled);
        txtEmpty = findViewById(R.id.txtReservationsEmpty);

        findViewById(R.id.btnBackReservations).setOnClickListener(v -> finish());
    }

    private void setupListeners() {

        edtSearch.addTextChangedListener(new TextWatcher() {

            @Override
            public void beforeTextChanged(CharSequence s, int start, int count, int after) {
            }

            @Override
            public void onTextChanged(CharSequence s, int start, int before, int count) {
                renderReservations();
            }

            @Override
            public void afterTextChanged(Editable s) {
            }
        });

        reservationFilters.setOnCheckedChangeListener((group, checkedId) -> {

            if (checkedId == R.id.filterReservedReservations) {
                currentFilter = "Reserved";
            } else if (checkedId == R.id.filterCancelledReservations) {
                currentFilter = "Cancelled";
            } else {
                currentFilter = "All";
            }

            renderReservations();
        });
    }

    @Override
    protected void onResume() {
        super.onResume();

        if (layoutReservations != null) {
            renderReservations();
            ApiClient.syncTables(null);
            ApiClient.syncReservations(new ApiClient.Callback<List<TableData.Reservation>>() {
                @Override
                public void onSuccess(List<TableData.Reservation> result) {
                    if (!isFinishing() && !isDestroyed()) {
                        renderReservations();
                    }
                }

                @Override
                public void onError(String message) {
                }
            });
        }
    }

    private void renderReservations() {

        layoutReservations.removeAllViews();

        int total = TableData.reservations.size();
        int active = 0;
        int cancelled = 0;

        for (TableData.Reservation reservation : TableData.reservations) {

            if ("Cancelled".equalsIgnoreCase(reservation.status)) {
                cancelled++;
            } else {
                active++;
            }
        }

        txtTotal.setText(String.valueOf(total));
        txtActive.setText(String.valueOf(active));
        txtCancelled.setText(String.valueOf(cancelled));

        String search = edtSearch.getText().toString()
                .trim().toLowerCase(Locale.getDefault());

        int visibleCount = 0;

        for (int i = TableData.reservations.size() - 1; i >= 0; i--) {

            TableData.Reservation reservation = TableData.reservations.get(i);

            boolean matchesFilter =
                    currentFilter.equals("All")
                            || reservation.status.equalsIgnoreCase(currentFilter);

            boolean matchesSearch =
                    reservation.customerName.toLowerCase(Locale.getDefault()).contains(search)
                            || reservation.tableName.toLowerCase(Locale.getDefault()).contains(search);

            if (matchesFilter && matchesSearch) {

                layoutReservations.addView(createReservationCard(reservation));
                visibleCount++;
            }
        }

        txtEmpty.setVisibility(
                visibleCount == 0 ? View.VISIBLE : View.GONE
        );
    }

    private View createReservationCard(TableData.Reservation reservation) {

        LinearLayout card = new LinearLayout(this);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setPadding(dp(17), dp(16), dp(17), dp(16));

        card.setBackground(createBackground(
                Color.parseColor("#FFFAF4"), 17, Color.parseColor("#E8C9A8")
        ));

        card.setElevation(dp(3));

        LinearLayout.LayoutParams cardParams =
                new LinearLayout.LayoutParams(
                        LinearLayout.LayoutParams.MATCH_PARENT,
                        LinearLayout.LayoutParams.WRAP_CONTENT
                );

        cardParams.bottomMargin = dp(14);

        card.setLayoutParams(cardParams);

        LinearLayout topRow = new LinearLayout(this);
        topRow.setGravity(Gravity.CENTER_VERTICAL);
        topRow.setOrientation(LinearLayout.HORIZONTAL);

        TextView customer = createText(
                reservation.customerName,
                17,
                darkText,
                true
        );

        topRow.addView(customer, new LinearLayout.LayoutParams(
                0,
                LinearLayout.LayoutParams.WRAP_CONTENT,
                1
        ));

        boolean isCancelled =
                reservation.status.equalsIgnoreCase("Cancelled");

        TextView status = createText(
                reservation.status.toUpperCase(Locale.getDefault()),
                10,
                isCancelled ? Color.rgb(182, 76, 69) : darkTeal,
                true
        );

        status.setPadding(dp(10), dp(7), dp(10), dp(7));

        status.setBackground(createBackground(
                isCancelled ? Color.parseColor("#FCEBE7") : Color.parseColor("#EAF2E4"),
                20,
                Color.TRANSPARENT
        ));

        topRow.addView(status);

        card.addView(topRow);

        card.addView(createText(
                reservation.tableName + "  •  " + reservation.guests + " Guests",
                14,
                secondaryText,
                false
        ), marginParams(0, 12, 0, 0));

        card.addView(createText(
                "Date: " + reservation.date,
                13,
                darkText,
                false
        ), marginParams(0, 10, 0, 0));

        card.addView(createText(
                "Time: " + reservation.startTime + " - " + reservation.endTime,
                13,
                darkText,
                false
        ), marginParams(0, 6, 0, 0));

        Button manageButton = new Button(this);
        manageButton.setText("Manage Reservation");
        manageButton.setTextColor(Color.parseColor("#FFF1DE"));
        manageButton.setTextSize(12);
        manageButton.setTypeface(null, Typeface.BOLD);
        manageButton.setAllCaps(false);
        manageButton.setBackground(createBackground(teal, 12, Color.TRANSPARENT));

        LinearLayout.LayoutParams buttonParams =
                new LinearLayout.LayoutParams(
                        LinearLayout.LayoutParams.MATCH_PARENT,
                        dp(44)
                );

        buttonParams.topMargin = dp(14);

        manageButton.setLayoutParams(buttonParams);

        manageButton.setOnClickListener(v -> showReservationOptions(reservation));

        card.addView(manageButton);

        card.setOnClickListener(v -> showReservationOptions(reservation));

        return card;
    }

    private void showReservationOptions(TableData.Reservation reservation) {

        String[] options;

        if (reservation.status.equalsIgnoreCase("Cancelled")) {
            options = new String[]{"View Details"};
        } else {
            options = new String[]{
                    "View Details",
                    "Edit Reservation",
                    "Cancel Reservation"
            };
        }

        new AlertDialog.Builder(this)
                .setTitle("Manage Reservation")
                .setItems(options, (dialog, which) -> {

                    if (options[which].equals("View Details")) {
                        showReservationDetails(reservation);
                    } else if (options[which].equals("Edit Reservation")) {
                        showEditDialog(reservation);
                    } else if (options[which].equals("Cancel Reservation")) {
                        confirmCancellation(reservation);
                    }
                })
                .show();
    }

    private void showReservationDetails(TableData.Reservation reservation) {

        String details =
                "Customer: " + reservation.customerName
                        + "\n\nTable: " + reservation.tableName
                        + "\nGuests: " + reservation.guests
                        + "\nDate: " + reservation.date
                        + "\nStart Time: " + reservation.startTime
                        + "\nEnd Time: " + reservation.endTime
                        + "\nStatus: " + reservation.status;

        new AlertDialog.Builder(this)
                .setTitle("Reservation Details")
                .setMessage(details)
                .setPositiveButton("Close", null)
                .show();
    }

    private void showEditDialog(TableData.Reservation reservation) {

        LinearLayout form = new LinearLayout(this);
        form.setOrientation(LinearLayout.VERTICAL);
        form.setPadding(dp(22), dp(10), dp(22), dp(5));

        EditText edtCustomer = createInput("Customer Name");
        edtCustomer.setText(reservation.customerName);

        EditText edtGuests = createInput("Number of Guests");
        edtGuests.setInputType(2);
        edtGuests.setText(String.valueOf(reservation.guests));

        EditText edtDate = createInput("Date (yyyy-MM-dd)");
        edtDate.setText(reservation.date);

        EditText edtStart = createInput("Start Time (HH:mm)");
        edtStart.setText(reservation.startTime);

        EditText edtEnd = createInput("End Time (HH:mm)");
        edtEnd.setText(reservation.endTime);

        form.addView(edtCustomer);
        form.addView(edtGuests);
        form.addView(edtDate);
        form.addView(edtStart);
        form.addView(edtEnd);

        AlertDialog dialog = new AlertDialog.Builder(this)
                .setTitle("Edit Reservation")
                .setView(form)
                .setNegativeButton("Cancel", null)
                .setPositiveButton("Save Changes", null)
                .create();

        dialog.setOnShowListener(d -> {

            dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(v -> {

                String customer = edtCustomer.getText().toString().trim();
                String guestsText = edtGuests.getText().toString().trim();
                String date = edtDate.getText().toString().trim();
                String start = edtStart.getText().toString().trim();
                String end = edtEnd.getText().toString().trim();

                if (customer.isEmpty() || guestsText.isEmpty()
                        || date.isEmpty() || start.isEmpty() || end.isEmpty()) {

                    Toast.makeText(this,
                            "Please fill in all fields",
                            Toast.LENGTH_SHORT).show();
                    return;
                }

                int guests;

                try {
                    guests = Integer.parseInt(guestsText);
                } catch (NumberFormatException e) {
                    Toast.makeText(this,
                            "Enter a valid guest count",
                            Toast.LENGTH_SHORT).show();
                    return;
                }

                TableData.CafeTable table = findTable(reservation.tableName);

                if (table == null) {
                    Toast.makeText(this,
                            "The associated table was not found",
                            Toast.LENGTH_SHORT).show();
                    return;
                }

                if (guests < 1 || guests > table.seats) {
                    Toast.makeText(this,
                            "Guests must be between 1 and " + table.seats,
                            Toast.LENGTH_LONG).show();
                    return;
                }

                if (!isValidDate(date) || !isValidTime(start) || !isValidTime(end)) {
                    Toast.makeText(this,
                            "Use date yyyy-MM-dd and time HH:mm",
                            Toast.LENGTH_LONG).show();
                    return;
                }

                if (TableData.timeToMinutes(end) <= TableData.timeToMinutes(start)) {
                    Toast.makeText(this,
                            "End time must be after start time",
                            Toast.LENGTH_SHORT).show();
                    return;
                }

                if (hasEditingConflict(reservation, date, start, end)) {
                    Toast.makeText(this,
                            "This table already has a reservation during that time",
                            Toast.LENGTH_LONG).show();
                    return;
                }

                reservation.customerName = customer;
                reservation.guests = guests;
                reservation.date = date;
                reservation.startTime = start;
                reservation.endTime = end;

                ApiClient.updateReservation(reservation, null);

                dialog.dismiss();
                renderReservations();

                Toast.makeText(this,
                        "Reservation updated successfully",
                        Toast.LENGTH_SHORT).show();
            });
        });

        dialog.show();
    }

    private boolean hasEditingConflict(
            TableData.Reservation current,
            String date,
            String start,
            String end
    ) {

        int newStart = TableData.timeToMinutes(start);
        int newEnd = TableData.timeToMinutes(end);

        for (TableData.Reservation other : TableData.reservations) {

            if (other == current) {
                continue;
            }

            if (!other.status.equalsIgnoreCase("Cancelled")
                    && other.tableName.equalsIgnoreCase(current.tableName)
                    && other.date.equals(date)) {

                int existingStart = TableData.timeToMinutes(other.startTime);
                int existingEnd = TableData.timeToMinutes(other.endTime);

                if (newStart < existingEnd && existingStart < newEnd) {
                    return true;
                }
            }
        }

        return false;
    }

    private void confirmCancellation(TableData.Reservation reservation) {

        new AlertDialog.Builder(this)
                .setTitle("Cancel Reservation")
                .setMessage("Are you sure you want to cancel this reservation?")
                .setNegativeButton("Keep Reservation", null)
                .setPositiveButton("Cancel Reservation", (dialog, which) -> {

                    reservation.status = "Cancelled";

                    if (reservation.id != null && !reservation.id.isEmpty()) {
                        ApiClient.cancelReservation(reservation.id, null);
                    }

                    updateTableAvailability(reservation.tableName);

                    renderReservations();

                    Toast.makeText(this,
                            "Reservation cancelled successfully",
                            Toast.LENGTH_SHORT).show();
                })
                .show();
    }

    private void updateTableAvailability(String tableName) {

        TableData.CafeTable table = findTable(tableName);

        if (table == null || table.status.equalsIgnoreCase("Occupied")) {
            return;
        }

        boolean anotherActiveReservation = false;

        for (TableData.Reservation reservation : TableData.reservations) {

            if (reservation.tableName.equalsIgnoreCase(tableName)
                    && !reservation.status.equalsIgnoreCase("Cancelled")) {

                anotherActiveReservation = true;
                break;
            }
        }

        table.status = anotherActiveReservation ? "Reserved" : "Available";
    }

    private TableData.CafeTable findTable(String tableName) {

        for (TableData.CafeTable table : TableData.tables) {

            if (table.name.equalsIgnoreCase(tableName)) {
                return table;
            }
        }

        return null;
    }

    private boolean isValidDate(String date) {

        SimpleDateFormat format =
                new SimpleDateFormat("yyyy-MM-dd", Locale.getDefault());

        format.setLenient(false);

        try {
            Date parsed = format.parse(date);
            return parsed != null && format.format(parsed).equals(date);
        } catch (ParseException e) {
            return false;
        }
    }

    private boolean isValidTime(String time) {

        SimpleDateFormat format =
                new SimpleDateFormat("HH:mm", Locale.getDefault());

        format.setLenient(false);

        try {
            Date parsed = format.parse(time);
            return parsed != null && format.format(parsed).equals(time);
        } catch (ParseException e) {
            return false;
        }
    }

    private EditText createInput(String hint) {

        EditText input = new EditText(this);
        input.setHint(hint);
        input.setTextSize(14);
        input.setSingleLine(true);
        input.setTextColor(darkText);
        input.setHintTextColor(secondaryText);

        input.setPadding(dp(12), dp(8), dp(12), dp(8));

        LinearLayout.LayoutParams params =
                new LinearLayout.LayoutParams(
                        LinearLayout.LayoutParams.MATCH_PARENT,
                        dp(52)
                );

        params.bottomMargin = dp(8);
        input.setLayoutParams(params);

        return input;
    }

    private TextView createText(
            String value,
            int size,
            int color,
            boolean bold
    ) {

        TextView text = new TextView(this);
        text.setText(value);
        text.setTextSize(size);
        text.setTextColor(color);

        if (bold) {
            text.setTypeface(null, Typeface.BOLD);
        }

        return text;
    }

    private LinearLayout.LayoutParams marginParams(
            int left,
            int top,
            int right,
            int bottom
    ) {

        LinearLayout.LayoutParams params =
                new LinearLayout.LayoutParams(
                        LinearLayout.LayoutParams.MATCH_PARENT,
                        LinearLayout.LayoutParams.WRAP_CONTENT
                );

        params.setMargins(dp(left), dp(top), dp(right), dp(bottom));

        return params;
    }

    private GradientDrawable createBackground(
            int color,
            int radius,
            int strokeColor
    ) {

        GradientDrawable drawable = new GradientDrawable();
        drawable.setColor(color);
        drawable.setCornerRadius(dp(radius));

        if (strokeColor != Color.TRANSPARENT) {
            drawable.setStroke(dp(1), strokeColor);
        }

        return drawable;
    }

    private int dp(float value) {
        return (int) (value * getResources().getDisplayMetrics().density + 0.5f);
    }
}
