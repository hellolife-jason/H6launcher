package com.example.h6launcher;

import android.content.Context;
import android.graphics.Outline;
import android.util.AttributeSet;
import android.util.TypedValue;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewOutlineProvider;
import android.widget.FrameLayout;

public class SplitScreenLayout extends FrameLayout {
    private Context context;
    private SplitWindowView leftWindow;
    private SplitWindowView rightWindow;
    private View divider;
    private float ratio = 0.5f;
    private int marginPx;
    private int dividerWidthPx;
    private int cornerRadiusPx;
    private boolean isDragging = false;
    private float dragStartX;
    private float dragStartRatio;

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
        marginPx = dpToPx(10);
        dividerWidthPx = dpToPx(8);
        cornerRadiusPx = dpToPx(10);

        leftWindow = new SplitWindowView(context);
        rightWindow = new SplitWindowView(context);

        applyRoundedCorners(leftWindow);
        applyRoundedCorners(rightWindow);

        divider = new View(context);
        divider.setBackgroundColor(0xFFE94560);

        divider.setOnTouchListener((v, event) -> {
            switch (event.getAction()) {
                case MotionEvent.ACTION_DOWN:
                    isDragging = true;
                    dragStartX = event.getRawX();
                    dragStartRatio = ratio;
                    getParent().requestDisallowInterceptTouchEvent(true);
                    return true;
                case MotionEvent.ACTION_MOVE:
                    if (isDragging) {
                        float deltaX = event.getRawX() - dragStartX;
                        int availableWidth = getWidth() - marginPx * 2 - dividerWidthPx;
                        if (availableWidth > 0) {
                            float deltaRatio = deltaX / availableWidth;
                            float newRatio = dragStartRatio + deltaRatio;
                            ratio = Math.max(0.2f, Math.min(0.8f, newRatio));
                            requestLayout();
                        }
                    }
                    return true;
                case MotionEvent.ACTION_UP:
                case MotionEvent.ACTION_CANCEL:
                    isDragging = false;
                    getParent().requestDisallowInterceptTouchEvent(false);
                    return true;
            }
            return false;
        });

        addView(leftWindow);
        addView(rightWindow);
        addView(divider);
    }

    private void applyRoundedCorners(View view) {
        view.setOutlineProvider(new ViewOutlineProvider() {
            @Override
            public void getOutline(View view, Outline outline) {
                outline.setRoundRect(0, 0, view.getWidth(), view.getHeight(), cornerRadiusPx);
            }
        });
        view.setClipToOutline(true);
    }

    @Override
    protected void onLayout(boolean changed, int left, int top, int right, int bottom) {
        int totalWidth = right - left;
        int totalHeight = bottom - top;

        int availableWidth = totalWidth - marginPx * 2 - dividerWidthPx;
        int leftWindowWidth = (int) (availableWidth * ratio);
        int rightWindowWidth = availableWidth - leftWindowWidth;

        // Left window: left margin, top margin, bottom margin
        int leftWinLeft = marginPx;
        int leftWinTop = marginPx;
        int leftWinRight = leftWinLeft + leftWindowWidth;
        int leftWinBottom = totalHeight - marginPx;
        leftWindow.layout(leftWinLeft, leftWinTop, leftWinRight, leftWinBottom);

        // Divider
        int dividerLeft = leftWinRight;
        int dividerTop = marginPx;
        int dividerRight = dividerLeft + dividerWidthPx;
        int dividerBottom = totalHeight - marginPx;
        divider.layout(dividerLeft, dividerTop, dividerRight, dividerBottom);

        // Right window: right margin, top margin, bottom margin
        int rightWinLeft = dividerRight;
        int rightWinTop = marginPx;
        int rightWinRight = totalWidth - marginPx;
        int rightWinBottom = totalHeight - marginPx;
        rightWindow.layout(rightWinLeft, rightWinTop, rightWinRight, rightWinBottom);
    }

    public float getRatio() {
        return ratio;
    }

    public void setRatio(float ratio) {
        this.ratio = Math.max(0.2f, Math.min(0.8f, ratio));
        requestLayout();
    }

    private int dpToPx(int dp) {
        return (int) TypedValue.applyDimension(
                TypedValue.COMPLEX_UNIT_DIP, dp,
                context.getResources().getDisplayMetrics());
    }
}