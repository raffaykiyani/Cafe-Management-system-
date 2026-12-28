package com.example.cafemanagement;

import android.content.Intent;
import android.graphics.Color;
import android.os.Bundle;
import android.view.View;
import android.widget.ProgressBar;
import android.widget.TextView;
import android.widget.Toast;

import androidx.appcompat.app.AppCompatActivity;

import com.example.cafemanagement.admin.AdminNavHelper;
import com.example.cafemanagement.api.ApiClient;

import org.json.JSONArray;
import org.json.JSONObject;

import java.util.Locale;

public class ForecastClosingActivity extends AppCompatActivity {

    private ProgressBar progressBar;
    private TextView txtForecast;
    private TextView txtClosing;
    private String exportText = "";

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        if (!AdminNavHelper.ensureAdminOrRedirect(this)) return;

        setContentView(R.layout.activity_forecast_closing);
        getWindow().setStatusBarColor(Color.parseColor("#0D0A09"));

        progressBar = findViewById(R.id.progressForecast);
        txtForecast = findViewById(R.id.txtDemandForecast);
        txtClosing = findViewById(R.id.txtClosingReport);

        findViewById(R.id.btnBackForecast).setOnClickListener(v -> finish());
        findViewById(R.id.btnExportZReport).setOnClickListener(v -> {
            if (exportText.isEmpty()) {
                Toast.makeText(this, "Report is still loading.", Toast.LENGTH_SHORT).show();
                return;
            }
            Intent share = new Intent(Intent.ACTION_SEND);
            share.setType("text/plain");
            share.putExtra(Intent.EXTRA_SUBJECT, "Café House Daily Closing Z-Report");
            share.putExtra(Intent.EXTRA_TEXT, exportText);
            startActivity(Intent.createChooser(share, "Export Z-Report"));
        });

        loadReport();
    }

    private void loadReport() {
        progressBar.setVisibility(View.VISIBLE);
        ApiClient.fetchForecastAndClosingReport(new ApiClient.Callback<JSONObject>() {
            @Override
            public void onSuccess(JSONObject d) {
                if (isFinishing() || isDestroyed()) return;
                progressBar.setVisibility(View.GONE);

                String forecast = String.format(
                        Locale.US,
                        "• Peak Rush Window: %s\n"
                                + "• Busiest Day of Week: %s\n"
                                + "• 30-Day Avg Daily Orders: %.1f\n"
                                + "• Projected Tomorrow Orders: %d",
                        d.optString("peakWindow", "N/A"),
                        d.optString("busiestDay", "N/A"),
                        d.optDouble("avgDailyOrders", 0),
                        d.optInt("projectedTomorrowOrders", 0)
                );
                txtForecast.setText(forecast);

                StringBuilder closing = new StringBuilder();
                closing.append(String.format(
                        Locale.US,
                        "• Total Paid Revenue: Rs. %.0f\n"
                                + "   - Cash: Rs. %.0f\n"
                                + "   - Card: Rs. %.0f\n"
                                + "   - Other: Rs. %.0f\n"
                                + "• Orders Today: %d (Completed: %d, Cancelled: %d)\n"
                                + "• Low-Stock Alerts: %d item(s)",
                        d.optDouble("todayPaidRevenue", 0),
                        d.optDouble("cashRevenue", 0),
                        d.optDouble("cardRevenue", 0),
                        d.optDouble("otherRevenue", 0),
                        d.optInt("todayOrders", 0),
                        d.optInt("todayCompleted", 0),
                        d.optInt("todayCancelled", 0),
                        d.optInt("lowStockCount", 0)
                ));

                JSONArray top = d.optJSONArray("topItems");
                if (top != null && top.length() > 0) {
                    closing.append("\n\nTop Items Today:");
                    for (int i = 0; i < top.length(); i++) {
                        JSONObject item = top.optJSONObject(i);
                        if (item != null) {
                            closing.append("\n  ").append(i + 1).append(". ")
                                    .append(item.optString("name"))
                                    .append(" (").append(item.optInt("quantity", 0)).append(" sold)");
                        }
                    }
                }
                txtClosing.setText(closing.toString());
                exportText = "CAFÉ HOUSE DAILY CLOSING Z-REPORT\n\n"
                        + closing + "\n\nDEMAND FORECAST\n" + forecast;
            }

            @Override
            public void onError(String message) {
                if (isFinishing() || isDestroyed()) return;
                progressBar.setVisibility(View.GONE);
                Toast.makeText(ForecastClosingActivity.this, message, Toast.LENGTH_SHORT).show();
            }
        });
    }
}
