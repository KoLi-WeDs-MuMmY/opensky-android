package com.opensky.android.settings

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.MutablePreferences
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.doublePreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

data class SettingsStore(
    val provider: String = "openrouter",
    val model: String = "",
    val apiKey: String = "",
    val baseUrl: String = "",
    val voiceLanguage: String = "en",
    val reviewMode: Boolean = true,
    val autoListen: Boolean = false,
    val shortcut: String = "",
    val onboarded: Boolean = false,
    val temperature: Double = 0.0,
    val maxTokens: Int = 4096,
)

object SettingsKeys {
    val PROVIDER = stringPreferencesKey("provider")
    val MODEL = stringPreferencesKey("model")
    val API_KEY = stringPreferencesKey("api_key")
    val BASE_URL = stringPreferencesKey("base_url")
    val VOICE_LANGUAGE = stringPreferencesKey("voice_language")
    val REVIEW_MODE = booleanPreferencesKey("review_mode")
    val AUTO_LISTEN = booleanPreferencesKey("auto_listen")
    val SHORTCUT = stringPreferencesKey("shortcut")
    val ONBOARDED = booleanPreferencesKey("onboarded")
    val TEMPERATURE = doublePreferencesKey("temperature")
    val MAX_TOKENS = intPreferencesKey("max_tokens")
}

class SettingsManager(private val dataStore: DataStore<Preferences>) {

    private val defaults = SettingsStore()

    fun settingsFlow(): Flow<SettingsStore> = dataStore.data.map { prefs ->
        SettingsStore(
            provider = prefs[SettingsKeys.PROVIDER] ?: defaults.provider,
            model = prefs[SettingsKeys.MODEL] ?: defaults.model,
            apiKey = prefs[SettingsKeys.API_KEY] ?: defaults.apiKey,
            baseUrl = prefs[SettingsKeys.BASE_URL] ?: defaults.baseUrl,
            voiceLanguage = prefs[SettingsKeys.VOICE_LANGUAGE] ?: defaults.voiceLanguage,
            reviewMode = prefs[SettingsKeys.REVIEW_MODE] ?: defaults.reviewMode,
            autoListen = prefs[SettingsKeys.AUTO_LISTEN] ?: defaults.autoListen,
            shortcut = prefs[SettingsKeys.SHORTCUT] ?: defaults.shortcut,
            onboarded = prefs[SettingsKeys.ONBOARDED] ?: defaults.onboarded,
            temperature = prefs[SettingsKeys.TEMPERATURE] ?: defaults.temperature,
            maxTokens = prefs[SettingsKeys.MAX_TOKENS] ?: defaults.maxTokens,
        )
    }

    suspend fun update(transform: (SettingsStore) -> SettingsStore) {
        dataStore.edit { prefs ->
            val next = transform(prefs.toStore())
            prefs.writeStore(next)
        }
    }

    private fun Preferences.toStore(): SettingsStore = SettingsStore(
        provider = this[SettingsKeys.PROVIDER] ?: defaults.provider,
        model = this[SettingsKeys.MODEL] ?: defaults.model,
        apiKey = this[SettingsKeys.API_KEY] ?: defaults.apiKey,
        baseUrl = this[SettingsKeys.BASE_URL] ?: defaults.baseUrl,
        voiceLanguage = this[SettingsKeys.VOICE_LANGUAGE] ?: defaults.voiceLanguage,
        reviewMode = this[SettingsKeys.REVIEW_MODE] ?: defaults.reviewMode,
        autoListen = this[SettingsKeys.AUTO_LISTEN] ?: defaults.autoListen,
        shortcut = this[SettingsKeys.SHORTCUT] ?: defaults.shortcut,
        onboarded = this[SettingsKeys.ONBOARDED] ?: defaults.onboarded,
        temperature = this[SettingsKeys.TEMPERATURE] ?: defaults.temperature,
        maxTokens = this[SettingsKeys.MAX_TOKENS] ?: defaults.maxTokens,
    )

    private fun MutablePreferences.writeStore(store: SettingsStore) {
        this[SettingsKeys.PROVIDER] = store.provider
        this[SettingsKeys.MODEL] = store.model
        this[SettingsKeys.API_KEY] = store.apiKey
        this[SettingsKeys.BASE_URL] = store.baseUrl
        this[SettingsKeys.VOICE_LANGUAGE] = store.voiceLanguage
        this[SettingsKeys.REVIEW_MODE] = store.reviewMode
        this[SettingsKeys.AUTO_LISTEN] = store.autoListen
        this[SettingsKeys.SHORTCUT] = store.shortcut
        this[SettingsKeys.ONBOARDED] = store.onboarded
        this[SettingsKeys.TEMPERATURE] = store.temperature
        this[SettingsKeys.MAX_TOKENS] = store.maxTokens
    }
}
