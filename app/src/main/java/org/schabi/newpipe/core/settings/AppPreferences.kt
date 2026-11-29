package org.schabi.newpipe.core.settings

import android.content.Context
import android.content.SharedPreferences
import androidx.annotation.StringRes
import androidx.preference.PreferenceManager
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.conflate
import kotlinx.coroutines.flow.distinctUntilChanged

/** Typed access to existing preference keys without changing their persisted format. */
class AppPreferences(context: Context) {
    private val appContext = context.applicationContext
    private val preferences = PreferenceManager.getDefaultSharedPreferences(appContext)

    fun getBoolean(@StringRes key: Int, default: Boolean): Boolean = preferences.getBoolean(appContext.getString(key), default)

    fun getString(@StringRes key: Int, default: String): String = preferences.getString(appContext.getString(key), default) ?: default

    fun putBoolean(@StringRes key: Int, value: Boolean) {
        preferences.edit().putBoolean(appContext.getString(key), value).apply()
    }

    fun putString(@StringRes key: Int, value: String) {
        preferences.edit().putString(appContext.getString(key), value).apply()
    }

    fun observe(@StringRes key: Int): Flow<Unit> = callbackFlow {
        val keyString = appContext.getString(key)
        val listener = SharedPreferences.OnSharedPreferenceChangeListener { _, changedKey ->
            if (changedKey == keyString) trySend(Unit)
        }
        preferences.registerOnSharedPreferenceChangeListener(listener)
        awaitClose { preferences.unregisterOnSharedPreferenceChangeListener(listener) }
    }.conflate().distinctUntilChanged()
}
