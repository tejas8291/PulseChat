package com.example.pulsechat;

import android.app.Activity;
import android.view.View;
import android.view.WindowInsets;

class UiInsets {
    static void apply(Activity activity) {
        View root = activity.findViewById(R.id.rootContainer);
        if (root == null) {
            return;
        }

        int start = root.getPaddingStart();
        int top = root.getPaddingTop();
        int end = root.getPaddingEnd();
        int bottom = root.getPaddingBottom();

        root.setOnApplyWindowInsetsListener((view, insets) -> {
            view.setPadding(
                    start,
                    top + insets.getSystemWindowInsetTop(),
                    end,
                    bottom + insets.getSystemWindowInsetBottom());
            return insets;
        });
        root.requestApplyInsets();
    }
}
