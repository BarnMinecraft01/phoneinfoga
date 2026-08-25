package com.phoneinfoga.android.data

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.core.stringSetPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.phoneinfoga.android.core.ScanOptions
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

/**
 * Persists scanner credentials and toggles.
 *
 * Values live in the app's private DataStore, which the Android sandbox keeps
 * unreadable to other apps, and are excluded from backup and device transfer
 * (see res/xml/backup_rules.xml). That is app-sandbox protection, not
 * encryption at rest: a rooted or physically compromised device can read them.
 */
private val Context.settingsDataStore: DataStore<Preferences> by preferencesDataStore(
    name = "phoneinfoga_settings",
)

data class Settings(
    val numverifyApiKey: String = "",
    val googleApiKey: String = "",
    val googleCseCx: String = "",
    val disabledScanners: Set<String> = emptySet(),
) {
    fun toScanOptions(): ScanOptions = ScanOptions(
        numverifyApiKey = numverifyApiKey.trim(),
        googleApiKey = googleApiKey.trim(),
        googleCseCx = googleCseCx.trim(),
        disabledScanners = disabledScanners.sorted(),
    )
}

class SettingsRepository(private val context: Context) {

    private object Keys {
        val NUMVERIFY_API_KEY = stringPreferencesKey("numverify_api_key")
        val GOOGLE_API_KEY = stringPreferencesKey("google_api_key")
        val GOOGLE_CSE_CX = stringPreferencesKey("google_cse_cx")
        val DISABLED_SCANNERS = stringSetPreferencesKey("disabled_scanners")
    }

    val settings: Flow<Settings> = context.settingsDataStore.data.map { prefs ->
        Settings(
            numverifyApiKey = prefs[Keys.NUMVERIFY_API_KEY].orEmpty(),
            googleApiKey = prefs[Keys.GOOGLE_API_KEY].orEmpty(),
            googleCseCx = prefs[Keys.GOOGLE_CSE_CX].orEmpty(),
            disabledScanners = prefs[Keys.DISABLED_SCANNERS].orEmpty(),
        )
    }

    suspend fun setNumverifyApiKey(value: String) = put(Keys.NUMVERIFY_API_KEY, value)

    suspend fun setGoogleApiKey(value: String) = put(Keys.GOOGLE_API_KEY, value)

    suspend fun setGoogleCseCx(value: String) = put(Keys.GOOGLE_CSE_CX, value)

    suspend fun setScannerEnabled(scanner: String, enabled: Boolean) {
        context.settingsDataStore.edit { prefs ->
            val current = prefs[Keys.DISABLED_SCANNERS].orEmpty()
            prefs[Keys.DISABLED_SCANNERS] =
                if (enabled) current - scanner else current + scanner
        }
    }

    private suspend fun put(key: Preferences.Key<String>, value: String) {
        context.settingsDataStore.edit { prefs ->
            if (value.isBlank()) {
                prefs.remove(key)
            } else {
                prefs[key] = value.trim()
            }
        }
    }
}
