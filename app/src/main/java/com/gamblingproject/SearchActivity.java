package com.gamblingproject;

import android.content.Intent;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.view.View;
import android.widget.*;
import androidx.appcompat.app.AppCompatActivity;
import java.util.ArrayList;
import java.util.List;

public class SearchActivity extends AppCompatActivity {

    private EditText etStars;
    private Spinner spinnerRisk, spinnerBet;
    private Button btnSearch;
    private ProgressBar progressBar;
    private TextView tvResults;
    private ListView listGames;

    private String playerId;
    private List<String> gameNames = new ArrayList<>();
    private List<String> gameJsonList = new ArrayList<>();
    private ArrayAdapter<String> adapter;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_search);

        // Λήψη playerId από MainActivity
        playerId = getIntent().getStringExtra("playerId");

        // Εύρεση views
        etStars     = findViewById(R.id.etStars);
        spinnerRisk = findViewById(R.id.spinnerRisk);
        spinnerBet  = findViewById(R.id.spinnerBet);
        btnSearch   = findViewById(R.id.btnSearch);
        progressBar = findViewById(R.id.progressBar);
        tvResults   = findViewById(R.id.tvResults);
        listGames   = findViewById(R.id.listGames);

        // Ρύθμιση Spinner Risk
        ArrayAdapter<String> riskAdapter = new ArrayAdapter<>(this,
                android.R.layout.simple_spinner_item,
                new String[]{"any", "low", "medium", "high"});
        riskAdapter.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item);
        spinnerRisk.setAdapter(riskAdapter);

        // Ρύθμιση Spinner Bet
        ArrayAdapter<String> betAdapter = new ArrayAdapter<>(this,
                android.R.layout.simple_spinner_item,
                new String[]{"any", "$", "$$", "$$$"});
        betAdapter.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item);
        spinnerBet.setAdapter(betAdapter);

        // ListView adapter
        adapter = new ArrayAdapter<>(this,
                android.R.layout.simple_list_item_1, gameNames);
        listGames.setAdapter(adapter);

        // Κλικ σε παιχνίδι → PlayActivity
        listGames.setOnItemClickListener((parent, view, position, id) -> {
            Intent intent = new Intent(this, PlayActivity.class);
            intent.putExtra("playerId", playerId);
            intent.putExtra("gameJson", gameJsonList.get(position));
            intent.putExtra("gameName", gameNames.get(position));
            startActivity(intent);
        });

        // Κουμπί Αναζήτησης
        btnSearch.setOnClickListener(v -> doSearch());
    }

    private void doSearch() {
        String stars = etStars.getText().toString().trim();
        if (stars.isEmpty()) stars = "0";

        String risk = spinnerRisk.getSelectedItem().toString();
        String bet  = spinnerBet.getSelectedItem().toString();

        // Εμφάνιση loading
        progressBar.setVisibility(View.VISIBLE);
        btnSearch.setEnabled(false);
        tvResults.setText("Αναζήτηση...");
        gameNames.clear();
        gameJsonList.clear();
        adapter.notifyDataSetChanged();

        // Ασύγχρονη αποστολή σε Thread
        String message = "SEARCH|" + playerId + "|" + stars + "|" + risk + "|" + bet;
        Handler mainHandler = new Handler(Looper.getMainLooper());

        TCPClient.sendAsync(message, response -> {
            mainHandler.post(() -> {
                progressBar.setVisibility(View.GONE);
                btnSearch.setEnabled(true);

                if (response == null || response.startsWith("ERROR")) {
                    tvResults.setText("Σφάλμα: " + response);
                    return;
                }

                // Format: RESULT|game1Json;game2Json;...
                if (!response.startsWith("RESULT|")) {
                    tvResults.setText("Απάντηση: " + response);
                    return;
                }

                String data = response.substring("RESULT|".length());
                if (data.isEmpty()) {
                    tvResults.setText("Δεν βρέθηκαν παιχνίδια.");
                    return;
                }

                String[] games = data.split(";");
                for (String gameJson : games) {
                    if (gameJson.trim().isEmpty()) continue;
                    String name = extractField(gameJson, "GameName");
                    String risk2 = extractField(gameJson, "RiskLevel");
                    String minBet = extractField(gameJson, "MinBet");
                    String stars2 = extractField(gameJson, "Stars");
                    gameNames.add(name + " | " + risk2 + " | ⭐" + stars2 + " | Min: " + minBet + " FUN");
                    gameJsonList.add(gameJson);
                }

                adapter.notifyDataSetChanged();
                tvResults.setText("Βρέθηκαν " + gameNames.size() + " παιχνίδια:");
            });
        });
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