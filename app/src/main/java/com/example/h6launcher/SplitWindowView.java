package com.example.h6launcher;

import android.content.Context;
import android.graphics.drawable.GradientDrawable;
import android.util.AttributeSet;
import android.widget.FrameLayout;

public class SplitWindowView extends FrameLayout {

    public SplitWindowView(Context context) {
        super(context);
        init();
    }

    public SplitWindowView(Context context, AttributeSet attrs) {
        super(context, attrs);
        init();
    }

    public SplitWindowView(Context context, AttributeSet attrs, int defStyleAttr) {
        super(context, attrs, defStyleAttr);
        init();
    }

    private void init() {
        GradientDrawable bg = new GradientDrawable();
        bg.setColor(getResources().getColor(R.color.colorSurfaceLight));
        bg.setCornerRadius(dpToPx(10));
        setBackground(bg);
    }

    private int dpToPx(int dp) {
        float density = getContext().getResources().getDisplayMetrics().density;
        return (int) (dp * density + 0.5f);
    }
}