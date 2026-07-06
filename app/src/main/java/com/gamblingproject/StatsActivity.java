package com.gamblingproject;

import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.view.View;
import android.widget.*;
import androidx.appcompat.app.AppCompatActivity;

public class StatsActivity extends AppCompatActivity {

    private TextView tvPlayerId, tvResult;
    private EditText etProvider;
    private Button btnStatsPlayer, btnStatsProvider;
    private ProgressBar progressBar;

    private String playerId;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_stats);

        // Λήψη playerId από MainActivity
        playerId = getIntent().getStringExtra("playerId");

        // Εύρεση views
        tvPlayerId       = findViewById(R.id.tvPlayerId);
        tvResult         = findViewById(R.id.tvResult);
        etProvider       = findViewById(R.id.etProvider);
        btnStatsPlayer   = findViewById(R.id.btnStatsPlayer);
        btnStatsProvider = findViewById(R.id.btnStatsProvider);
        progressBar      = findViewById(R.id.progressBar);

        tvPlayerId.setText("Player: " + playerId);

        // Κουμπί Stats Player
        btnStatsPlayer.setOnClickListener(v -> doStatsPlayer());

        // Κουμπί Stats Provider
        btnStatsProvider.setOnClickListener(v -> doStatsProvider());
    }

    // ── Στατιστικά Παίκτη ───────────────────────────────────────────
    private void doStatsPlayer() {
        showLoading(true);
        String message = "STATS_PLAYER|" + playerId;
        Handler mainHandler = new Handler(Looper.getMainLooper());

        TCPClient.sendAsync(message, response -> {
            mainHandler.post(() -> {
                showLoading(false);
                if (response == null || response.startsWith("ERROR")) {
                    tvResult.setTextColor(getColor(R.color.loss_red));
                    tvResult.setText("Σφάλμα: " + response);
                    return;
                }
                tvResult.setTextColor(getColor(R.color.text_primary));
                tvResult.setText("👤 Στατιστικά Παίκτη: " + playerId + "\n\n" + formatStats(response));
            });
        });
    }

    // ── Στατιστικά Provider ──────────────────────────────────────────
    private void doStatsProvider() {
        String provider = etProvider.getText().toString().trim();
        if (provider.isEmpty()) {
            Toast.makeText(this, "Βάλε όνομα Provider!", Toast.LENGTH_SHORT).show();
            return;
        }

        showLoading(true);
        String message = "STATS_PROVIDER|" + provider;
        Handler mainHandler = new Handler(Looper.getMainLooper());

        TCPClient.sendAsync(message, response -> {
            mainHandler.post(() -> {
                showLoading(false);
                if (response == null || response.startsWith("ERROR")) {
                    tvResult.setTextColor(getColor(R.color.loss_red));
                    tvResult.setText("Σφάλμα: " + response);
                    return;
                }
                tvResult.setTextColor(getColor(R.color.text_primary));
                tvResult.setText("🏢 Στατιστικά Provider: " + provider + "\n\n" + formatStats(response));
            });
        });
    }

    private void showLoading(boolean show) {
        progressBar.setVisibility(show ? View.VISIBLE : View.GONE);
        btnStatsPlayer.setEnabled(!show);
        btnStatsProvider.setEnabled(!show);
        if (show) tvResult.setText("");
    }

    // Format: "RESULT|game1:+100, game2:-50, Total:+50 FUN" -> μία γραμμή ανά τιμή
    private String formatStats(String response) {
        String[] parts = response.split("\\|", 2);
        if (parts.length < 2) return response;

        StringBuilder sb = new StringBuilder();
        for (String entry : parts[1].split(",\\s*")) {
            if (!entry.trim().isEmpty()) {
                sb.append("• ").append(entry.trim()).append("\n");
            }
        }
        return sb.length() > 0 ? sb.toString().trim() : response;
    }
}