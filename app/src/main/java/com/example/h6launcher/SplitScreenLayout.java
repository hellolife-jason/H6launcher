package com.example.h6launcher;

import android.content.Context;
import android.graphics.Outline;
import android.graphics.Rect;
import android.os.Handler;
import android.os.Looper;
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
    private int dividerHeightPx;
    private int dividerSpacingPx;
    private int cornerRadiusPx;
    private boolean isDragging = false;
    private float dragStartX;
    private float dragStartRatio;
    private OnRatioChangeListener ratioChangeListener;
    private Handler handler = new Handler(Looper.getMainLooper());

    public interface OnRatioChangeListener {
        void onRatioChanged(float ratio);
    }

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
        dividerWidthPx = dpToPx(3);
        dividerHeightPx = dpToPx(30);
        dividerSpacingPx = dpToPx(5);
        cornerRadiusPx = dpToPx(10);

        leftWindow = new SplitWindowView(context);
        rightWindow = new SplitWindowView(context);

        applyRoundedCorners(leftWindow);
        applyRoundedCorners(rightWindow);

        divider = new View(context);
        divider.setBackgroundColor(0xFFFFFFFF);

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

        int gapPx = dividerSpacingPx * 2 + dividerWidthPx;
        int availableWidth = totalWidth - marginPx * 2 - gapPx;
        int leftWindowWidth = (int) (availableWidth * ratio);
        int rightWindowWidth = availableWidth - leftWindowWidth;

        // Left window
        int leftWinLeft = marginPx;
        int leftWinTop = marginPx;
        int leftWinRight = leftWinLeft + leftWindowWidth;
        int leftWinBottom = totalHeight - marginPx;
        leftWindow.layout(leftWinLeft, leftWinTop, leftWinRight, leftWinBottom);

        // Divider: 3dp wide, 30dp tall, centered vertically, 5dp spacing from each window
        int dividerLeft = leftWinRight + dividerSpacingPx;
        int dividerTop = (totalHeight - dividerHeightPx) / 2;
        int dividerRight = dividerLeft + dividerWidthPx;
        int dividerBottom = dividerTop + dividerHeightPx;
        divider.layout(dividerLeft, dividerTop, dividerRight, dividerBottom);

        // Right window
        int rightWinLeft = dividerRight + dividerSpacingPx;
        int rightWinTop = marginPx;
        int rightWinRight = totalWidth - marginPx;
        int rightWinBottom = totalHeight - marginPx;
        rightWindow.layout(rightWinLeft, rightWinTop, rightWinRight, rightWinBottom);
    }

    @Override
    public boolean onTouchEvent(MotionEvent event) {
        if (getVisibility() != VISIBLE) {
            return super.onTouchEvent(event);
        }

        float x = event.getX();
        int leftWinRight = leftWindow.getRight();
        int rightWinLeft = rightWindow.getLeft();

        switch (event.getAction()) {
            case MotionEvent.ACTION_DOWN:
                if (x >= leftWinRight && x <= rightWinLeft) {
                    isDragging = true;
                    dragStartX = event.getRawX();
                    dragStartRatio = ratio;
                    getParent().requestDisallowInterceptTouchEvent(true);
                    return true;
                }
                break;
            case MotionEvent.ACTION_MOVE:
                if (isDragging) {
                    float deltaX = event.getRawX() - dragStartX;
                    int gapPx = dividerSpacingPx * 2 + dividerWidthPx;
                    int availableWidth = getWidth() - marginPx * 2 - gapPx;
                    if (availableWidth > 0) {
                        float deltaRatio = deltaX / availableWidth;
                        float newRatio = dragStartRatio + deltaRatio;
                        ratio = Math.max(0.2f, Math.min(0.8f, newRatio));
                        requestLayout();
                    }
                    return true;
                }
                break;
            case MotionEvent.ACTION_UP:
            case MotionEvent.ACTION_CANCEL:
                if (isDragging) {
                    isDragging = false;
                    getParent().requestDisallowInterceptTouchEvent(false);
                    notifyRatioChanged();
                    return true;
                }
                break;
        }

        return super.onTouchEvent(event);
    }

    public float getRatio() {
        return ratio;
    }

    public void setRatio(float ratio) {
        this.ratio = Math.max(0.2f, Math.min(0.8f, ratio));
        requestLayout();
    }

    public void setOnRatioChangeListener(OnRatioChangeListener listener) {
        this.ratioChangeListener = listener;
    }

    private void notifyRatioChanged() {
        if (ratioChangeListener != null) {
            handler.postDelayed(() -> {
                if (ratioChangeListener != null) {
                    ratioChangeListener.onRatioChanged(ratio);
                }
            }, 300);
        }
    }

    public Rect getLeftWindowBounds() {
        int[] location = new int[2];
        leftWindow.getLocationOnScreen(location);
        return new Rect(location[0], location[1],
                location[0] + leftWindow.getWidth(),
                location[1] + leftWindow.getHeight());
    }

    public Rect getRightWindowBounds() {
        int[] location = new int[2];
        rightWindow.getLocationOnScreen(location);
        return new Rect(location[0], location[1],
                location[0] + rightWindow.getWidth(),
                location[1] + rightWindow.getHeight());
    }

    /**
     * Safe bounds for launching freeform windows: shrink the inner edge
     * to leave a clear gap for the divider, preventing window decorations
     * from overlapping the divider touch area.
     */
    public Rect getLeftWindowSafeBounds() {
        Rect bounds = getLeftWindowBounds();
        int shrink = dpToPx(8); // shrink right edge to clear divider gap
        bounds.right -= shrink;
        return bounds;
    }

    public Rect getRightWindowSafeBounds() {
        Rect bounds = getRightWindowBounds();
        int shrink = dpToPx(8); // shrink left edge to clear divider gap
        bounds.left += shrink;
        return bounds;
    }

    private int dpToPx(int dp) {
        return (int) TypedValue.applyDimension(
                TypedValue.COMPLEX_UNIT_DIP, dp,
                context.getResources().getDisplayMetrics());
    }

    public int getGapPx() {
        return dividerSpacingPx * 2 + dividerWidthPx;
    }

    public int getMarginPx() {
        return marginPx;
    }

    /**
     * Get the divider area in screen coordinates, expanded for easier touch.
     */
    public Rect getDividerScreenRect() {
        int[] location = new int[2];
        divider.getLocationOnScreen(location);
        int touchPadding = dpToPx(20); // extra touch area on each side
        return new Rect(
                location[0] - touchPadding,
                location[1] - dividerHeightPx / 2, // expand to full height for easier drag
                location[0] + divider.getWidth() + touchPadding,
                location[1] + divider.getHeight() + dividerHeightPx / 2
        );
    }
}