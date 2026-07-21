package com.example.h6launcher;

import android.content.Context;
import android.util.AttributeSet;
import android.view.View;
import android.widget.LinearLayout;

public class SplitScreenLayout extends LinearLayout {
    private Context context;
    private SplitWindowView[] windows;
    private DividerView[] dividers;
    private int splitMode = 2;
    private float[] ratios = {0.5f, 0.5f};
    private OnWindowClickListener windowClickListener;
    private int draggingDividerIndex = -1;
    private float[] dragStartRatios;
    private int dividerWidth;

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
        dividerWidth = (int) (getResources().getDisplayMetrics().density * 8);
    }

    public void setSplitMode(int mode) {
        if (mode < 2 || mode > 3) {
            mode = 2;
        }
        this.splitMode = mode;
        ratios = new float[mode];
        float equalRatio = 1f / mode;
        for (int i = 0; i < mode; i++) {
            ratios[i] = equalRatio;
        }
        rebuildLayout();
    }

    public int getSplitMode() {
        return splitMode;
    }

    public void setRatios(float[] ratios) {
        if (ratios == null || ratios.length != splitMode) return;
        float sum = 0;
        for (float r : ratios) sum += r;
        if (sum <= 0) return;
        this.ratios = new float[splitMode];
        for (int i = 0; i < splitMode; i++) {
            this.ratios[i] = ratios[i] / sum;
        }
        updateRatios();
    }

    public float[] getRatios() {
        return ratios.clone();
    }

    private void rebuildLayout() {
        removeAllViews();
        windows = new SplitWindowView[splitMode];
        dividers = new DividerView[splitMode - 1];

        for (int i = 0; i < splitMode; i++) {
            windows[i] = new SplitWindowView(context);
            windows[i].setWindowIndex(i);
            windows[i].setOnWindowClickListener(index -> {
                if (windowClickListener != null) {
                    windowClickListener.onWindowClick(index);
                }
            });

            LinearLayout.LayoutParams windowParams = new LinearLayout.LayoutParams(
                0, LayoutParams.MATCH_PARENT, ratios[i]
            );
            addView(windows[i], windowParams);

            if (i < splitMode - 1) {
                dividers[i] = new DividerView(context);
                final int index = i;
                dividers[i].setOnDragListener(new DividerView.OnDragListener() {
                    @Override
                    public void onDragStart(DividerView divider) {
                        draggingDividerIndex = index;
                        dragStartRatios = SplitScreenLayout.this.ratios.clone();
                    }

                    @Override
                    public void onDrag(DividerView divider, float rawX) {
                        handleDrag(rawX);
                    }

                    @Override
                    public void onDragEnd(DividerView divider) {
                        draggingDividerIndex = -1;
                        dragStartRatios = null;
                    }
                });

                LinearLayout.LayoutParams dividerParams = new LinearLayout.LayoutParams(
                    dividerWidth, LayoutParams.MATCH_PARENT
                );
                addView(dividers[i], dividerParams);
            }
        }
    }

    private void updateRatios() {
        if (windows == null) return;
        for (int i = 0; i < splitMode; i++) {
            View child = getChildAt(i * 2);
            if (child != null) {
                LinearLayout.LayoutParams params = (LinearLayout.LayoutParams) child.getLayoutParams();
                params.weight = ratios[i];
                child.setLayoutParams(params);
            }
        }
        requestLayout();
    }

    public void setWindowConfig(int index, WindowConfig config) {
        if (windows != null && index >= 0 && index < windows.length) {
            windows[index].setWindowConfig(config);
        }
    }

    public WindowConfig getWindowConfig(int index) {
        if (windows != null && index >= 0 && index < windows.length) {
            return windows[index].getWindowConfig();
        }
        return null;
    }

    public View getWindowView(int index) {
        if (windows != null && index >= 0 && index < windows.length) {
            return windows[index];
        }
        return null;
    }

    private void handleDrag(float rawX) {
        if (draggingDividerIndex < 0 || dragStartRatios == null) return;

        int[] location = new int[2];
        getLocationOnScreen(location);
        float relativeX = rawX - location[0];

        int n = splitMode;
        float totalDividerWidth = (n - 1) * dividerWidth;
        float availableWidth = getWidth() - totalDividerWidth;
        if (availableWidth <= 0) return;

        float leftWindowsWidth = relativeX - draggingDividerIndex * dividerWidth - dividerWidth / 2f;
        float leftPortion = leftWindowsWidth / availableWidth;

        float minRatio = 0.15f;
        float leftMin = minRatio * (draggingDividerIndex + 1);
        float rightMin = minRatio * (n - draggingDividerIndex - 1);
        leftPortion = Math.max(leftMin, Math.min(1 - rightMin, leftPortion));

        float rightPortion = 1 - leftPortion;

        float leftSum = 0;
        for (int i = 0; i <= draggingDividerIndex; i++) {
            leftSum += dragStartRatios[i];
        }
        float rightSum = 1 - leftSum;

        for (int i = 0; i <= draggingDividerIndex; i++) {
            ratios[i] = leftSum > 0 ? (dragStartRatios[i] / leftSum) * leftPortion : leftPortion / (draggingDividerIndex + 1);
        }
        for (int i = draggingDividerIndex + 1; i < n; i++) {
            ratios[i] = rightSum > 0 ? (dragStartRatios[i] / rightSum) * rightPortion : rightPortion / (n - draggingDividerIndex - 1);
        }

        updateRatios();
    }

    public void setOnWindowClickListener(OnWindowClickListener listener) {
        this.windowClickListener = listener;
    }

    public interface OnWindowClickListener {
        void onWindowClick(int windowIndex);
    }
}
