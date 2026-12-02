/*
 * Copyright (C) Eltex ltd 2019 <eltex@eltex-co.ru>
 * FocusAwareCoordinator.kt is part of NewPipe.
 *
 * NewPipe is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 *
 * NewPipe is distributed in the hope that it will be useful,
 * but WITHOUT ANY WARRANTY; without even the implied warranty of
 * MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE.  See the
 * GNU General Public License for more details.
 *
 * You should have received a copy of the GNU General Public License
 * along with NewPipe.  If not, see <http://www.gnu.org/licenses/>.
 */
package org.cleanpipe.app.views

import android.content.Context
import android.graphics.Rect
import android.util.AttributeSet
import android.view.View
import android.view.ViewGroup
import android.view.WindowInsets
import androidx.coordinatorlayout.widget.CoordinatorLayout
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat

class FocusAwareCoordinator @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
    defStyleAttr: Int = 0
) : CoordinatorLayout(context, attrs, defStyleAttr) {
    private val childFocus = Rect()
    private var scrollListener: ScrollListener? = null

    /**
     * Told how far the content under this layout scrolls vertically, whichever kind of scrolling
     * view (a RecyclerView or a Compose list) it is.
     */
    interface ScrollListener {
        /** @param dy how far the finger moved; positive while the user scrolls on to later items */
        fun onScrolled(dy: Int)

        /** The scroll or fling ended. */
        fun onScrollEnded()
    }

    fun setScrollListener(listener: ScrollListener?) {
        this.scrollListener = listener
    }

    override fun onStartNestedScroll(
        child: View,
        target: View,
        axes: Int,
        type: Int
    ): Boolean {
        val handled = super.onStartNestedScroll(child, target, axes, type)
        return handled || (axes and ViewCompat.SCROLL_AXIS_VERTICAL) != 0
    }

    override fun onNestedPreScroll(
        target: View,
        dx: Int,
        dy: Int,
        consumed: IntArray,
        type: Int
    ) {
        super.onNestedPreScroll(target, dx, dy, consumed, type)
        // The finger's movement, whether or not the content can still scroll: pulling down on a
        // list that is already at its top must still bring hidden bars back.
        if (dy != 0) {
            scrollListener?.onScrolled(dy)
        }
    }

    override fun onStopNestedScroll(target: View, type: Int) {
        super.onStopNestedScroll(target, type)
        scrollListener?.onScrollEnded()
    }

    override fun requestChildFocus(child: View, focused: View) {
        super.requestChildFocus(child, focused)

        if (!isInTouchMode) {
            if (focused.height >= height) {
                focused.getFocusedRect(childFocus)
                (child as ViewGroup).offsetDescendantRectToMyCoords(focused, childFocus)
            } else {
                focused.getHitRect(childFocus)
                (child as ViewGroup).offsetDescendantRectToMyCoords(
                    focused.parent as View,
                    childFocus
                )
            }

            requestChildRectangleOnScreen(child, childFocus, false)
        }
    }

    /**
     * Applies window insets to all children, not just for the first who consume the insets.
     * Makes possible for multiple fragments to co-exist.
     */
    override fun dispatchApplyWindowInsets(insets: WindowInsets): WindowInsets {
        var consumed = false
        for (i in 0 until childCount) {
            val child = getChildAt(i)
            val res = child.dispatchApplyWindowInsets(insets)
            if (res.isConsumed) {
                consumed = true
            }
        }

        return if (consumed) WindowInsetsCompat.CONSUMED.toWindowInsets()!! else insets
    }
}
