package com.midrar.app.ui;

import android.app.Dialog;
import android.content.Context;
import android.graphics.Color;
import android.graphics.drawable.ColorDrawable;
import android.os.Bundle;
import android.view.Window;
import android.widget.Button;
import androidx.annotation.NonNull;
import com.midrar.app.R;

public class DedicationDialog extends Dialog {

    public interface OnDedicationDismissedListener {
        void onDismissed();
    }

    private final OnDedicationDismissedListener listener;

    public DedicationDialog(@NonNull Context context, OnDedicationDismissedListener listener) {
        super(context);
        this.listener = listener;
    }

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        requestWindowFeature(Window.FEATURE_NO_TITLE);
        setContentView(R.layout.dialog_dedication);

        if (getWindow() != null) {
            getWindow().setBackgroundDrawable(new ColorDrawable(Color.TRANSPARENT));
        }

        Button btnAmen = findViewById(R.id.btn_dedication_amen);
        btnAmen.setOnClickListener(v -> {
            dismiss();
            if (listener != null) {
                listener.onDismissed();
            }
        });
    }
}
