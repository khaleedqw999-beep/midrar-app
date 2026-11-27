package com.midrar.app.ui;

import android.content.Context;
import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.widget.Button;
import android.widget.TextView;
import androidx.annotation.NonNull;
import com.google.android.material.bottomsheet.BottomSheetDialog;
import com.midrar.app.R;
import com.midrar.app.data.AppState;
import com.midrar.app.data.DhikrItem;
import com.midrar.app.data.DhikrLibrary;
import com.midrar.app.data.StorageManager;

public class DhikrVirtueBottomSheet extends BottomSheetDialog {

    private final Context context;
    private final DhikrItem dhikr;

    public static void show(Context context, String dhikrId) {
        AppState state = StorageManager.getInstance(context).getState();
        DhikrItem item = DhikrLibrary.getDhikrById(dhikrId, state.customDhikrs);
        new DhikrVirtueBottomSheet(context, item).show();
    }

    public DhikrVirtueBottomSheet(@NonNull Context context, DhikrItem dhikr) {
        super(context, R.style.Theme_Midrar);
        this.context = context;
        this.dhikr = dhikr;
    }

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        View view = LayoutInflater.from(context).inflate(R.layout.dialog_dhikr_virtue, null);
        setContentView(view);

        TextView tvCategory = view.findViewById(R.id.tv_virtue_category);
        TextView tvDhikrText = view.findViewById(R.id.tv_virtue_dhikr_text);
        TextView tvQuote = view.findViewById(R.id.tv_virtue_quote);
        TextView tvSource = view.findViewById(R.id.tv_virtue_source);
        TextView tvMeaning = view.findViewById(R.id.tv_virtue_meaning);
        TextView tvStats = view.findViewById(R.id.tv_virtue_stats_count);
        Button btnDone = view.findViewById(R.id.btn_virtue_done);

        tvCategory.setText(dhikr.category);
        tvDhikrText.setText(dhikr.arabicText);
        tvQuote.setText(dhikr.virtueTwoLines);
        tvSource.setText("المصدر: " + dhikr.source);
        tvMeaning.setText(dhikr.meaning);

        AppState state = StorageManager.getInstance(context).getState();
        long count = state.dhikrLifetimeCounts.containsKey(dhikr.id) ? state.dhikrLifetimeCounts.get(dhikr.id) : 0L;
        tvStats.setText("ذكرك الإجمالي بهذه الصيغة: " + formatArabic(count) + " مرة ✨");

        btnDone.setOnClickListener(v -> dismiss());
    }

    private String formatArabic(long num) {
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
