package org.schabi.newpipe.views;

import android.content.Context;
import android.util.AttributeSet;
import android.view.View;
import android.widget.LinearLayout;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.core.view.NestedScrollingParent3;
import androidx.core.view.ViewCompat;

/**
 * A {@link LinearLayout} that keeps the nested scrolling of its lists to itself. The video detail
 * panel uses it: it lies over the page in the same CoordinatorLayout, and without it scrolling or
 * flinging the comments or the description would also scroll the player and the card below.
 */
public class NestedScrollContainer extends LinearLayout implements NestedScrollingParent3 {
    public NestedScrollContainer(@NonNull final Context context) {
        super(context);
    }

    public NestedScrollContainer(@NonNull final Context context,
                                 @Nullable final AttributeSet attrs) {
        super(context, attrs);
    }

    public NestedScrollContainer(@NonNull final Context context,
                                 @Nullable final AttributeSet attrs,
                                 final int defStyleAttr) {
        super(context, attrs, defStyleAttr);
    }

    @Override
    public boolean onStartNestedScroll(@NonNull final View child, @NonNull final View target,
                                       final int axes, final int type) {
        // accept every vertical nested scroll, touch and fling, so it stops here
        return (axes & ViewCompat.SCROLL_AXIS_VERTICAL) != 0;
    }

    @Override
    public boolean onStartNestedScroll(@NonNull final View child, @NonNull final View target,
                                       final int axes) {
        return onStartNestedScroll(child, target, axes, ViewCompat.TYPE_TOUCH);
    }

    @Override
    public void onNestedScrollAccepted(@NonNull final View child, @NonNull final View target,
                                       final int axes, final int type) {
    }

    @Override
    public void onStopNestedScroll(@NonNull final View target, final int type) {
    }

    @Override
    public void onNestedScroll(@NonNull final View target, final int dxConsumed,
                               final int dyConsumed, final int dxUnconsumed,
                               final int dyUnconsumed, final int type,
                               @NonNull final int[] consumed) {
    }

    @Override
    public void onNestedScroll(@NonNull final View target, final int dxConsumed,
                               final int dyConsumed, final int dxUnconsumed,
                               final int dyUnconsumed, final int type) {
    }

    @Override
    public void onNestedPreScroll(@NonNull final View target, final int dx, final int dy,
                                  @NonNull final int[] consumed, final int type) {
    }

    @Override
    public boolean onNestedPreFling(@NonNull final View target, final float velocityX,
                                    final float velocityY) {
        return false;
    }

    @Override
    public boolean onNestedFling(@NonNull final View target, final float velocityX,
                                 final float velocityY, final boolean consumed) {
        return false;
    }
}
