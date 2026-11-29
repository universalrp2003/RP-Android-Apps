package com.universalrp.tamilkeyboard;

import android.content.res.ColorStateList;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.TextView;

/** Gentle, high-contrast colours while retaining native scalable controls. */
final class ScreenStyle {
    static void apply(View view) {
        if (view instanceof Button) {
            Button button = (Button)view;
            button.setAllCaps(false);
            button.setTextColor(0xff15384a);
            button.setBackgroundTintList(ColorStateList.valueOf(0xffcbeee4));
        } else if (view instanceof TextView) {
            ((TextView)view).setTextColor(0xff23364d);
        }
        if (view instanceof ViewGroup) {
            ViewGroup group = (ViewGroup)view;
            for (int i = 0; i < group.getChildCount(); i++) apply(group.getChildAt(i));
        }
    }
    private ScreenStyle() { }
}
