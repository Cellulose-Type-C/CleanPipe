package org.schabi.newpipe.download

import android.content.Intent
import android.view.ViewGroup
import androidx.appcompat.app.AppCompatActivity
import androidx.lifecycle.DefaultLifecycleObserver
import androidx.lifecycle.LifecycleOwner
import org.cleanpipe.ui.downloads.DownloadViews
import org.schabi.newpipe.newui.uiTheme

/** Puts the download box of [DownloadFooter] in a screen, for as long as the screen lives. */
object DownloadFooterHost {
    @JvmStatic
    fun attach(activity: AppCompatActivity, container: ViewGroup) {
        container.addView(
            DownloadViews.footer(
                activity,
                uiTheme(activity),
                DownloadFooter.state,
                onConfirm = { DownloadFooter.confirm(activity.applicationContext) },
                onCancel = DownloadFooter::cancel,
                onOpen = { activity.startActivity(Intent(activity, DownloadActivity::class.java)) },
                onDismiss = DownloadFooter::dismiss
            ),
            ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
        )
        DownloadFooter.attachHost()
        activity.lifecycle.addObserver(object : DefaultLifecycleObserver {
            override fun onDestroy(owner: LifecycleOwner) {
                DownloadFooter.detachHost()
            }
        })
    }
}
