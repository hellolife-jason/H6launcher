package com.example.h6launcher;

import android.content.Context;
import android.util.AttributeSet;
import android.util.TypedValue;
import android.view.View;
import android.widget.LinearLayout;

public class SplitScreenLayout extends LinearLayout {
    private Context context;
    private SplitWindowView leftWindow;
    private SplitWindowView rightWindow;
    private DividerView divider;
    private float leftRatio = 0.5f;
    private int totalWidth;

    public SplitScreenLayout(Context context) {
        super(context);
        this.context = context;
        init();
    }

    public SplitScreenLayout(Context context, AttributeSet attrs) {
        super(context, attrs);
        this.context = context;
        init();
    }

    public SplitScreenLayout(Context context, AttributeSet attrs, int defStyleAttr) {
        super(context, attrs, defStyleAttr);
        this.context = context;
        init();
    }

    private void init() {
        setOrientation(HORIZONTAL);
        int padding = dpToPx(10);
        setPadding(padding, padding, padding, padding);
        setClipToPadding(false);

        leftWindow = new SplitWindowView(context);
        leftWindow.setWindowIndex(0);

        divider = new DividerView(context);
        divider.setOnDragListener(this::handleDrag);

        rightWindow = new SplitWindowView(context);
        rightWindow.setWindowIndex(1);

        LayoutParams leftParams = new LayoutParams(0, LayoutParams.MATCH_PARENT, leftRatio);
        LayoutParams rightParams = new LayoutParams(0, LayoutParams.MATCH_PARENT, 1 - leftRatio);

        addView(leftWindow, leftParams);
        addView(divider);
        addView(rightWindow, rightParams);
    }

    @Override
    protected void onMeasure(int widthMeasureSpec, int heightMeasureSpec) {
        super.onMeasure(widthMeasureSpec, heightMeasureSpec);
        totalWidth = MeasureSpec.getSize(widthMeasureSpec);
    }

    private void handleDrag(float rawX) {
        int[] location = new int[2];
        getLocationOnScreen(location);
        int padding = dpToPx(10);
        float relativeX = rawX - location[0] - padding;

        float newRatio = relativeX / (totalWidth - padding * 2);

        float minRatio = 0.15f;
        float maxRatio = 0.85f;
        leftRatio = Math.max(minRatio, Math.min(maxRatio, newRatio));

        updateWeights();
    }

    private void updateWeights() {
        LayoutParams leftParams = (LayoutParams) leftWindow.getLayoutParams();
        LayoutParams rightParams = (LayoutParams) rightWindow.getLayoutParams();

        leftParams.weight = leftRatio;
        rightParams.weight = 1 - leftRatio;

        leftWindow.setLayoutParams(leftParams);
        rightWindow.setLayoutParams(rightParams);
    }

    public float getLeftRatio() {
        return leftRatio;
    }

    public void setLeftRatio(float ratio) {
        this.leftRatio = Math.max(0.15f, Math.min(0.85f, ratio));
        updateWeights();
    }

    private int dpToPx(int dp) {
        return (int) TypedValue.applyDimension(
            TypedValue.COMPLEX_UNIT_DIP, dp,
            getResources().getDisplayMetrics()
        );
    }
}