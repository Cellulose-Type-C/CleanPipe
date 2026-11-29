package org.cleanpipe.upnext

import androidx.fragment.app.Fragment
import org.cleanpipe.upnext.ui.UpNextScreen

actual object UpNext {
    @Volatile
    private var installedHost: UpNextHost? = null

    internal actual val host: UpNextHost
        get() = checkNotNull(installedHost) { "UpNext.install() must be called before use" }

    actual fun install(host: UpNextHost) {
        installedHost = host
    }

    fun newScreen(): Fragment = UpNextScreen()

    fun isUpNextScreen(fragment: Fragment?): Boolean = fragment is UpNextScreen
}
