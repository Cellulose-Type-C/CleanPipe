package org.cleanpipe.app.testUtil

import org.junit.rules.TestRule
import org.junit.runner.Description
import org.junit.runners.model.Statement

/**
 * Legacy RxJava trampoline scheduler rule kept as a no-op stub for existing test declarations.
 */
class TrampolineSchedulerRule : TestRule {
    override fun apply(base: Statement, description: Description): Statement = base
}
