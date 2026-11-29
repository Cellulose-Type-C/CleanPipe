/*
 * SPDX-FileCopyrightText: 2026 NewPipe e.V. <https://newpipe-ev.de>
 * SPDX-License-Identifier: GPL-3.0-or-later
 */

package org.cleanpipe.shared.extensions

import android.content.Context
import android.content.Intent
import kotlinx.serialization.json.Json
import net.newpipe.Constants
import org.cleanpipe.shared.ComposeActivity
import org.cleanpipe.shared.navigation.Destination

/**
 * Navigates to a given compose destination
 */
fun Context.navigateTo(destination: Destination) = Intent(this, ComposeActivity::class.java).also { intent ->
    intent.putExtra(Constants.INTENT_SCREEN_KEY, Json.encodeToString(destination))
    startActivity(intent)
}
