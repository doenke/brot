package de.kanonenwiese.brot.data

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.core.stringSetPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine

private val Context.settingsStore: DataStore<Preferences> by preferencesDataStore(name = "settings")
private val Context.secretsStore: DataStore<Preferences> by preferencesDataStore(name = "secrets")

/** Quiet hours as minutes after midnight; start > end means the window spans midnight (23:00–07:00). */
data class QuietHours(val start: Int = 23 * 60, val end: Int = 7 * 60) {
    fun contains(minuteOfDay: Int): Boolean =
        if (start <= end) minuteOfDay in start until end else minuteOfDay >= start || minuteOfDay < end
}

data class Settings(
    val mealieUrl: String = "",
    /** Decrypted API token, empty if none (or it can no longer be decrypted). */
    val mealieToken: String = "",
    /** Name (or slug) of the tag or category that marks bread recipes in Mealie. */
    val breadTag: String = "Brot",
    val quiet: QuietHours = QuietHours(),
    /** Device calendars shown in the planning view. */
    val calendars: Set<Long> = emptySet(),
    /** Minutes before each hands-on step for a quiet pre-warning; 0 = none. */
    val preAlarm: Int = 0,
    /** Decrypted Anthropic API key for plan suggestions by Claude; empty = feature off. */
    val anthropicKey: String = "",
) {
    val mealieConfigured get() = mealieUrl.isNotBlank() && mealieToken.isNotBlank()
}

class SettingsRepository(private val context: Context) {
    private object Keys {
        val mealieUrl = stringPreferencesKey("mealie_url")
        val breadTag = stringPreferencesKey("bread_tag")
        val quietStart = intPreferencesKey("quiet_start")
        val quietEnd = intPreferencesKey("quiet_end")
        val mealieToken = stringPreferencesKey("mealie_token")
        val calendars = stringSetPreferencesKey("calendars")
        val preAlarm = intPreferencesKey("pre_alarm")
        val anthropicKey = stringPreferencesKey("anthropic_key")
    }

    val settings: Flow<Settings> = combine(context.settingsStore.data, context.secretsStore.data) { p, s ->
        val defaults = Settings()
        Settings(
            mealieUrl = p[Keys.mealieUrl] ?: defaults.mealieUrl,
            mealieToken = s[Keys.mealieToken]?.let(SecretBox::open) ?: "",
            breadTag = p[Keys.breadTag] ?: defaults.breadTag,
            quiet = QuietHours(p[Keys.quietStart] ?: defaults.quiet.start, p[Keys.quietEnd] ?: defaults.quiet.end),
            calendars = p[Keys.calendars]?.mapNotNull { it.toLongOrNull() }?.toSet() ?: emptySet(),
            preAlarm = p[Keys.preAlarm] ?: defaults.preAlarm,
            anthropicKey = s[Keys.anthropicKey]?.let(SecretBox::open) ?: "",
        )
    }

    suspend fun setMealie(url: String, token: String?, breadTag: String) {
        context.settingsStore.edit {
            it[Keys.mealieUrl] = url.trim().trimEnd('/')
            it[Keys.breadTag] = breadTag.trim().ifEmpty { "Brot" }
        }
        // null = keep the stored token (the field shows only whether one is set).
        if (token != null) context.secretsStore.edit { it[Keys.mealieToken] = SecretBox.seal(token.trim()) }
    }

    suspend fun setQuietHours(quiet: QuietHours) {
        context.settingsStore.edit {
            it[Keys.quietStart] = quiet.start
            it[Keys.quietEnd] = quiet.end
        }
    }

    suspend fun setCalendars(ids: Set<Long>) {
        context.settingsStore.edit { it[Keys.calendars] = ids.map(Long::toString).toSet() }
    }

    suspend fun setPreAlarm(minutes: Int) {
        context.settingsStore.edit { it[Keys.preAlarm] = minutes.coerceAtLeast(0) }
    }

    /** Empty removes the key. */
    suspend fun setAnthropicKey(key: String) {
        context.secretsStore.edit {
            if (key.isBlank()) it.remove(Keys.anthropicKey) else it[Keys.anthropicKey] = SecretBox.seal(key.trim())
        }
    }
}
