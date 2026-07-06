package com.gamblingproject;

import android.app.AlertDialog;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.view.View;
import android.widget.*;
import androidx.appcompat.app.AppCompatActivity;

import java.util.Locale;

public class PlayActivity extends AppCompatActivity {

    private TextView tvGameName, tvGameInfo, tvResult;
    private EditText etBetAmount;
    private Button btnPlay, btnRate;
    private ProgressBar progressBar;

    private String playerId;
    private String gameName;
    private String gameJson;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_play);

        // Λήψη δεδομένων από SearchActivity
        playerId = getIntent().getStringExtra("playerId");
        gameName = getIntent().getStringExtra("gameName");
        gameJson = getIntent().getStringExtra("gameJson");

        // Εύρεση views
        tvGameName  = findViewById(R.id.tvGameName);
        tvGameInfo  = findViewById(R.id.tvGameInfo);
        etBetAmount = findViewById(R.id.etBetAmount);
        btnPlay     = findViewById(R.id.btnPlay);
        btnRate     = findViewById(R.id.btnRate);
        progressBar = findViewById(R.id.progressBar);
        tvResult    = findViewById(R.id.tvResult);

        // Εμφάνιση πληροφοριών παιχνιδιού
        tvGameName.setText(extractField(gameJson, "GameName"));
        String risk   = extractField(gameJson, "RiskLevel");
        String minBet = extractField(gameJson, "MinBet");
        String maxBet = extractField(gameJson, "MaxBet");
        String jackpot = extractField(gameJson, "Jackpot");
        tvGameInfo.setText("Risk: " + risk + " | Min: " + minBet + " | Max: " + maxBet + " | Jackpot: x" + jackpot);

        // Κουμπί Play
        btnPlay.setOnClickListener(v -> doPlay());

        // Κουμπί Rate
        btnRate.setOnClickListener(v -> showRateDialog());
    }

    private void doPlay() {
        String betStr = etBetAmount.getText().toString().trim();
        if (betStr.isEmpty()) {
            Toast.makeText(this, "Βάλε ποσό πονταρίσματος!", Toast.LENGTH_SHORT).show();
            return;
        }

        // Εμφάνιση loading
        progressBar.setVisibility(View.VISIBLE);
        btnPlay.setEnabled(false);
        tvResult.setText("");
        btnRate.setVisibility(View.GONE);

        String message = "PLAY|" + playerId + "|" + gameName + "|" + betStr;
        Handler mainHandler = new Handler(Looper.getMainLooper());

        TCPClient.sendAsync(message, response -> {
            mainHandler.post(() -> {
                progressBar.setVisibility(View.GONE);
                btnPlay.setEnabled(true);

                if (response == null || response.startsWith("ERROR")) {
                    tvResult.setTextColor(getColor(R.color.loss_red));
                    tvResult.setText("Σφάλμα: " + response);
                    return;
                }

                if (response.startsWith("WIN|")) {
                    double amount = Double.parseDouble(response.split("\\|")[1]);
                    tvResult.setTextColor(getColor(R.color.win_green));
                    tvResult.setText("🎉 ΚΕΡΔΙΣΕΣ!\n+" + String.format(Locale.US, "%.2f", amount) + " FUN");
                } else if (response.startsWith("LOSS|")) {
                    double amount = Double.parseDouble(response.split("\\|")[1]);
                    tvResult.setTextColor(getColor(R.color.loss_red));
                    tvResult.setText("😔 ΕΧΑΣΕΣ\n-" + String.format(Locale.US, "%.2f", amount) + " FUN");
                } else {
                    tvResult.setTextColor(getColor(R.color.text_primary));
                    tvResult.setText(response);
                }

                // Εμφάνιση κουμπιού βαθμολόγησης
                btnRate.setVisibility(View.VISIBLE);
            });
        });
    }

    // Dialog βαθμολόγησης παιχνιδιού (1-5 αστέρια)
    private void showRateDialog() {
        String[] options = {"⭐ 1", "⭐⭐ 2", "⭐⭐⭐ 3", "⭐⭐⭐⭐ 4", "⭐⭐⭐⭐⭐ 5"};
        new AlertDialog.Builder(this)
                .setTitle("Βαθμολόγησε το " + gameName)
                .setItems(options, (dialog, which) -> {
                    int stars = which + 1;
                    String message = "RATE_GAME|" + playerId + "|" + gameName + "|" + stars;
                    Handler mainHandler = new Handler(Looper.getMainLooper());
                    TCPClient.sendAsync(message, response -> {
                        mainHandler.post(() -> {
                            if (response != null && response.startsWith("OK")) {
                                Toast.makeText(this, "Βαθμολογία καταχωρήθηκε! ⭐" + stars, Toast.LENGTH_SHORT).show();
                                btnRate.setVisibility(View.GONE);
                            } else {
                                Toast.makeText(this, "Σφάλμα: " + response, Toast.LENGTH_SHORT).show();
                            }
                        });
                    });
                })
                .show();
    }

    // Βοηθητική: εξαγωγή πεδίου από JSON
    private String extractField(String json, String fieldName) {
        String key = "\"" + fieldName + "\"";
        int idx = json.indexOf(key);
        if (idx == -1) return "N/A";
        int colon = json.indexOf(":", idx + key.length());
        if (colon == -1) return "N/A";
        int start = colon + 1;
        while (start < json.length() && json.charAt(start) == ' ') start++;
        if (json.charAt(start) == '"') {
            int end = json.indexOf('"', start + 1);
            return json.substring(start + 1, end);
        } else {
            int end = start;
            while (end < json.length() && json.charAt(end) != ',' && json.charAt(end) != '}') end++;
            return json.substring(start, end).trim();
        }
    }
}