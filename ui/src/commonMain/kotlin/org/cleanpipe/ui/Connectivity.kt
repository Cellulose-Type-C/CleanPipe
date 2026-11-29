package org.cleanpipe.ui

import kotlinx.coroutines.flow.Flow
import org.cleanpipe.ui.platform.PlatformContext

/** Whether the device can reach the internet right now, and again whenever that changes. */
fun onlineFlow(context: PlatformContext): Flow<Boolean> = org.cleanpipe.ui.platform.onlineFlow(context)
