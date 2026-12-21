package uk.org.rundell.glucorelay.settings

import android.content.Context
import androidx.core.content.edit
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import androidx.security.crypto.EncryptedSharedPreferences
import androidx.security.crypto.MasterKey
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import java.util.UUID

private val Context.dataStore by preferencesDataStore(name = "glucorelay_settings")

/**
 * Settings surface, per docs/DESIGN.md §4.7:
 *  - endpoint URL, post interval (1-5 min) -> DataStore (Preferences).
 *  - API key / bearer token -> EncryptedSharedPreferences (androidx.security-crypto),
 *    never plain SharedPreferences.
 */
class AppSettings(context: Context) {
    private val appContext = context.applicationContext

    val endpointUrl: Flow<String> = appContext.dataStore.data.map { it[ENDPOINT_URL_KEY] ?: DEFAULT_ENDPOINT_URL }

    val postIntervalMinutes: Flow<Int> = appContext.dataStore.data.map {
        it[POST_INTERVAL_MINUTES_KEY] ?: DEFAULT_POST_INTERVAL_MINUTES
    }

    suspend fun setEndpointUrl(url: String) {
        appContext.dataStore.edit { it[ENDPOINT_URL_KEY] = url }
    }

    suspend fun setPostIntervalMinutes(minutes: Int) {
        appContext.dataStore.edit {
            it[POST_INTERVAL_MINUTES_KEY] = minutes.coerceIn(MIN_POST_INTERVAL_MINUTES, MAX_POST_INTERVAL_MINUTES)
        }
    }

    /** Last time a reading was enqueued for upload - the post-interval throttle's clock (§4.4). */
    suspend fun getLastPostedAtUtcMillis(): Long =
        appContext.dataStore.data.first()[LAST_POSTED_AT_KEY] ?: 0L

    suspend fun setLastPostedAtUtcMillis(utcMillis: Long) {
        appContext.dataStore.edit { it[LAST_POSTED_AT_KEY] = utcMillis }
    }

    /** Stable per-install id for the upload payload's device_id field (§7). Generated once. */
    suspend fun getOrCreateDeviceId(): String {
        val existing = appContext.dataStore.data.first()[DEVICE_ID_KEY]
        if (existing != null) return existing
        val generated = UUID.randomUUID().toString()
        appContext.dataStore.edit { it[DEVICE_ID_KEY] = generated }
        return generated
    }

    // Lazy because MasterKey generation touches the Android Keystore - avoid doing that
    // until a caller actually needs the API key.
    // NOTE: MasterKey/EncryptedSharedPreferences are flagged deprecated in security-crypto
    // 1.1.0 (no stable replacement API yet at time of writing) - still the documented,
    // functional approach; revisit if Jetpack ships a stable successor.
    private val securePrefs by lazy {
        val masterKey = MasterKey.Builder(appContext)
            .setKeyScheme(MasterKey.KeyScheme.AES256_GCM)
            .build()
        EncryptedSharedPreferences.create(
            appContext,
            SECURE_PREFS_FILE_NAME,
            masterKey,
            EncryptedSharedPreferences.PrefKeyEncryptionScheme.AES256_SIV,
            EncryptedSharedPreferences.PrefValueEncryptionScheme.AES256_GCM,
        )
    }

    fun getApiKey(): String = securePrefs.getString(API_KEY_PREF, "") ?: ""

    fun setApiKey(apiKey: String) {
        securePrefs.edit { putString(API_KEY_PREF, apiKey) }
    }

    companion object {
        private val ENDPOINT_URL_KEY = stringPreferencesKey("endpoint_url")
        private val POST_INTERVAL_MINUTES_KEY = intPreferencesKey("post_interval_minutes")
        private val LAST_POSTED_AT_KEY = longPreferencesKey("last_posted_at_utc_millis")
        private val DEVICE_ID_KEY = stringPreferencesKey("device_id")
        private const val SECURE_PREFS_FILE_NAME = "glucorelay_secure_prefs"
        private const val API_KEY_PREF = "api_key"

        // Pre-filled rather than blank while this is still in closed testing - almost every
        // early tester is pointed at this instance rather than their own self-hosted backend.
        // Still just a default: the field remains editable and anyone self-hosting overrides it.
        const val DEFAULT_ENDPOINT_URL = "https://glucose.simonrundell.com/api/glucose-readings.php"
        const val DEFAULT_POST_INTERVAL_MINUTES = 5
        const val MIN_POST_INTERVAL_MINUTES = 1
        const val MAX_POST_INTERVAL_MINUTES = 5
    }
}
