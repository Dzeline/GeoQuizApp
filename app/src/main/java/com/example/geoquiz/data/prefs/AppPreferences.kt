package com.example.geoquiz.data.prefs

import android.content.Context
import androidx.core.content.edit
import com.example.geoquiz.domain.model.Role
import com.example.geoquiz.util.phoneKey
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Small settings kept in SharedPreferences: the chosen role, the rider's availability and,
 * for unread badges, when each conversation was last opened.
 */
@Singleton
class AppPreferences @Inject constructor(
    @ApplicationContext context: Context,
) {
    private val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
    private val readPrefs = context.getSharedPreferences(READ_PREFS, Context.MODE_PRIVATE)

    private val _role = MutableStateFlow(loadRole())
    /** The chosen role, or null if the person hasn't chosen one yet. */
    val role: StateFlow<Role?> = _role.asStateFlow()

    private val _riderAvailable = MutableStateFlow(prefs.getBoolean(KEY_AVAILABLE, true))
    val riderAvailable: StateFlow<Boolean> = _riderAvailable.asStateFlow()

    /**
     * Messages received before this time never count as unread, so updating from an older
     * version doesn't light up every old conversation.
     */
    val unreadBaseline: Long = loadBaseline()

    private val _lastRead = MutableStateFlow(loadLastRead())
    /** Last-read time per conversation, keyed by [phoneKey]. */
    val lastRead: StateFlow<Map<String, Long>> = _lastRead.asStateFlow()

    fun setRole(role: Role) {
        prefs.edit { putString(KEY_ROLE, role.name) }
        _role.value = role
    }

    fun setRiderAvailable(available: Boolean) {
        prefs.edit { putBoolean(KEY_AVAILABLE, available) }
        _riderAvailable.value = available
    }

    /** Marks the conversation with [phone] as read up to [timestamp]. */
    fun markRead(phone: String, timestamp: Long) {
        val key = phoneKey(phone)
        if (key.isEmpty() || timestamp <= (_lastRead.value[key] ?: 0L)) return
        readPrefs.edit { putLong(key, timestamp) }
        _lastRead.update { it + (key to timestamp) }
    }

    private fun loadRole(): Role? {
        val saved = prefs.getString(KEY_ROLE, null) ?: return null
        return Role.entries.firstOrNull { it.name == saved }
    }

    private fun loadBaseline(): Long {
        val saved = prefs.getLong(KEY_UNREAD_BASELINE, 0L)
        if (saved > 0L) return saved
        val now = System.currentTimeMillis()
        prefs.edit { putLong(KEY_UNREAD_BASELINE, now) }
        return now
    }

    private fun loadLastRead(): Map<String, Long> =
        readPrefs.all.mapNotNull { (key, value) -> (value as? Long)?.let { key to it } }.toMap()

    private companion object {
        const val PREFS = "AppPrefs"
        const val READ_PREFS = "ReadState"
        const val KEY_ROLE = "current_role"
        const val KEY_AVAILABLE = "rider_available"
        const val KEY_UNREAD_BASELINE = "unread_baseline"
    }
}
