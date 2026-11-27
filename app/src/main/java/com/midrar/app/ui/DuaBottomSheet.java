package com.midrar.app.ui;

import android.content.Context;
import android.graphics.Color;
import android.view.LayoutInflater;
import android.view.View;
import android.widget.ArrayAdapter;
import android.widget.Button;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.Spinner;
import android.widget.TextView;
import com.google.android.material.bottomsheet.BottomSheetDialog;
import com.midrar.app.R;
import com.midrar.app.data.AppState;
import com.midrar.app.data.DuaItem;
import com.midrar.app.data.StorageManager;

public class DuaBottomSheet {

    public interface OnDuaChangedListener {
        void onDuaChanged();
    }

    public static void show(Context context, OnDuaChangedListener listener) {
        BottomSheetDialog dialog = new BottomSheetDialog(context);
        View view = LayoutInflater.from(context).inflate(R.layout.dialog_dua_sheet, null);
        dialog.setContentView(view);

        StorageManager sm = StorageManager.getInstance(context);
        AppState state = sm.getState();

        EditText etNewDua = view.findViewById(R.id.et_new_dua);
        Spinner spCategory = view.findViewById(R.id.sp_dua_category);
        Button btnAdd = view.findViewById(R.id.btn_add_dua);
        LinearLayout container = view.findViewById(R.id.ll_duas_list_container);

        String[] categories = {"رزق", "شفاء", "تيسير", "للوالدين", "عام"};
        ArrayAdapter<String> adapter = new ArrayAdapter<>(context, android.R.layout.simple_spinner_dropdown_item, categories);
        spCategory.setAdapter(adapter);

        Runnable refreshList = () -> {
            container.removeAllViews();
            if (state.duas.isEmpty()) {
                TextView emptyTv = new TextView(context);
                emptyTv.setText("لا توجد دعوات مسجلة بعد؛ أضف دعوتك الأولى لتثبيتها في جلستك 🤲");
                emptyTv.setTextColor(Color.parseColor("#94A3B8"));
                emptyTv.setTextSize(12);
                emptyTv.setPadding(8, 16, 8, 16);
                container.addView(emptyTv);
                return;
            }

            for (DuaItem item : state.duas) {
                LinearLayout itemLayout = new LinearLayout(context);
                itemLayout.setOrientation(LinearLayout.VERTICAL);
                itemLayout.setBackgroundResource(item.isPinned ? R.drawable.bg_pill_emerald : R.drawable.bg_card_rounded);
                itemLayout.setPadding(16, 12, 16, 12);

                LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                        LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
                lp.setMargins(0, 8, 0, 8);
                itemLayout.setLayoutParams(lp);

                TextView tvText = new TextView(context);
                tvText.setText(item.text);
                tvText.setTextColor(Color.WHITE);
                tvText.setTextSize(14);
                tvText.setTypeface(null, android.graphics.Typeface.BOLD);
                itemLayout.addView(tvText);

                LinearLayout actionRow = new LinearLayout(context);
                actionRow.setOrientation(LinearLayout.HORIZONTAL);
                actionRow.setPadding(0, 6, 0, 0);

                TextView tvCat = new TextView(context);
                tvCat.setText("🏷️ " + item.category + (item.isPinned ? " (مثبتة حالياً)" : ""));
                tvCat.setTextColor(Color.parseColor("#34D399"));
                tvCat.setTextSize(11);
                actionRow.addView(tvCat);

                View spacer = new View(context);
                LinearLayout.LayoutParams spLp = new LinearLayout.LayoutParams(0, 1, 1.0f);
                actionRow.addView(spacer, spLp);

                TextView tvDelete = new TextView(context);
                tvDelete.setText("حذف");
                tvDelete.setTextColor(Color.parseColor("#EF4444"));
                tvDelete.setTextSize(11);
                tvDelete.setPadding(8, 0, 8, 0);
                tvDelete.setOnClickListener(v -> {
                    sm.deleteDua(item.id);
                    if (listener != null) listener.onDuaChanged();
                    dialog.dismiss();
                });
                actionRow.addView(tvDelete);

                itemLayout.addView(actionRow);

                itemLayout.setOnClickListener(v -> {
                    sm.togglePinDua(item.id);
                    if (listener != null) listener.onDuaChanged();
                    dialog.dismiss();
                });

                container.addView(itemLayout);
            }
        };

        btnAdd.setOnClickListener(v -> {
            String text = etNewDua.getText().toString().trim();
            if (!text.isEmpty()) {
                String cat = (String) spCategory.getSelectedItem();
                sm.addDua(text, cat);
                etNewDua.setText("");
                refreshList.run();
                if (listener != null) listener.onDuaChanged();
            }
        });

        refreshList.run();
        dialog.show();
    }
}
