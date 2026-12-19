package com.opensky.android.ai

import android.content.Context
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.lifecycleScope
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import com.opensky.android.OpenskyApplication
import org.json.JSONObject

class AIEngine(private val context: Context) {

    private val app: OpenskyApplication by lazy { context.applicationContext as OpenskyApplication }

    private val providers = mutableMapOf<String, AIProvider>()
    private var currentProvider: AIProvider? = null
    private var currentSettings: com.opensky.android.SettingsStore? = null

    init {
        providers["openrouter"] = OpenRouterProvider()
        providers["gemini"] = GeminiProvider()
        providers["openai"] = OpenAIProvider()
        providers["grok"] = GrokProvider()
        providers["claude"] = ClaudeProvider()
        providers["custom"] = CustomGatewayProvider()
    }

    fun availableProviders(): Map<String, String> {
        return providers.mapKeys { it.key } to providers.mapValues { it.value.name }
    }

    fun providerName(id: String): String {
        return providers[id]?.name ?: id
    }

    fun defaultModels(id: String): List<String> {
        return providers[id]?.defaultModels ?: emptyList()
    }

    fun configure(settings: com.opensky.android.SettingsStore) {
        currentSettings = settings
        val provider = providers[settings.provider] ?: providers["openrouter"]!!
        provider.configure(settings.apiKey, settings.baseUrl, settings.model)
        currentProvider = provider
    }

    suspend fun request(
        messages: List<AIMessage>,
        scope: CoroutineScope
    ): AIResponse {
        val provider = currentProvider ?: return AIResponse.Error(message = "No AI provider configured")
        return provider.complete(
            AIRequest(messages = messages, temperature = currentSettings?.temperature ?: 0.0, maxTokens = currentSettings?.maxTokens ?: 4096),
            scope
        )
    }

    suspend fun listModels(providerId: String): List<String> {
        val provider = providers[providerId]
        val settings = currentSettings
        if (provider == null || settings == null) return providers[providerId]?.defaultModels ?: emptyList()
        return provider.listModels(settings.apiKey, settings.baseUrl)
    }

    suspend fun validateKey(providerId: String): Boolean {
        val provider = providers[providerId]
        val settings = currentSettings
        if (provider == null || settings == null) return false
        return provider.validateKey(settings.apiKey, settings.baseUrl)
    }
}
