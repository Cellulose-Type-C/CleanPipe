package org.schabi.newpipe.views;

import android.annotation.SuppressLint;
import android.content.Context;
import android.util.AttributeSet;
import android.view.MotionEvent;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.viewpager.widget.ViewPager;

/**
 * A {@link ViewPager} that only changes pages programmatically. Used by the video detail panel,
 * where each page (comments, up next, description) is opened from its own card, so swiping
 * sideways must not switch between them.
 */
public class NonSwipeableViewPager extends ViewPager {
    public NonSwipeableViewPager(@NonNull final Context context) {
        super(context);
    }

    public NonSwipeableViewPager(@NonNull final Context context,
                                 @Nullable final AttributeSet attrs) {
        super(context, attrs);
    }

    @Override
    public boolean onInterceptTouchEvent(final MotionEvent ev) {
        return false;
    }

    @SuppressLint("ClickableViewAccessibility")
    @Override
    public boolean onTouchEvent(final MotionEvent ev) {
        return false;
    }
}
