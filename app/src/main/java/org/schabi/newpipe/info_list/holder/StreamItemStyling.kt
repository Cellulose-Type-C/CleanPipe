package org.schabi.newpipe.info_list.holder

import android.content.res.ColorStateList
import android.view.View
import android.widget.ImageView
import android.widget.TextView
import androidx.annotation.ColorRes
import androidx.core.content.ContextCompat
import org.schabi.newpipe.R
import org.schabi.newpipe.extractor.Image
import org.schabi.newpipe.util.image.CoilHelper

/**
 * Shared styling for the stream item layouts (list, grid, mini and the YouTube-style card), so
 * the info list holders, local list holders and the subscription feed all render them the same.
 */
object StreamItemStyling {
    private const val META_SEPARATOR = " · "

    /**
     * Colours the duration badge while keeping its rounded shape. Setting a plain background
     * colour would replace the rounded badge drawable with a square.
     */
    @JvmStatic
    fun setDurationBadgeColor(durationView: TextView, @ColorRes colorRes: Int) {
        durationView.setBackgroundResource(R.drawable.stream_duration_badge)
        durationView.backgroundTintList = ColorStateList.valueOf(
            ContextCompat.getColor(durationView.context, colorRes)
        )
    }

    /**
     * The card layout shows the uploader and the details on one line ("Channel · 1M views · 2 days
     * ago"). Call this after both texts are set; it is a no-op for the other layouts.
     */
    @JvmStatic
    fun joinCardMetaLine(uploaderView: TextView?, detailsView: TextView?) {
        if (uploaderView == null || detailsView == null ||
            (detailsView.parent as? View)?.id != R.id.itemMetaRow
        ) {
            return
        }
        val details = detailsView.text?.toString().orEmpty()
        if (details.isNotBlank() && !uploaderView.text.isNullOrBlank() &&
            !details.startsWith(META_SEPARATOR)
        ) {
            detailsView.text = META_SEPARATOR + details
        }
    }

    /** Shows the uploader's avatar in the card layout, or hides the avatar slot when there is none. */
    @JvmStatic
    fun bindUploaderAvatar(itemView: View, avatars: List<Image>) {
        val avatarView = itemView.findViewById<ImageView>(R.id.itemUploaderAvatarView) ?: return
        if (avatars.isEmpty()) {
            avatarView.visibility = View.GONE
        } else {
            avatarView.visibility = View.VISIBLE
            CoilHelper.loadAvatar(avatarView, avatars)
        }
    }
}
