package com.midrar.app.ui;

import android.app.AlertDialog;
import android.content.Context;
import android.graphics.Color;
import android.view.LayoutInflater;
import android.view.View;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;
import com.google.android.material.bottomsheet.BottomSheetDialog;
import com.midrar.app.R;
import com.midrar.app.data.AppState;
import com.midrar.app.data.DhikrItem;
import com.midrar.app.data.DhikrLibrary;
import com.midrar.app.data.FormulaItem;
import com.midrar.app.data.StorageManager;
import java.util.List;

public class FormulaBottomSheet {

    public interface OnFormulaSelectedListener {
        void onFormulaSelected(FormulaItem formula);
    }

    public static List<FormulaItem> getAllFormulas() {
        // Kept for backward compatibility
        return FormulaBottomSheetCompat.getAllFormulas();
    }

    public static void show(Context context, OnFormulaSelectedListener listener) {
        BottomSheetDialog dialog = new BottomSheetDialog(context, R.style.Theme_Midrar);
        View view = LayoutInflater.from(context).inflate(R.layout.dialog_formula_sheet, null);
        dialog.setContentView(view);

        StorageManager sm = StorageManager.getInstance(context);
        AppState state = sm.getState();
        LinearLayout container = view.findViewById(R.id.ll_formulas_container);
        container.removeAllViews();

        // 1. Header & Add Custom Dhikr Button
        TextView btnAddCustom = new TextView(context);
        btnAddCustom.setText("➕ إضافة ذكر أو وِرد خاص بك");
        btnAddCustom.setTextColor(Color.parseColor("#34D399"));
        btnAddCustom.setTextSize(13);
        btnAddCustom.setTypeface(null, android.graphics.Typeface.BOLD);
        btnAddCustom.setBackgroundResource(R.drawable.bg_pill_dark);
        btnAddCustom.setPadding(28, 16, 28, 16);
        btnAddCustom.setGravity(android.view.Gravity.CENTER);
        LinearLayout.LayoutParams btnLp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        btnLp.setMargins(0, 0, 0, 16);
        btnAddCustom.setLayoutParams(btnLp);
        btnAddCustom.setOnClickListener(v -> showAddCustomDialog(context, dialog, listener));
        container.addView(btnAddCustom);

        // 2. Render All Categories (100% UNLOCKED - ZERO LOCKED DHIKR!)
        List<DhikrItem> allDhikrs = DhikrLibrary.getAllDefaultDhikrs();
        if (state.customDhikrs != null) {
            allDhikrs.addAll(state.customDhikrs);
        }

        String currentCategory = "";
        for (DhikrItem d : allDhikrs) {
            if (!d.category.equals(currentCategory)) {
                currentCategory = d.category;
                TextView tvCatHeader = new TextView(context);
                tvCatHeader.setText("✨ " + currentCategory);
                tvCatHeader.setTextColor(Color.parseColor("#FBBF24"));
                tvCatHeader.setTextSize(14);
                tvCatHeader.setTypeface(null, android.graphics.Typeface.BOLD);
                tvCatHeader.setPadding(0, 16, 0, 8);
                container.addView(tvCatHeader);
            }

            boolean isSelected = d.id.equals(state.activeDhikrId);
            long lifetimeCount = state.dhikrLifetimeCounts.containsKey(d.id) ? state.dhikrLifetimeCounts.get(d.id) : 0L;

            LinearLayout itemLayout = new LinearLayout(context);
            itemLayout.setOrientation(LinearLayout.VERTICAL);
            itemLayout.setBackgroundResource(isSelected ? R.drawable.bg_pill_emerald : R.drawable.bg_card_rounded);
            itemLayout.setPadding(24, 18, 24, 18);

            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
            lp.setMargins(0, 8, 0, 8);
            itemLayout.setLayoutParams(lp);

            // Row: Title + (ⓘ Virtue Button)
            LinearLayout titleRow = new LinearLayout(context);
            titleRow.setOrientation(LinearLayout.HORIZONTAL);
            titleRow.setGravity(android.view.Gravity.CENTER_VERTICAL);

            TextView tvTitle = new TextView(context);
            tvTitle.setText(d.arabicText + (isSelected ? "  ✓ (المفعل)" : ""));
            tvTitle.setTextColor(Color.WHITE);
            tvTitle.setTextSize(16);
            tvTitle.setTypeface(null, android.graphics.Typeface.BOLD);
            LinearLayout.LayoutParams titleLp = new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1.0f);
            tvTitle.setLayoutParams(titleLp);
            titleRow.addView(tvTitle);

            TextView tvInfo = new TextView(context);
            tvInfo.setText(" ⓘ الفضل ");
            tvInfo.setTextColor(Color.parseColor("#FDE047"));
            tvInfo.setTextSize(12);
            tvInfo.setBackgroundResource(R.drawable.bg_pill_dark);
            tvInfo.setPadding(16, 6, 16, 6);
            tvInfo.setOnClickListener(v -> DhikrVirtueBottomSheet.show(context, d.id));
            titleRow.addView(tvInfo);

            itemLayout.addView(titleRow);

            // Virtue summary
            TextView tvVirtue = new TextView(context);
            tvVirtue.setText(d.virtueTwoLines);
            tvVirtue.setTextColor(Color.parseColor("#94A3B8"));
            tvVirtue.setTextSize(12);
            tvVirtue.setPadding(0, 6, 0, 4);
            itemLayout.addView(tvVirtue);

            // Individual Stats Count
            TextView tvStats = new TextView(context);
            tvStats.setText("ذكرك الإجمالي: " + formatArabic(lifetimeCount) + " مرة • المصدر: " + d.source);
            tvStats.setTextColor(Color.parseColor("#34D399"));
            tvStats.setTextSize(11);
            itemLayout.addView(tvStats);

            // Click to activate this Dhikr instantly
            itemLayout.setOnClickListener(v -> {
                sm.setActiveDhikr(d.id);
                if (listener != null) {
                    listener.onFormulaSelected(new FormulaItem(d.id, d.category, d.arabicText, d.virtueTwoLines, 0));
                }
                dialog.dismiss();
            });

            container.addView(itemLayout);
        }

        dialog.show();
    }

    private static void showAddCustomDialog(Context context, BottomSheetDialog parentDialog, OnFormulaSelectedListener listener) {
        AlertDialog.Builder builder = new AlertDialog.Builder(context);
        builder.setTitle("إضافة ذكر أو وِرد خاص");

        LinearLayout layout = new LinearLayout(context);
        layout.setOrientation(LinearLayout.VERTICAL);
        layout.setPadding(32, 20, 32, 10);

        final EditText etText = new EditText(context);
        etText.setHint("اكتب صيغة الذكر (مثال: رَبِّ انْصُرْنِي)");
        layout.addView(etText);

        final EditText etMeaning = new EditText(context);
        etMeaning.setHint("معناه أو نيتك فيه (اختياري)");
        layout.addView(etMeaning);

        builder.setView(layout);

        builder.setPositiveButton("إضافة وتفعيل", (d, which) -> {
            String text = etText.getText().toString().trim();
            String meaning = etMeaning.getText().toString().trim();
            if (!text.isEmpty()) {
                StorageManager.getInstance(context).addCustomDhikr(text, meaning.isEmpty() ? "ذكر وتضرع شخصي" : meaning);
                Toast.makeText(context, "تمت إضافة الذكر وتفعيله في واحتك ✨", Toast.LENGTH_SHORT).show();
                if (listener != null) {
                    AppState state = StorageManager.getInstance(context).getState();
                    listener.onFormulaSelected(new FormulaItem(state.activeDhikrId, "ذكري الخاص", text, meaning, 0));
                }
                parentDialog.dismiss();
            }
        });
        builder.setNegativeButton("إلغاء", null);
        builder.show();
    }

    private static String formatArabic(long num) {
        String s = String.valueOf(num);
        StringBuilder sb = new StringBuilder();
        for (char c : s.toCharArray()) {
            if (c >= '0' && c <= '9') {
                sb.append((char) (c - '0' + '٠'));
            } else {
                sb.append(c);
            }
        }
        return sb.toString();
    }
}
