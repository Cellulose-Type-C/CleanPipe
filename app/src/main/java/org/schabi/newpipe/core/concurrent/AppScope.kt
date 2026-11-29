package org.schabi.newpipe.core.concurrent

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob

/** Application-owned work that must outlive a screen, but not the process. */
class AppScope(
    scope: CoroutineScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
) : CoroutineScope by scope
