
package com.example.cafemanagement;

import android.app.DatePickerDialog;
import android.app.TimePickerDialog;
import android.os.Bundle;
import android.widget.ArrayAdapter;
import android.widget.Button;
import android.widget.EditText;
import android.widget.ImageButton;
import android.widget.Spinner;
import android.widget.Toast;

import androidx.appcompat.app.AlertDialog;
import androidx.appcompat.app.AppCompatActivity;

import com.example.cafemanagement.api.ApiClient;

import java.text.ParseException;
import java.text.SimpleDateFormat;
import java.util.Calendar;
import java.util.Date;
import java.util.Locale;

public class AddTableActivity extends AppCompatActivity {

    private EditText edtTableName;
    private EditText edtTableSeats;

    private Spinner spinnerTableLocation;

    private EditText edtCustomerName;
    private EditText edtGuestCount;
    private EditText edtReservationDate;
    private EditText edtStartTime;
    private EditText edtEndTime;

    private Button btnSaveTable;
    private Button btnCancelTable;
    private ImageButton btnBack;

    private final SimpleDateFormat dateFormat =
            new SimpleDateFormat("yyyy-MM-dd", Locale.US);

    private final SimpleDateFormat timeFormat =
            new SimpleDateFormat("HH:mm", Locale.US);

    private final String[] locations = {
            "Indoor",
            "Outdoor",
            "Terrace",
            "Private"
    };

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_add_table);

        TableData.initialize();

        initializeViews();
        setupLocationSpinner();
        setupDatePicker();
        setupTimePickers();
        setupListeners();
    }

    private void initializeViews() {

        btnBack = findViewById(R.id.btnBackAddTable);

        edtTableName = findViewById(R.id.edtNewTableName);
        edtTableSeats = findViewById(R.id.edtNewTableSeats);

        spinnerTableLocation =
                findViewById(R.id.spinnerNewTableLocation);

        edtCustomerName =
                findViewById(R.id.edtFirstReservationCustomer);

        edtGuestCount =
                findViewById(R.id.edtFirstReservationGuests);

        edtReservationDate =
                findViewById(R.id.edtFirstReservationDate);

        edtStartTime =
                findViewById(R.id.edtFirstReservationStart);

        edtEndTime =
                findViewById(R.id.edtFirstReservationEnd);

        btnSaveTable = findViewById(R.id.btnSaveNewTable);
        btnCancelTable = findViewById(R.id.btnCancelNewTable);
    }

    private void setupLocationSpinner() {

        ArrayAdapter<String> adapter = new ArrayAdapter<>(
                this,
                android.R.layout.simple_spinner_item,
                locations
        );

        adapter.setDropDownViewResource(
                android.R.layout.simple_spinner_dropdown_item
        );

        spinnerTableLocation.setAdapter(adapter);
    }

    private void setupDatePicker() {

        edtReservationDate.setOnClickListener(v -> {

            Calendar calendar = Calendar.getInstance();

            DatePickerDialog datePicker = new DatePickerDialog(
                    this,
                    (view, year, month, dayOfMonth) -> {

                        String selectedDate = String.format(
                                Locale.US,
                                "%04d-%02d-%02d",
                                year,
                                month + 1,
                                dayOfMonth
                        );

                        edtReservationDate.setText(selectedDate);

                    },
                    calendar.get(Calendar.YEAR),
                    calendar.get(Calendar.MONTH),
                    calendar.get(Calendar.DAY_OF_MONTH)
            );

            // Do not allow past dates.
            datePicker.getDatePicker().setMinDate(
                    System.currentTimeMillis() - 1000
            );

            datePicker.show();
        });
    }

    private void setupTimePickers() {

        edtStartTime.setOnClickListener(v ->
                showTimePicker(edtStartTime)
        );

        edtEndTime.setOnClickListener(v ->
                showTimePicker(edtEndTime)
        );
    }

    private void showTimePicker(EditText target) {

        Calendar calendar = Calendar.getInstance();

        TimePickerDialog timePicker = new TimePickerDialog(
                this,
                (view, hourOfDay, minute) -> {

                    String selectedTime = String.format(
                            Locale.US,
                            "%02d:%02d",
                            hourOfDay,
                            minute
                    );

                    target.setText(selectedTime);

                },
                calendar.get(Calendar.HOUR_OF_DAY),
                calendar.get(Calendar.MINUTE),
                false
        );

        timePicker.show();
    }

    private void setupListeners() {

        btnBack.setOnClickListener(v -> finish());

        btnCancelTable.setOnClickListener(v -> finish());

        btnSaveTable.setOnClickListener(v -> saveTable());
    }

    private void saveTable() {

        String tableName = edtTableName.getText()
                .toString().trim();

        String seatsText = edtTableSeats.getText()
                .toString().trim();

        String location = spinnerTableLocation
                .getSelectedItem().toString();

        // Validate table information.
        if (tableName.isEmpty()) {

            edtTableName.setError("Enter table name");
            edtTableName.requestFocus();
            return;
        }

        if (seatsText.isEmpty()) {

            edtTableSeats.setError("Enter seating capacity");
            edtTableSeats.requestFocus();
            return;
        }

        int seats;

        try {

            seats = Integer.parseInt(seatsText);

        } catch (NumberFormatException e) {

            edtTableSeats.setError("Enter a valid number");
            return;
        }

        if (seats <= 0 || seats > 100) {

            edtTableSeats.setError("Enter between 1 and 100 seats");
            return;
        }

        // Prevent duplicate table names.
        if (TableData.tableExists(tableName)) {

            new AlertDialog.Builder(this)
                    .setTitle("Table Already Exists")
                    .setMessage(
                            "A table with the name \"" + tableName
                                    + "\" already exists. Please use a different table name."
                    )
                    .setPositiveButton("OK", null)
                    .show();

            edtTableName.setError("Table already exists");
            return;
        }

        // Read optional reservation information.
        String customer = edtCustomerName.getText()
                .toString().trim();

        String guestsText = edtGuestCount.getText()
                .toString().trim();

        String date = edtReservationDate.getText()
                .toString().trim();

        String startTime = edtStartTime.getText()
                .toString().trim();

        String endTime = edtEndTime.getText()
                .toString().trim();

        boolean hasAnyReservationData =
                !customer.isEmpty()
                        || !guestsText.isEmpty()
                        || !date.isEmpty()
                        || !startTime.isEmpty()
                        || !endTime.isEmpty();

        // No reservation: create an available table.
        if (!hasAnyReservationData) {

            TableData.CafeTable createdTable =
                    new TableData.CafeTable(
                            tableName,
                            seats,
                            "Available",
                            location
                    );
            TableData.tables.add(createdTable);

            ApiClient.createTable(
                    tableName, seats, location, null,
                    new ApiClient.Callback<TableData.CafeTable>() {
                        @Override
                        public void onSuccess(TableData.CafeTable saved) {
                            createdTable.id = saved.id;
                        }

                        @Override
                        public void onError(String message) {
                        }
                    }
            );

            showSuccess("Table created successfully");
            return;
        }

        // If any reservation information is entered,
        // all reservation fields become required.
        if (customer.isEmpty()
                || guestsText.isEmpty()
                || date.isEmpty()
                || startTime.isEmpty()
                || endTime.isEmpty()) {

            showError(
                    "Incomplete Reservation",
                    "Please complete all reservation fields or leave them all empty."
            );

            return;
        }

        int guests;

        try {

            guests = Integer.parseInt(guestsText);

        } catch (NumberFormatException e) {

            edtGuestCount.setError("Enter a valid guest count");
            return;
        }

        if (guests <= 0) {

            edtGuestCount.setError("At least one guest is required");
            return;
        }

        if (guests > seats) {

            edtGuestCount.setError(
                    "Guests cannot exceed table capacity of " + seats
            );

            showError(
                    "Capacity Exceeded",
                    "This table has only " + seats
                            + " seats. Please reduce the guest count."
            );

            return;
        }

        // Validate date and time.
        if (!isValidDate(date)) {

            showError(
                    "Invalid Date",
                    "Please select a valid reservation date."
            );

            return;
        }

        if (!isValidTime(startTime) || !isValidTime(endTime)) {

            showError(
                    "Invalid Time",
                    "Please select valid start and end times."
            );

            return;
        }

        int startMinutes = TableData.timeToMinutes(startTime);
        int endMinutes = TableData.timeToMinutes(endTime);

        if (startMinutes >= endMinutes) {

            showError(
                    "Invalid Time Slot",
                    "End time must be later than start time."
            );

            return;
        }

        if (isReservationInPast(date, startTime)) {

            showError(
                    "Past Reservation",
                    "You cannot create a reservation for a time that has already passed."
            );

            return;
        }

        // Check overlapping reservations.
        if (TableData.hasReservationConflict(
                tableName,
                date,
                startTime,
                endTime
        )) {

            showError(
                    "Reservation Conflict",
                    "This table already has a reservation during the selected time slot."
            );

            return;
        }

        // Create the table as Reserved.
        TableData.CafeTable newTable =
                new TableData.CafeTable(
                        tableName,
                        seats,
                        "Reserved",
                        location
                );

        // Create its first reservation.
        TableData.Reservation reservation =
                new TableData.Reservation(
                        tableName,
                        customer,
                        guests,
                        date,
                        startTime,
                        endTime
                );

        TableData.tables.add(newTable);
        TableData.reservations.add(reservation);

        ApiClient.createTable(
                tableName, seats, location, reservation,
                new ApiClient.Callback<TableData.CafeTable>() {
                    @Override
                    public void onSuccess(TableData.CafeTable saved) {
                        newTable.id = saved.id;
                        ApiClient.syncReservations(null);
                    }

                    @Override
                    public void onError(String message) {
                    }
                }
        );

        showSuccess("Table and first reservation created successfully");
    }

    private boolean isValidDate(String date) {

        dateFormat.setLenient(false);

        try {

            Date parsedDate = dateFormat.parse(date);

            return parsedDate != null
                    && dateFormat.format(parsedDate).equals(date);

        } catch (ParseException e) {

            return false;
        }
    }

    private boolean isValidTime(String time) {

        timeFormat.setLenient(false);

        try {

            Date parsedTime = timeFormat.parse(time);

            return parsedTime != null
                    && timeFormat.format(parsedTime).equals(time);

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

    private void showError(String title, String message) {

        new AlertDialog.Builder(this)
                .setTitle(title)
                .setMessage(message)
                .setPositiveButton("OK", null)
                .show();
    }

    private void showSuccess(String message) {

        Toast.makeText(
                this,
                message,
                Toast.LENGTH_LONG
        ).show();

        setResult(RESULT_OK);
        finish();
    }
}
