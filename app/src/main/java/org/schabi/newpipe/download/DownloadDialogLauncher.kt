package org.schabi.newpipe.download

import androidx.fragment.app.Fragment
import androidx.fragment.app.FragmentActivity
import androidx.fragment.app.FragmentManager
import androidx.lifecycle.Lifecycle

/** All download buttons open the CleanPipe save sheet. */
object DownloadDialogLauncher {
    private const val TAG = "cleanpipeDownload"

    @JvmStatic
    fun show(fragment: Fragment, serviceId: Int, url: String) {
        if (fragment.isAdded && fragment.lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED)) {
            show(fragment.childFragmentManager, serviceId, url)
        }
    }

    @JvmStatic
    fun show(activity: FragmentActivity, serviceId: Int, url: String) {
        if (!activity.isFinishing && !activity.isDestroyed) show(activity.supportFragmentManager, serviceId, url)
    }

    @JvmStatic
    fun show(manager: FragmentManager, serviceId: Int, url: String) {
        if (!manager.isStateSaved && manager.findFragmentByTag(TAG) == null) {
            DownloadSheet.create(serviceId, url).showNow(manager, TAG)
        }
    }
}
