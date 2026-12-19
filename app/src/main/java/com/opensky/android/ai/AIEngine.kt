package com.opensky.android.ai

import android.content.Context
import com.opensky.android.OpenskyApplication
import com.opensky.android.settings.SettingsStore
import kotlinx.coroutines.CoroutineScope

class AIEngine(context: Context) {

    @Suppress("unused")
    private val app: OpenskyApplication = context.applicationContext as OpenskyApplication

    private val providers: Map<String, AIProvider> = listOf(
        OpenRouterProvider(),
        GeminiProvider(),
        OpenAIProvider(),
        GrokProvider(),
        ClaudeProvider(),
        CustomGatewayProvider(),
    ).associateBy { it.id }

    private var currentProvider: AIProvider? = null
    private var currentSettings: SettingsStore? = null

    fun availableProviders(): Map<String, String> = providers.mapValues { it.value.name }

    fun providerName(id: String): String = providers[id]?.name ?: id

    fun defaultModels(id: String): List<String> = providers[id]?.defaultModels ?: emptyList()

    fun configure(settings: SettingsStore) {
        currentSettings = settings
        val provider = providers[settings.provider] ?: providers.getValue("openrouter")
        provider.configure(settings.apiKey, settings.baseUrl, settings.model)
        currentProvider = provider
    }

    suspend fun request(messages: List<AIMessage>, scope: CoroutineScope): AIResponse {
        val provider = currentProvider
            ?: return AIResponse.Error(message = "No AI provider configured")
        return provider.complete(
            AIRequest(
                messages = messages,
                temperature = currentSettings?.temperature ?: 0.0,
                maxTokens = currentSettings?.maxTokens ?: 4096,
            ),
            scope,
        )
    }

    suspend fun listModels(providerId: String): List<String> {
        val provider = providers[providerId] ?: return emptyList()
        val settings = currentSettings ?: return provider.defaultModels
        return provider.listModels(settings.apiKey, settings.baseUrl)
    }

    suspend fun validateKey(providerId: String): Boolean {
        val provider = providers[providerId] ?: return false
        val settings = currentSettings ?: return false
        return provider.validateKey(settings.apiKey, settings.baseUrl)
    }
}
