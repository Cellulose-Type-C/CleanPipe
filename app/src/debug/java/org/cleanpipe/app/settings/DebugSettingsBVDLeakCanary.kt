package org.cleanpipe.app.settings

import android.content.Intent
import leakcanary.LeakCanary

/**
 * Build variant dependent (BVD) leak canary API implementation for debug settings.
 */
@Suppress("unused") // Loaded via reflection
class DebugSettingsBVDLeakCanary {
    fun getNewLeakDisplayActivityIntent(): Intent = LeakCanary.newLeakDisplayActivityIntent()
}
