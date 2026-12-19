package com.example.cafemanagement;

import android.app.DatePickerDialog;
import android.app.TimePickerDialog;
import android.os.Bundle;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.text.Editable;
import android.text.TextWatcher;
import android.view.Gravity;
import android.view.View;
import android.widget.ArrayAdapter;
import android.widget.EditText;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.Spinner;
import android.widget.TextView;
import android.widget.Toast;

import androidx.appcompat.app.AlertDialog;
import androidx.appcompat.app.AppCompatActivity;

import com.example.cafemanagement.api.ApiClient;

import java.text.ParseException;
import java.util.List;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Calendar;
import java.util.Date;
import java.util.Locale;

public class ManageTablesActivity extends AppCompatActivity {

    private TextView txtTotalTables, txtAvailableTables, txtOccupiedTables;
    private TextView btnAddTable, txtTablesEmpty;

    private EditText edtTableSearch;

    private LinearLayout layoutTablesContainer;

    private TextView filterAllTables, filterAvailableTables;
    private TextView filterOccupiedTables, filterReservedTables;

    private final ArrayList<TableData.CafeTable> tables = TableData.tables;

    private String currentFilter = "All";

    private final String[] statuses = {
            "Available", "Occupied", "Reserved"
    };

    private final SimpleDateFormat dateFormat =
            new SimpleDateFormat("yyyy-MM-dd", Locale.US);

    private final SimpleDateFormat timeFormat =
            new SimpleDateFormat("HH:mm", Locale.US);

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_manage_tables);

        TableData.initialize();

        initializeViews();
        setupListeners();
        renderTables();
    }

    @Override
    protected void onResume() {
        super.onResume();

        if (layoutTablesContainer != null) {
            renderTables();
            ApiClient.syncTables(new ApiClient.Callback<List<TableData.CafeTable>>() {
                @Override
                public void onSuccess(List<TableData.CafeTable> result) {
                    if (!isFinishing() && !isDestroyed()) {
                        renderTables();
                    }
                }

                @Override
                public void onError(String message) {
                }
            });
            ApiClient.syncReservations(null);
        }
    }

    private void initializeViews() {

        txtTotalTables = findViewById(R.id.txtTotalTables);
        txtAvailableTables = findViewById(R.id.txtAvailableTables);
        txtOccupiedTables = findViewById(R.id.txtOccupiedTables);

        btnAddTable = findViewById(R.id.btnAddTable);
        txtTablesEmpty = findViewById(R.id.txtTablesEmpty);

        edtTableSearch = findViewById(R.id.edtTableSearch);

        layoutTablesContainer = findViewById(R.id.layoutTablesContainer);

        filterAllTables = findViewById(R.id.filterAllTables);
        filterAvailableTables = findViewById(R.id.filterAvailableTables);
        filterOccupiedTables = findViewById(R.id.filterOccupiedTables);
        filterReservedTables = findViewById(R.id.filterReservedTables);
    }

    private void setupListeners() {

        findViewById(R.id.btnBackTables).setOnClickListener(v -> finish());

        if (!com.example.cafemanagement.api.SessionManager.getInstance(this).isAdmin()) {
            btnAddTable.setVisibility(View.GONE);
        }
        btnAddTable.setOnClickListener(v -> {
            startActivity(
                    new android.content.Intent(
                            ManageTablesActivity.this,
                            AddTableActivity.class
                    )
            );
        });

        filterAllTables.setOnClickListener(v -> setFilter("All"));
        filterAvailableTables.setOnClickListener(v -> setFilter("Available"));
        filterOccupiedTables.setOnClickListener(v -> setFilter("Occupied"));
        filterReservedTables.setOnClickListener(v -> setFilter("Reserved"));

        edtTableSearch.addTextChangedListener(new TextWatcher() {

            @Override
            public void beforeTextChanged(
                    CharSequence s, int start, int count, int after
            ) {}

            @Override
            public void onTextChanged(
                    CharSequence s, int start, int before, int count
            ) {
                renderTables();
            }

            @Override
            public void afterTextChanged(Editable s) {}
        });
    }

    private void setFilter(String filter) {

        currentFilter = filter;

        updateFilterAppearance();
        renderTables();
    }

    private void updateFilterAppearance() {

        TextView[] filters = {
                filterAllTables,
                filterAvailableTables,
                filterOccupiedTables,
                filterReservedTables
        };

        String[] names = {
                "All", "Available", "Occupied", "Reserved"
        };

        for (int i = 0; i < filters.length; i++) {

            if (currentFilter.equals(names[i])) {

                filters[i].setBackground(makeBackground("#35180D", 20));
                filters[i].setTextColor(Color.parseColor("#FFF1DE"));
                filters[i].setTypeface(null, Typeface.BOLD);

            } else {

                GradientDrawable bg = makeBackground("#FFF8EF", 20);
                bg.setStroke(dp(1), Color.parseColor("#E8C9A8"));
                filters[i].setBackground(bg);
                filters[i].setTextColor(Color.parseColor("#70412B"));
                filters[i].setTypeface(null, Typeface.NORMAL);
            }
        }
    }

    private void renderTables() {

        layoutTablesContainer.removeAllViews();

        String search = edtTableSearch.getText()
                .toString()
                .trim()
                .toLowerCase(Locale.ROOT);

        int displayed = 0;

        for (TableData.CafeTable table : tables) {

            boolean matchesSearch = table.name.toLowerCase(Locale.ROOT)
                    .contains(search);

            boolean matchesFilter = currentFilter.equals("All")
                    || table.status.equals(currentFilter);

            if (matchesSearch && matchesFilter) {

                layoutTablesContainer.addView(createTableCard(table));
                displayed++;
            }
        }

        txtTablesEmpty.setVisibility(
                displayed == 0 ? View.VISIBLE : View.GONE
        );

        updateStatistics();
        updateFilterAppearance();
    }

    private View createTableCard(TableData.CafeTable table) {

        LinearLayout card = new LinearLayout(this);

        card.setOrientation(LinearLayout.HORIZONTAL);
        card.setGravity(Gravity.CENTER_VERTICAL);
        card.setPadding(dp(13), dp(13), dp(13), dp(13));

        GradientDrawable cardBg = makeBackground("#FFFAF4", 17);
        cardBg.setStroke(dp(1), Color.parseColor("#E8C9A8"));
        card.setBackground(cardBg);
        card.setElevation(dp(2));

        LinearLayout.LayoutParams cardParams =
                new LinearLayout.LayoutParams(
                        LinearLayout.LayoutParams.MATCH_PARENT,
                        LinearLayout.LayoutParams.WRAP_CONTENT
                );

        cardParams.bottomMargin = dp(12);
        card.setLayoutParams(cardParams);

        ImageView icon = new ImageView(this);

        icon.setImageResource(R.drawable.ic_manage_tables);
        icon.setScaleType(ImageView.ScaleType.FIT_CENTER);
        icon.setPadding(dp(11), dp(11), dp(11), dp(11));
        icon.setBackground(makeBackground("#F3E5D3", 13));

        LinearLayout.LayoutParams iconParams =
                new LinearLayout.LayoutParams(dp(48), dp(48));

        iconParams.rightMargin = dp(12);
        card.addView(icon, iconParams);

        LinearLayout details = new LinearLayout(this);
        details.setOrientation(LinearLayout.VERTICAL);

        LinearLayout.LayoutParams detailsParams =
                new LinearLayout.LayoutParams(
                        0,
                        LinearLayout.LayoutParams.WRAP_CONTENT,
                        1
                );

        card.addView(details, detailsParams);

        TextView name = new TextView(this);

        name.setText(table.name);
        name.setTextSize(15);
        name.setTextColor(Color.parseColor("#35180D"));
        name.setTypeface(null, Typeface.BOLD);

        details.addView(name);

        TextView seats = new TextView(this);

        seats.setText(table.seats + " Seats  •  " + table.location);
        seats.setTextSize(12);
        seats.setTextColor(Color.parseColor("#806B5B"));

        LinearLayout.LayoutParams seatsParams =
                new LinearLayout.LayoutParams(
                        LinearLayout.LayoutParams.WRAP_CONTENT,
                        LinearLayout.LayoutParams.WRAP_CONTENT
                );

        seatsParams.topMargin = dp(4);
        details.addView(seats, seatsParams);

        TextView status = new TextView(this);

        status.setText(table.status);
        status.setTextSize(11);
        status.setTypeface(null, Typeface.BOLD);
        status.setGravity(Gravity.CENTER);
        status.setPadding(dp(10), dp(6), dp(10), dp(6));

        int statusColor;
        int statusBackground;

        if (table.status.equals("Available")) {

            statusColor = Color.parseColor("#638B48");
            statusBackground = Color.parseColor("#EAF2E4");

        } else if (table.status.equals("Occupied")) {

            statusColor = Color.parseColor("#C47A28");
            statusBackground = Color.parseColor("#FFF1DC");

        } else {

            statusColor = Color.parseColor("#70412B");
            statusBackground = Color.parseColor("#F3E5D3");
        }

        status.setTextColor(statusColor);
        status.setBackground(makeBackground(statusBackground, 20));

        card.addView(status);

        card.setOnClickListener(v -> showTableOptions(table));

        return card;
    }

    private void updateStatistics() {

        int available = 0;
        int occupied = 0;

        for (TableData.CafeTable table : tables) {

            if (table.status.equals("Available")) {
                available++;
            }

            if (table.status.equals("Occupied")) {
                occupied++;
            }
        }

        txtTotalTables.setText(String.valueOf(tables.size()));
        txtAvailableTables.setText(String.valueOf(available));
        txtOccupiedTables.setText(String.valueOf(occupied));
    }

    // ------------------------------------------------
    // TABLE OPTIONS
    // ------------------------------------------------

    private void showTableOptions(TableData.CafeTable table) {
        boolean isAdmin = com.example.cafemanagement.api.SessionManager.getInstance(this).isAdmin();
        String[] options = isAdmin
                ? new String[]{
                "Manage Reservation",
                "View Reservations",
                "Change Status",
                "Edit Table",
                "Delete Table"
        }
                : new String[]{
                "Manage Reservation",
                "View Reservations",
                "Change Status"
        };

        new AlertDialog.Builder(this)
                .setTitle(table.name)
                .setItems(options, (dialog, which) -> {

                    if (which == 0) {

                        showReservationDialog(table);

                    } else if (which == 1) {

                        showReservations(table);

                    } else if (which == 2) {

                        showStatusDialog(table);

                    } else if (which == 3) {

                        showAddEditDialog(table);

                    } else {

                        confirmDelete(table);
                    }
                })
                .show();
    }

    // ------------------------------------------------
    // CREATE RESERVATION
    // ------------------------------------------------

    private void showReservationDialog(TableData.CafeTable table) {

        if (table.status.equals("Occupied")) {

            showMessage(
                    "Table Occupied",
                    "This table is currently occupied. Release it before accepting a reservation."
            );

            return;
        }

        LinearLayout form = new LinearLayout(this);

        form.setOrientation(LinearLayout.VERTICAL);
        form.setPadding(dp(20), dp(8), dp(20), dp(5));

        EditText edtCustomer = new EditText(this);
        edtCustomer.setHint("Customer name");
        edtCustomer.setSingleLine(true);
        form.addView(edtCustomer);

        EditText edtGuests = new EditText(this);
        edtGuests.setHint("Number of guests");
        edtGuests.setInputType(
                android.text.InputType.TYPE_CLASS_NUMBER
        );
        form.addView(edtGuests);

        EditText edtDate = new EditText(this);
        edtDate.setHint("Select reservation date");
        edtDate.setFocusable(false);
        edtDate.setClickable(true);
        form.addView(edtDate);

        EditText edtStart = new EditText(this);
        edtStart.setHint("Select start time");
        edtStart.setFocusable(false);
        edtStart.setClickable(true);
        form.addView(edtStart);

        EditText edtEnd = new EditText(this);
        edtEnd.setHint("Select end time");
        edtEnd.setFocusable(false);
        edtEnd.setClickable(true);
        form.addView(edtEnd);

        setupDatePicker(edtDate);
        setupTimePicker(edtStart);
        setupTimePicker(edtEnd);

        AlertDialog dialog = new AlertDialog.Builder(this)
                .setTitle("New Reservation")
                .setView(form)
                .setNegativeButton("Cancel", null)
                .setPositiveButton("Reserve", null)
                .create();

        dialog.setOnShowListener(d -> {

            dialog.getButton(AlertDialog.BUTTON_POSITIVE)
                    .setOnClickListener(v -> {

                        String customer = edtCustomer.getText()
                                .toString().trim();

                        String guestsText = edtGuests.getText()
                                .toString().trim();

                        String date = edtDate.getText()
                                .toString().trim();

                        String start = edtStart.getText()
                                .toString().trim();

                        String end = edtEnd.getText()
                                .toString().trim();

                        if (customer.isEmpty()
                                || guestsText.isEmpty()
                                || date.isEmpty()
                                || start.isEmpty()
                                || end.isEmpty()) {

                            showToast("Please complete all reservation fields");
                            return;
                        }

                        int guests;

                        try {

                            guests = Integer.parseInt(guestsText);

                        } catch (NumberFormatException e) {

                            showToast("Enter a valid guest count");
                            return;
                        }

                        if (guests <= 0 || guests > table.seats) {

                            showToast(
                                    "Guest count must be between 1 and "
                                            + table.seats
                            );

                            return;
                        }

                        if (!isValidDate(date)
                                || !isValidTime(start)
                                || !isValidTime(end)) {

                            showToast("Select a valid date and time");
                            return;
                        }

                        int startMinutes = TableData.timeToMinutes(start);
                        int endMinutes = TableData.timeToMinutes(end);

                        if (startMinutes >= endMinutes) {

                            showToast("End time must be later than start time");
                            return;
                        }

                        if (isReservationInPast(date, start)) {

                            showToast("Reservation cannot be in the past");
                            return;
                        }

                        if (TableData.hasReservationConflict(
                                table.name,
                                date,
                                start,
                                end
                        )) {

                            showMessage(
                                    "Reservation Conflict",
                                    "This table already has a reservation during the selected time slot. Please select another time."
                            );

                            return;
                        }

                        TableData.Reservation newReservation =
                                new TableData.Reservation(
                                        table.name,
                                        customer,
                                        guests,
                                        date,
                                        start,
                                        end
                                );
                        TableData.reservations.add(newReservation);

                        table.status = "Reserved";

                        ApiClient.createReservation(
                                newReservation,
                                new ApiClient.Callback<TableData.Reservation>() {
                                    @Override
                                    public void onSuccess(TableData.Reservation saved) {
                                        newReservation.id = saved.id;
                                        newReservation.tableId = saved.tableId;
                                    }

                                    @Override
                                    public void onError(String message) {
                                    }
                                }
                        );

                        dialog.dismiss();
                        renderTables();

                        showToast("Reservation created successfully");
                    });
        });

        dialog.show();
    }

    // ------------------------------------------------
    // VIEW AND CANCEL RESERVATIONS
    // ------------------------------------------------

    private void showReservations(TableData.CafeTable table) {

        ArrayList<TableData.Reservation> activeReservations =
                new ArrayList<>();

        for (TableData.Reservation reservation : TableData.reservations) {

            if (reservation.tableName.equalsIgnoreCase(table.name)
                    && !reservation.status.equals("Cancelled")) {

                activeReservations.add(reservation);
            }
        }

        if (activeReservations.isEmpty()) {

            showMessage(
                    "No Reservations",
                    "There are currently no active reservations for "
                            + table.name + "."
            );

            return;
        }

        String[] reservationItems = new String[activeReservations.size()];

        for (int i = 0; i < activeReservations.size(); i++) {

            TableData.Reservation reservation = activeReservations.get(i);

            reservationItems[i] =
                    reservation.customerName
                            + "  •  " + reservation.guests + " guests\n"
                            + reservation.date
                            + "  |  " + reservation.startTime
                            + " - " + reservation.endTime;
        }

        new AlertDialog.Builder(this)
                .setTitle("Reservations - " + table.name)
                .setItems(reservationItems, (dialog, which) -> {

                    TableData.Reservation selected =
                            activeReservations.get(which);

                    showReservationDetails(table, selected);
                })
                .setNegativeButton("Close", null)
                .show();
    }

    private void showReservationDetails(
            TableData.CafeTable table,
            TableData.Reservation reservation
    ) {

        String details =
                "Customer: " + reservation.customerName
                        + "\nGuests: " + reservation.guests
                        + "\nDate: " + reservation.date
                        + "\nTime: " + reservation.startTime
                        + " - " + reservation.endTime
                        + "\nStatus: " + reservation.status;

        new AlertDialog.Builder(this)
                .setTitle("Reservation Details")
                .setMessage(details)
                .setNegativeButton("Close", null)
                .setNeutralButton("Cancel Reservation", (dialog, which) -> {

                    new AlertDialog.Builder(this)
                            .setTitle("Cancel Reservation")
                            .setMessage(
                                    "Are you sure you want to cancel this reservation?"
                            )
                            .setNegativeButton("No", null)
                            .setPositiveButton("Yes, Cancel", (d, w) -> {

                                reservation.status = "Cancelled";

                                if (reservation.id != null && !reservation.id.isEmpty()) {
                                    ApiClient.cancelReservation(reservation.id, null);
                                }

                                updateTableReservationStatus(table);

                                renderTables();

                                showToast("Reservation cancelled");
                            })
                            .show();
                })
                .show();
    }

    private void updateTableReservationStatus(
            TableData.CafeTable table
    ) {

        if (table.status.equals("Occupied")) {
            return;
        }

        boolean hasActive = false;

        for (TableData.Reservation reservation : TableData.reservations) {

            if (reservation.tableName.equalsIgnoreCase(table.name)
                    && !reservation.status.equals("Cancelled")) {

                hasActive = true;
                break;
            }
        }

        table.status = hasActive ? "Reserved" : "Available";
    }

    // ------------------------------------------------
    // DATE AND TIME PICKERS
    // ------------------------------------------------

    private void setupDatePicker(EditText target) {

        target.setOnClickListener(v -> {

            Calendar calendar = Calendar.getInstance();

            DatePickerDialog picker = new DatePickerDialog(
                    this,
                    (view, year, month, day) -> {

                        target.setText(String.format(
                                Locale.US,
                                "%04d-%02d-%02d",
                                year,
                                month + 1,
                                day
                        ));
                    },
                    calendar.get(Calendar.YEAR),
                    calendar.get(Calendar.MONTH),
                    calendar.get(Calendar.DAY_OF_MONTH)
            );

            picker.getDatePicker().setMinDate(
                    System.currentTimeMillis() - 1000
            );

            picker.show();
        });
    }

    private void setupTimePicker(EditText target) {

        target.setOnClickListener(v -> {

            Calendar calendar = Calendar.getInstance();

            TimePickerDialog picker = new TimePickerDialog(
                    this,
                    (view, hour, minute) -> {

                        target.setText(String.format(
                                Locale.US,
                                "%02d:%02d",
                                hour,
                                minute
                        ));
                    },
                    calendar.get(Calendar.HOUR_OF_DAY),
                    calendar.get(Calendar.MINUTE),
                    true
            );

            picker.show();
        });
    }

    // ------------------------------------------------
    // VALIDATION
    // ------------------------------------------------

    private boolean isValidDate(String date) {

        dateFormat.setLenient(false);

        try {

            Date parsed = dateFormat.parse(date);

            return parsed != null
                    && dateFormat.format(parsed).equals(date);

        } catch (ParseException e) {

            return false;
        }
    }

    private boolean isValidTime(String time) {

        timeFormat.setLenient(false);

        try {

            Date parsed = timeFormat.parse(time);

            return parsed != null
                    && timeFormat.format(parsed).equals(time);

        } catch (ParseException e) {

            return false;
        }
    }

    private boolean isReservationInPast(
            String date,
            String startTime
    ) {

        try {

            Date parsedDate = dateFormat.parse(date);

            if (parsedDate == null) {
                return true;
            }

            String[] parts = startTime.split(":");

            Calendar reservationStart = Calendar.getInstance();

            reservationStart.setTime(parsedDate);

            reservationStart.set(
                    Calendar.HOUR_OF_DAY,
                    Integer.parseInt(parts[0])
            );

            reservationStart.set(
                    Calendar.MINUTE,
                    Integer.parseInt(parts[1])
            );

            reservationStart.set(Calendar.SECOND, 0);
            reservationStart.set(Calendar.MILLISECOND, 0);

            return reservationStart.getTimeInMillis()
                    < System.currentTimeMillis();

        } catch (Exception e) {

            return true;
        }
    }

    // ------------------------------------------------
    // EDIT TABLE
    // ------------------------------------------------

    private void showAddEditDialog(TableData.CafeTable existingTable) {

        boolean isEditing = existingTable != null;

        LinearLayout form = new LinearLayout(this);
        form.setOrientation(LinearLayout.VERTICAL);
        form.setPadding(dp(20), dp(10), dp(20), dp(5));

        EditText edtName = new EditText(this);
        edtName.setHint("Table name (e.g. Table 13)");
        edtName.setSingleLine(true);
        form.addView(edtName);

        EditText edtSeats = new EditText(this);
        edtSeats.setHint("Number of seats");
        edtSeats.setInputType(
                android.text.InputType.TYPE_CLASS_NUMBER
        );
        form.addView(edtSeats);

        TextView statusLabel = new TextView(this);
        statusLabel.setText("Table Status");
        statusLabel.setTextColor(Color.parseColor("#35180D"));
        statusLabel.setPadding(0, dp(15), 0, dp(5));
        form.addView(statusLabel);

        Spinner spinnerStatus = new Spinner(this);

        ArrayAdapter<String> adapter = new ArrayAdapter<>(
                this,
                android.R.layout.simple_spinner_item,
                statuses
        );

        adapter.setDropDownViewResource(
                android.R.layout.simple_spinner_dropdown_item
        );

        spinnerStatus.setAdapter(adapter);
        form.addView(spinnerStatus);

        if (isEditing) {

            edtName.setText(existingTable.name);
            edtSeats.setText(String.valueOf(existingTable.seats));

            for (int i = 0; i < statuses.length; i++) {

                if (statuses[i].equals(existingTable.status)) {
                    spinnerStatus.setSelection(i);
                    break;
                }
            }
        }

        AlertDialog dialog = new AlertDialog.Builder(this)
                .setTitle("Edit Table")
                .setView(form)
                .setNegativeButton("Cancel", null)
                .setPositiveButton("Update", null)
                .create();

        dialog.setOnShowListener(d -> {

            dialog.getButton(AlertDialog.BUTTON_POSITIVE)
                    .setOnClickListener(v -> {

                        String name = edtName.getText()
                                .toString().trim();

                        String seatsText = edtSeats.getText()
                                .toString().trim();

                        if (name.isEmpty() || seatsText.isEmpty()) {

                            showToast("Please complete all required fields");
                            return;
                        }

                        int seatCount;

                        try {

                            seatCount = Integer.parseInt(seatsText);

                        } catch (NumberFormatException e) {

                            showToast("Enter a valid seat count");
                            return;
                        }

                        if (seatCount <= 0 || seatCount > 100) {

                            showToast("Enter between 1 and 100 seats");
                            return;
                        }

                        for (TableData.CafeTable table : tables) {

                            if (table != existingTable
                                    && table.name.equalsIgnoreCase(name)) {

                                edtName.setError("This table already exists");
                                return;
                            }
                        }

                        String requestedStatus =
                                spinnerStatus.getSelectedItem().toString();

                        if (requestedStatus.equals("Reserved")
                                && !hasActiveReservation(existingTable.name)) {

                            showToast(
                                    "Create a reservation before setting this status"
                            );

                            return;
                        }

                        if (requestedStatus.equals("Available")
                                && hasActiveReservation(existingTable.name)) {

                            showToast(
                                    "Cancel active reservations before making this table available"
                            );

                            return;
                        }

                        String oldName = existingTable.name;
                        existingTable.name = name;
                        existingTable.seats = seatCount;
                        existingTable.status = requestedStatus;

                        if (oldName != null && !oldName.equalsIgnoreCase(name)) {
                            for (TableData.Reservation reservation : TableData.reservations) {
                                if (reservation.tableName != null
                                        && reservation.tableName.equalsIgnoreCase(oldName)) {
                                    reservation.tableName = name;
                                }
                            }
                        }

                        ApiClient.updateTable(existingTable, null);

                        renderTables();
                        dialog.dismiss();

                        showToast("Table updated successfully");
                    });
        });

        dialog.show();
    }

    // ------------------------------------------------
    // CHANGE STATUS
    // ------------------------------------------------

    private void showStatusDialog(TableData.CafeTable table) {

        new AlertDialog.Builder(this)
                .setTitle("Change Table Status")
                .setItems(statuses, (dialog, which) -> {

                    String newStatus = statuses[which];

                    if (newStatus.equals("Reserved")
                            && !hasActiveReservation(table.name)) {

                        showToast(
                                "Create a reservation before setting this status"
                        );

                        return;
                    }

                    if (newStatus.equals("Available")
                            && hasActiveReservation(table.name)) {

                        showToast(
                                "Cancel active reservations before making this table available"
                        );

                        return;
                    }

                    if (table.status.equals("Occupied")
                            && newStatus.equals("Reserved")) {

                        showToast(
                                "Release the occupied table before reserving it"
                        );

                        return;
                    }

                    table.status = newStatus;

                    if (table.id != null && !table.id.isEmpty()) {
                        ApiClient.updateTableStatus(table.id, newStatus, null);
                    }

                    renderTables();

                    showToast("Table status updated");
                })
                .show();
    }

    // ------------------------------------------------
    // RESERVATION CHECK
    // ------------------------------------------------

    private boolean hasActiveReservation(String tableName) {

        for (TableData.Reservation reservation : TableData.reservations) {

            if (reservation.tableName.equalsIgnoreCase(tableName)
                    && !reservation.status.equals("Cancelled")) {

                return true;
            }
        }

        return false;
    }

    // ------------------------------------------------
    // DELETE TABLE
    // ------------------------------------------------

    private void confirmDelete(TableData.CafeTable table) {

        new AlertDialog.Builder(this)
                .setTitle("Delete Table")
                .setMessage(
                        "Are you sure you want to delete " + table.name + "?"
                )
                .setNegativeButton("Cancel", null)
                .setPositiveButton("Delete", (dialog, which) -> {

                    tables.remove(table);

                    if (table.id != null && !table.id.isEmpty()) {
                        ApiClient.deleteTable(table.id, null);
                    }

                    TableData.reservations.removeIf(
                            reservation ->
                                    reservation.tableName.equalsIgnoreCase(
                                            table.name
                                    )
                    );

                    renderTables();

                    showToast("Table deleted successfully");
                })
                .show();
    }

    // ------------------------------------------------
    // HELPERS
    // ------------------------------------------------

    private void showMessage(String title, String message) {

        new AlertDialog.Builder(this)
                .setTitle(title)
                .setMessage(message)
                .setPositiveButton("OK", null)
                .show();
    }

    private void showToast(String message) {

        Toast.makeText(
                this,
                message,
                Toast.LENGTH_SHORT
        ).show();
    }

    private GradientDrawable makeBackground(String color, int radius) {

        GradientDrawable drawable = new GradientDrawable();

        drawable.setColor(Color.parseColor(color));
        drawable.setCornerRadius(dp(radius));

        return drawable;
    }

    private GradientDrawable makeBackground(int color, int radius) {

        GradientDrawable drawable = new GradientDrawable();

        drawable.setColor(color);
        drawable.setCornerRadius(dp(radius));

        return drawable;
    }

    private int dp(int value) {

        return (int) (value * getResources()
                .getDisplayMetrics().density + 0.5f);
    }
}
