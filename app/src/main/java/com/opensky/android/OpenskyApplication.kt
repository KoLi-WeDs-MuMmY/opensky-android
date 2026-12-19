package com.opensky.android

import android.app.Application
import android.content.Context
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.editTransform
import androidx.datastore.preferences.preferencesDataStore
import com.opensky.android.settings.SettingsManager
import com.opensky.android.settings.SettingsStore
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow

class OpenskyApplication : Application() {

    companion {
        @Volatile private var instance: OpenskyApplication? = null
        fun current(): OpenskyApplication = instance!!
    }

    internal val dataStore by lazy {
        val context = applicationContext
        preferencesDataStore(context, "opensky_prefs")
    }

    val settings by lazy {
        SettingsManager(dataStore)
    }

    val coroutineScope = CoroutineScope(Dispatchers.Default)

    override fun onCreate() {
        super.onCreate()
        instance = this
    }

    fun <T> runBackground(block: suspend () -> T): kotlinx.coroutines.Job =
        coroutineScope.launch(block)
}

fun Context.app(): OpenskyApplication = applicationContext as OpenskyApplication

typealias SettingsFlow = Flow<SettingsStore>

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

class SettingsManager(private val dataStore: androidx.datastore.preferences.core.DataStore) {

    private val defaultStore = SettingsStore()

    fun settingsFlow(): SettingsFlow = dataStore.data.map { prefs ->
        SettingsStore(
            provider = prefs[SettingsKeys.PROVIDER] ?: defaultStore.provider,
            model = prefs[SettingsKeys.MODEL] ?: defaultStore.model,
            apiKey = prefs[SettingsKeys.API_KEY] ?: defaultStore.apiKey,
            baseUrl = prefs[SettingsKeys.BASE_URL] ?: defaultStore.baseUrl,
            voiceLanguage = prefs[SettingsKeys.VOICE_LANGUAGE] ?: defaultStore.voiceLanguage,
            reviewMode = prefs[SettingsKeys.REVIEW_MODE] ?: defaultStore.reviewMode,
            autoListen = prefs[SettingsKeys.AUTO_LISTEN] ?: defaultStore.autoListen,
            shortcut = prefs[SettingsKeys.SHORTCUT] ?: defaultStore.shortcut,
            onboarded = prefs[SettingsKeys.ONBOARDED] ?: defaultStore.onboarded,
            temperature = prefs[SettingsKeys.TEMPERATURE] ?: defaultStore.temperature,
            maxTokens = prefs[SettingsKeys.MAX_TOKENS] ?: defaultStore.maxTokens,
        )
    }

    suspend fun updateSettings(block: SettingsStore.Builder.() -> Unit) {
        dataStore.updateData { prefs ->
            val builder = SettingsStore.Builder(
                provider = prefs[SettingsKeys.PROVIDER] ?: defaultStore.provider,
                model = prefs[SettingsKeys.MODEL] ?: defaultStore.model,
                apiKey = prefs[SettingsKeys.API_KEY] ?: defaultStore.apiKey,
                baseUrl = prefs[SettingsKeys.BASE_URL] ?: defaultStore.baseUrl,
                voiceLanguage = prefs[SettingsKeys.VOICE_LANGUAGE] ?: defaultStore.voiceLanguage,
                reviewMode = prefs[SettingsKeys.REVIEW_MODE] ?: defaultStore.reviewMode,
                autoListen = prefs[SettingsKeys.AUTO_LISTEN] ?: defaultStore.autoListen,
                shortcut = prefs[SettingsKeys.SHORTCUT] ?: defaultStore.shortcut,
                onboarded = prefs[SettingsKeys.ONBOARDED] ?: defaultStore.onboarded,
                temperature = prefs[SettingsKeys.TEMPERATURE] ?: defaultStore.temperature,
                maxTokens = prefs[SettingsKeys.MAX_TOKENS] ?: defaultStore.maxTokens,
            )
            builder.block()
            builder.build().toPreferences(prefs)
        }
    }

    private fun SettingsStore.Builder.toPreferences(prefs: androidx.datastore.preferences.core.SharedPreferences): androidx.datastore.preferences.core.SharedPreferences {
        return prefs
    }
}

fun SettingsStore.Builder.build(): SettingsStore = SettingsStore(
    provider = this.provider,
    model = this.model,
    apiKey = this.apiKey,
    baseUrl = this.baseUrl,
    voiceLanguage = this.voiceLanguage,
    reviewMode = this.reviewMode,
    autoListen = this.autoListen,
    shortcut = this.shortcut,
    onboarded = this.onboarded,
    temperature = this.temperature,
    maxTokens = this.maxTokens,
)
