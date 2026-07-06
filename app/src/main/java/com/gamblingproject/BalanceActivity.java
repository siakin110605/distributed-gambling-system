package com.gamblingproject;

import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.view.View;
import android.widget.*;
import androidx.appcompat.app.AppCompatActivity;

public class BalanceActivity extends AppCompatActivity {

    private TextView tvPlayerId, tvResult;
    private EditText etAmount;
    private Button btnAddBalance;
    private ProgressBar progressBar;

    private String playerId;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_balance);

        // Λήψη playerId από MainActivity
        playerId = getIntent().getStringExtra("playerId");

        // Εύρεση views
        tvPlayerId    = findViewById(R.id.tvPlayerId);
        tvResult      = findViewById(R.id.tvResult);
        etAmount      = findViewById(R.id.etAmount);
        btnAddBalance = findViewById(R.id.btnAddBalance);
        progressBar   = findViewById(R.id.progressBar);

        tvPlayerId.setText("Player: " + playerId);

        // Κουμπί Προσθήκης
        btnAddBalance.setOnClickListener(v -> doAddBalance());
    }

    private void doAddBalance() {
        String amountStr = etAmount.getText().toString().trim();
        if (amountStr.isEmpty()) {
            Toast.makeText(this, "Βάλε ποσό!", Toast.LENGTH_SHORT).show();
            return;
        }

        // Εμφάνιση loading
        progressBar.setVisibility(View.VISIBLE);
        btnAddBalance.setEnabled(false);
        tvResult.setText("");

        String message = "ADD_BALANCE|" + playerId + "|" + amountStr;
        Handler mainHandler = new Handler(Looper.getMainLooper());

        TCPClient.sendAsync(message, response -> {
            mainHandler.post(() -> {
                progressBar.setVisibility(View.GONE);
                btnAddBalance.setEnabled(true);

                if (response == null || response.startsWith("ERROR")) {
                    tvResult.setTextColor(getColor(R.color.loss_red));
                    tvResult.setText("Σφάλμα: " + response);
                    return;
                }

                // Format: OK|newBalance
                if (response.startsWith("OK|")) {
                    String newBalance = response.split("\\|")[1];
                    tvResult.setTextColor(getColor(R.color.win_green));
                    tvResult.setText("✅ Επιτυχία!\nΝέο Balance: " + newBalance + " FUN");
                    etAmount.setText("");
                } else {
                    tvResult.setTextColor(getColor(R.color.text_primary));
                    tvResult.setText(response);
                }
            });
        });
    }
}