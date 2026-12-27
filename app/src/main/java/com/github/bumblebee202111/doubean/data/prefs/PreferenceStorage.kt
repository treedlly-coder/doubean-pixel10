package com.github.bumblebee202111.doubean.data.prefs

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.github.bumblebee202111.doubean.data.prefs.PreferenceStorage.PreferencesKeys.PREF_ACCESS_TOKEN
import com.github.bumblebee202111.doubean.data.prefs.PreferenceStorage.PreferencesKeys.PREF_AUTO_IMPORT_SESSION_AT_STARTUP
import com.github.bumblebee202111.doubean.data.prefs.PreferenceStorage.PreferencesKeys.PREF_DOUBAN_USER_ID
import com.github.bumblebee202111.doubean.data.prefs.PreferenceStorage.PreferencesKeys.PREF_DOUBAN_USER_NAME
import com.github.bumblebee202111.doubean.data.prefs.PreferenceStorage.PreferencesKeys.PREF_ENCRYPTED_AUTH_SESSION
import com.github.bumblebee202111.doubean.data.prefs.PreferenceStorage.PreferencesKeys.PREF_EXPIRES_AT
import com.github.bumblebee202111.doubean.data.prefs.PreferenceStorage.PreferencesKeys.PREF_LAST_REFRESH_TIME
import com.github.bumblebee202111.doubean.data.prefs.PreferenceStorage.PreferencesKeys.PREF_REFRESH_TOKEN
import com.github.bumblebee202111.doubean.data.prefs.PreferenceStorage.PreferencesKeys.PREF_STARTUP_TAB
import com.github.bumblebee202111.doubean.data.prefs.PreferenceStorage.PreferencesKeys.PREF_THEME_MODE
import com.github.bumblebee202111.doubean.data.prefs.PreferenceStorage.PreferencesKeys.PREF_UDID
import com.github.bumblebee202111.doubean.data.prefs.PreferenceStorage.PreferencesKeys.PREF_USE_DYNAMIC_COLOR
import com.github.bumblebee202111.doubean.model.AppTab
import com.github.bumblebee202111.doubean.model.auth.AuthSession
import com.github.bumblebee202111.doubean.model.theme.ThemeMode
import com.github.bumblebee202111.doubean.security.AuthSessionCipher
import com.github.bumblebee202111.doubean.util.UdidStorage
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.serialization.json.Json
import javax.inject.Singleton

@Singleton
class PreferenceStorage(
    private val dataStore: DataStore<Preferences>,
    private val authSecureDataStore: DataStore<Preferences>,
    private val authSessionCipher: AuthSessionCipher,
    private val json: Json,
) : UdidStorage {
    companion object {
        private const val PREFS_NAME = "doubean"
        private const val AUTH_SECURE_PREFS_NAME = "doubean_auth_secure"
        private const val LEGACY_DURATION_THRESHOLD_SECONDS = 1_000_000_000L
        private val LEGACY_PREF_TIMELINE_LAST_VISIT_ID =
            stringPreferencesKey("timeline_last_visit_id")

        val Context.dataStore by preferencesDataStore(
            name = PREFS_NAME
        )

        val Context.authSecureDataStore by preferencesDataStore(
            name = AUTH_SECURE_PREFS_NAME
        )
    }

    object PreferencesKeys {
        val PREF_THEME_MODE = stringPreferencesKey("pref_theme_mode")
        val PREF_USE_DYNAMIC_COLOR = booleanPreferencesKey("pref_use_dynamic_color")
        val PREF_STARTUP_TAB = stringPreferencesKey("pref_startup_tab")
        val PREF_AUTO_IMPORT_SESSION_AT_STARTUP =
            booleanPreferencesKey("pref_auto_import_session_at_startup")
        val PREF_UDID = stringPreferencesKey("udid")
        val PREF_ENCRYPTED_AUTH_SESSION = stringPreferencesKey("encrypted_auth_session")

        // Legacy plaintext keys kept solely for one-time lossless migration & cleanup
        val PREF_ACCESS_TOKEN = stringPreferencesKey("auth_token")
        val PREF_DOUBAN_USER_NAME = stringPreferencesKey("douban_user_name")
        val PREF_EXPIRES_AT = longPreferencesKey("expires_at")
        val PREF_REFRESH_TOKEN = stringPreferencesKey("refresh_token")
        val PREF_DOUBAN_USER_ID = stringPreferencesKey("douban_user_id")
        val PREF_LAST_REFRESH_TIME = longPreferencesKey("last_refresh_time")
    }

    val preferToAutoImportSessionAtStartup = dataStore.data.map {
        it[PREF_AUTO_IMPORT_SESSION_AT_STARTUP] ?: false
    }

    suspend fun preferToAutoImportSessionAtStartup(prefer: Boolean) {
        dataStore.edit {
            it[PREF_AUTO_IMPORT_SESSION_AT_STARTUP] = prefer
        }
    }

    val themeMode: Flow<ThemeMode> = dataStore.data.map { preferences ->
        preferences[PREF_THEME_MODE]?.let { stored ->
            runCatching { ThemeMode.valueOf(stored) }.getOrNull()
        } ?: ThemeMode.SYSTEM
    }

    suspend fun setThemeMode(mode: ThemeMode) {
        dataStore.edit { it[PREF_THEME_MODE] = mode.name }
    }

    val useDynamicColor: Flow<Boolean> = dataStore.data.map {
        it[PREF_USE_DYNAMIC_COLOR] ?: true
    }

    suspend fun setUseDynamicColor(useDynamicColor: Boolean) {
        dataStore.edit { it[PREF_USE_DYNAMIC_COLOR] = useDynamicColor }
    }

    val startupTab: Flow<AppTab> = dataStore.data.map { preferences ->
        preferences[PREF_STARTUP_TAB]?.let { stored ->
            runCatching { AppTab.valueOf(stored) }.getOrNull()
        } ?: AppTab.Subjects
    }

    suspend fun setStartupTab(tab: AppTab) {
        dataStore.edit { it[PREF_STARTUP_TAB] = tab.name }
    }

    suspend fun setUDID(udid: String) {
        dataStore.edit {
            it[PREF_UDID] = udid
        }
    }

    val udid = dataStore.data.map { p ->
        p[PREF_UDID]
    }

    override suspend fun getUdid(): String? = udid.first()

    override suspend fun setUdid(udid: String) = setUDID(udid)

    val authSession: Flow<AuthSession?> = combine(
        authSecureDataStore.data,
        dataStore.data,
    ) { securePrefs, legacyPrefs ->
        decodeEncryptedSession(securePrefs[PREF_ENCRYPTED_AUTH_SESSION])
            ?: readLegacyPlaintextSession(legacyPrefs)
    }.distinctUntilChanged()

    suspend fun migrateLegacyPlaintextSessionIfNeeded() {
        val securePrefs = authSecureDataStore.data.first()
        val legacyPrefs = dataStore.data.first()
        val hasEncrypted = decodeEncryptedSession(securePrefs[PREF_ENCRYPTED_AUTH_SESSION]) != null
        val legacySession = readLegacyPlaintextSession(legacyPrefs)

        if (!hasEncrypted && legacySession != null) {
            saveSession(legacySession)
        } else if (hasLegacyAuthKeys(legacyPrefs)) {
            clearLegacyPlaintextAuthKeys()
        }
    }

    suspend fun saveSession(session: AuthSession) {
        val serialized = json.encodeToString(AuthSession.serializer(), session)
        val encrypted = authSessionCipher.encrypt(serialized)
        authSecureDataStore.edit { preferences ->
            preferences[PREF_ENCRYPTED_AUTH_SESSION] = encrypted
        }
        clearLegacyPlaintextAuthKeys()
    }

    suspend fun clearSession() {
        authSecureDataStore.edit { preferences ->
            preferences.remove(PREF_ENCRYPTED_AUTH_SESSION)
        }
        clearLegacyPlaintextAuthKeys()
    }

    private fun decodeEncryptedSession(encryptedPayload: String?): AuthSession? {
        if (encryptedPayload.isNullOrBlank()) return null
        val decrypted = authSessionCipher.decrypt(encryptedPayload) ?: return null
        val parsed = runCatching {
            json.decodeFromString(AuthSession.serializer(), decrypted)
        }.getOrNull() ?: return null
        return parsed.takeIf {
            it.userId.isNotBlank() && it.accessToken.isNotBlank() && it.refreshToken.isNotBlank()
        }
    }

    private fun readLegacyPlaintextSession(p: Preferences): AuthSession? {
        val userId = p[PREF_DOUBAN_USER_ID]
        val accessToken = p[PREF_ACCESS_TOKEN]
        val refreshToken = p[PREF_REFRESH_TOKEN]
        if (userId.isNullOrBlank() || accessToken.isNullOrBlank() || refreshToken.isNullOrBlank()) {
            return null
        }
        val lastRefreshTime = p[PREF_LAST_REFRESH_TIME] ?: 0L
        val rawExpiresAt = p[PREF_EXPIRES_AT]
        val expiresAtEpochSeconds = when {
            rawExpiresAt == null || rawExpiresAt <= 0L -> null
            rawExpiresAt < LEGACY_DURATION_THRESHOLD_SECONDS && lastRefreshTime > 0L ->
                lastRefreshTime + rawExpiresAt

            rawExpiresAt < LEGACY_DURATION_THRESHOLD_SECONDS -> null
            else -> rawExpiresAt
        }
        return AuthSession(
            userId = userId,
            accessToken = accessToken,
            refreshToken = refreshToken,
            userName = p[PREF_DOUBAN_USER_NAME],
            expiresAtEpochSeconds = expiresAtEpochSeconds,
            lastRefreshTimeSeconds = lastRefreshTime,
        )
    }

    private fun hasLegacyAuthKeys(p: Preferences): Boolean =
        p.contains(PREF_ACCESS_TOKEN) ||
            p.contains(PREF_REFRESH_TOKEN) ||
            p.contains(PREF_DOUBAN_USER_ID) ||
            p.contains(PREF_DOUBAN_USER_NAME) ||
            p.contains(PREF_EXPIRES_AT) ||
            p.contains(PREF_LAST_REFRESH_TIME) ||
            p.contains(LEGACY_PREF_TIMELINE_LAST_VISIT_ID)

    private suspend fun clearLegacyPlaintextAuthKeys() {
        dataStore.edit { preferences ->
            preferences.remove(PREF_ACCESS_TOKEN)
            preferences.remove(PREF_DOUBAN_USER_NAME)
            preferences.remove(PREF_EXPIRES_AT)
            preferences.remove(PREF_REFRESH_TOKEN)
            preferences.remove(PREF_DOUBAN_USER_ID)
            preferences.remove(PREF_LAST_REFRESH_TIME)
            preferences.remove(LEGACY_PREF_TIMELINE_LAST_VISIT_ID)
        }
    }
}