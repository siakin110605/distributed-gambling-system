package com.gamblingproject;

import android.content.Context;
import android.graphics.drawable.GradientDrawable;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ArrayAdapter;
import android.widget.TextView;

import androidx.annotation.NonNull;

import java.util.List;

/**
 * Adapter που εμφανίζει κάθε παιχνίδι σαν κάρτα (item_game.xml)
 * αντί για απλή γραμμή κειμένου, ώστε τα αποτελέσματα αναζήτησης
 * να είναι ευανάγνωστα πάνω στο σκούρο θέμα της εφαρμογής.
 */
public class GameListAdapter extends ArrayAdapter<String> {

    public GameListAdapter(@NonNull Context context, @NonNull List<String> gameJsonList) {
        super(context, 0, gameJsonList);
    }

    @NonNull
    @Override
    public View getView(int position, View convertView, @NonNull ViewGroup parent) {
        View view = convertView;
        if (view == null) {
            view = LayoutInflater.from(getContext()).inflate(R.layout.item_game, parent, false);
        }

        String gameJson = getItem(position);

        TextView tvGameName   = view.findViewById(R.id.tvGameName);
        TextView tvRiskBadge  = view.findViewById(R.id.tvRiskBadge);
        TextView tvProvider   = view.findViewById(R.id.tvProvider);
        TextView tvStars      = view.findViewById(R.id.tvStars);
        TextView tvBetCategory= view.findViewById(R.id.tvBetCategory);
        TextView tvBetRange   = view.findViewById(R.id.tvBetRange);

        String name     = extractField(gameJson, "GameName");
        String provider = extractField(gameJson, "ProviderName");
        String stars    = extractField(gameJson, "Stars");
        String risk     = extractField(gameJson, "RiskLevel");
        String betCat   = extractField(gameJson, "BetCategory");
        String minBet   = extractField(gameJson, "MinBet");
        String maxBet   = extractField(gameJson, "MaxBet");

        tvGameName.setText(name);
        tvProvider.setText(provider);
        tvStars.setText("⭐ " + stars);
        tvBetCategory.setText(betCat);
        tvBetRange.setText(minBet + " – " + maxBet + " FUN");

        tvRiskBadge.setText(risk == null ? "" : risk.toUpperCase());
        int riskColor;
        switch (risk == null ? "" : risk.toLowerCase()) {
            case "medium": riskColor = getContext().getColor(R.color.risk_medium); break;
            case "high":   riskColor = getContext().getColor(R.color.risk_high);   break;
            default:       riskColor = getContext().getColor(R.color.risk_low);
        }
        GradientDrawable badgeBg = (GradientDrawable) tvRiskBadge.getBackground().mutate();
        badgeBg.setColor(riskColor);
        tvRiskBadge.setBackground(badgeBg);

        return view;
    }

    // Βοηθητική: εξαγωγή πεδίου από JSON (ίδιο pattern με τα Activities)
    private String extractField(String json, String fieldName) {
        String key = "\"" + fieldName + "\"";
        int idx = json.indexOf(key);
        if (idx == -1) return "N/A";
        int colon = json.indexOf(":", idx + key.length());
        if (colon == -1) return "N/A";
        int start = colon + 1;
        while (start < json.length() && json.charAt(start) == ' ') start++;
        if (start < json.length() && json.charAt(start) == '"') {
            int end = json.indexOf('"', start + 1);
            return json.substring(start + 1, end);
        } else {
            int end = start;
            while (end < json.length() && json.charAt(end) != ',' && json.charAt(end) != '}') end++;
            return json.substring(start, end).trim();
        }
    }
}
