package com.gamblingproject;

import android.content.Intent;
import android.os.Bundle;
import android.widget.Button;
import android.widget.EditText;
import android.widget.Toast;
import androidx.appcompat.app.AppCompatActivity;

public class MainActivity extends AppCompatActivity {

    private EditText etPlayerId;
    private Button btnSearch, btnBalance, btnStats;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_main);

        etPlayerId = findViewById(R.id.etPlayerId);
        btnSearch  = findViewById(R.id.btnSearch);
        btnBalance = findViewById(R.id.btnBalance);
        btnStats   = findViewById(R.id.btnStats);

        // Κουμπί Search → SearchActivity
        btnSearch.setOnClickListener(v -> {
            String playerId = etPlayerId.getText().toString().trim();
            if (playerId.isEmpty()) {
                Toast.makeText(this, "Βάλε Player ID!", Toast.LENGTH_SHORT).show();
                return;
            }
            Intent intent = new Intent(this, SearchActivity.class);
            intent.putExtra("playerId", playerId);
            startActivity(intent);
        });

        // Κουμπί Balance → BalanceActivity
        btnBalance.setOnClickListener(v -> {
            String playerId = etPlayerId.getText().toString().trim();
            if (playerId.isEmpty()) {
                Toast.makeText(this, "Βάλε Player ID!", Toast.LENGTH_SHORT).show();
                return;
            }
            Intent intent = new Intent(this, BalanceActivity.class);
            intent.putExtra("playerId", playerId);
            startActivity(intent);
        });

        // Κουμπί Stats → StatsActivity
        btnStats.setOnClickListener(v -> {
            String playerId = etPlayerId.getText().toString().trim();
            if (playerId.isEmpty()) {
                Toast.makeText(this, "Βάλε Player ID!", Toast.LENGTH_SHORT).show();
                return;
            }
            Intent intent = new Intent(this, StatsActivity.class);
            intent.putExtra("playerId", playerId);
            startActivity(intent);
        });
    }
}