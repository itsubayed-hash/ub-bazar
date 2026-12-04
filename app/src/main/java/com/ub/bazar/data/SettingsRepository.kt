package com.ub.bazar.data

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.ub.bazar.domain.Units
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map

private val Context.settingsStore: DataStore<Preferences> by preferencesDataStore(name = "ub_settings")

object ThemeMode {
    const val DARK = "dark"
    const val LIGHT = "light"
    const val SYSTEM = "system"
}

object AppLanguage {
    const val BANGLA = "bn"
    const val ENGLISH = "en"
}

data class AppSettings(
    val poyaGrams: Int = 250,
    val defaultUnit: String = Units.KG,
    val customUnits: List<String> = emptyList(),
    val theme: String = ThemeMode.DARK,
    val language: String = AppLanguage.BANGLA,
    val profileName: String = "",
    val quickDelayMinutes: Int = 60
) {
    /** One পোয়া in the "milli-kg" quantity scale (250 g is 250). */
    val poyaMilli: Long get() = poyaGrams.toLong()

    val allUnits: List<String> get() = (Units.all + customUnits).distinct()
}

/**
 * Light settings in DataStore. The chosen language is also mirrored in a tiny SharedPreferences file,
 * because the activity must know it synchronously before the first screen is drawn.
 */
class SettingsRepository(private val context: Context) {

    private object Keys {
        val POYA = intPreferencesKey("poya_grams")
        val DEFAULT_UNIT = stringPreferencesKey("default_unit")
        val CUSTOM_UNITS = stringPreferencesKey("custom_units")
        val THEME = stringPreferencesKey("theme")
        val LANGUAGE = stringPreferencesKey("language")
        val PROFILE = stringPreferencesKey("profile_name")
        val QUICK_DELAY = intPreferencesKey("quick_delay")
    }

    val settings: Flow<AppSettings> = context.settingsStore.data.map { p ->
        AppSettings(
            poyaGrams = p[Keys.POYA] ?: 250,
            defaultUnit = p[Keys.DEFAULT_UNIT] ?: Units.KG,
            customUnits = decodeUnits(p[Keys.CUSTOM_UNITS] ?: ""),
            theme = p[Keys.THEME] ?: ThemeMode.DARK,
            language = p[Keys.LANGUAGE] ?: AppLanguage.BANGLA,
            profileName = p[Keys.PROFILE] ?: "",
            quickDelayMinutes = p[Keys.QUICK_DELAY] ?: 60
        )
    }

    suspend fun current(): AppSettings = settings.first()

    suspend fun setPoyaGrams(grams: Int) {
        context.settingsStore.edit { it[Keys.POYA] = grams.coerceIn(100, 500) }
    }

    suspend fun setDefaultUnit(unit: String) {
        context.settingsStore.edit { it[Keys.DEFAULT_UNIT] = unit }
    }

    suspend fun setTheme(theme: String) {
        context.settingsStore.edit { it[Keys.THEME] = theme }
    }

    suspend fun setLanguage(language: String) {
        LocaleStore.save(context, language)
        context.settingsStore.edit { it[Keys.LANGUAGE] = language }
    }

    suspend fun setProfileName(name: String) {
        context.settingsStore.edit { it[Keys.PROFILE] = name.trim().take(30) }
    }

    suspend fun setQuickDelay(minutes: Int) {
        context.settingsStore.edit { it[Keys.QUICK_DELAY] = minutes }
    }

    /** Returns false when the unit is empty, too long, contains the separator or already exists. */
    suspend fun addCustomUnit(raw: String): Boolean {
        val unit = raw.trim()
        val existing = current().allUnits
        if (unit.isEmpty() || unit.length > 20 || unit.contains('|') || existing.any { it.equals(unit, ignoreCase = true) }) return false
        context.settingsStore.edit { it[Keys.CUSTOM_UNITS] = encodeUnits(decodeUnits(it[Keys.CUSTOM_UNITS] ?: "") + unit) }
        return true
    }

    suspend fun removeCustomUnit(unit: String) {
        context.settingsStore.edit { it[Keys.CUSTOM_UNITS] = encodeUnits(decodeUnits(it[Keys.CUSTOM_UNITS] ?: "") - unit) }
    }

    /** Used by backup restore. Unknown or invalid values are ignored. */
    suspend fun applyBackup(map: Map<String, String>) {
        map["poyaGrams"]?.toIntOrNull()?.let { setPoyaGrams(it) }
        map["defaultUnit"]?.takeIf { it.isNotBlank() && it.length <= 20 }?.let { setDefaultUnit(it) }
        map["theme"]?.takeIf { it == ThemeMode.DARK || it == ThemeMode.LIGHT || it == ThemeMode.SYSTEM }?.let { setTheme(it) }
        map["customUnits"]?.let { raw -> context.settingsStore.edit { it[Keys.CUSTOM_UNITS] = encodeUnits(decodeUnits(raw)) } }
    }

    suspend fun toBackup(): Map<String, String> {
        val s = current()
        return mapOf(
            "poyaGrams" to s.poyaGrams.toString(),
            "defaultUnit" to s.defaultUnit,
            "theme" to s.theme,
            "customUnits" to encodeUnits(s.customUnits)
        )
    }

    // ---- family sync cursors and unread tracking (small numbers only)

    suspend fun cursor(name: String): Long = context.settingsStore.data.first()[longPreferencesKey("cursor_$name")] ?: 0L

    suspend fun setCursor(name: String, value: Long) {
        context.settingsStore.edit { it[longPreferencesKey("cursor_$name")] = value }
    }

    fun lastRead(groupId: String): Flow<Long> =
        context.settingsStore.data.map { it[longPreferencesKey("read_$groupId")] ?: 0L }

    suspend fun markRead(groupId: String, time: Long) {
        context.settingsStore.edit {
            val key = longPreferencesKey("read_$groupId")
            if (time > (it[key] ?: 0L)) it[key] = time
        }
    }

    suspend fun clearFamilyState() {
        context.settingsStore.edit { prefs ->
            val keys = prefs.asMap().keys.filter { it.name.startsWith("cursor_") || it.name.startsWith("read_") }
            keys.forEach { prefs.remove(it) }
        }
    }

    suspend fun clearAll() {
        context.settingsStore.edit { it.clear() }
        LocaleStore.save(context, AppLanguage.BANGLA)
    }

    private fun decodeUnits(raw: String): List<String> = raw.split('|').map { it.trim() }.filter { it.isNotEmpty() && it.length <= 20 }.distinct()
    private fun encodeUnits(units: List<String>): String = units.joinToString("|")
}

/** Synchronous language lookup for attachBaseContext. */
object LocaleStore {
    private const val FILE = "ub_locale"
    private const val KEY = "language"

    fun load(context: Context): String =
        context.getSharedPreferences(FILE, Context.MODE_PRIVATE).getString(KEY, AppLanguage.BANGLA) ?: AppLanguage.BANGLA

    fun save(context: Context, language: String) {
        context.getSharedPreferences(FILE, Context.MODE_PRIVATE).edit().putString(KEY, language).apply()
    }
}
