package com.opensky.android.ai

import kotlinx.coroutines.CoroutineScope
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import okhttp3.Response

sealed class AIResponse {
    data class Text(val text: String) : AIResponse()
    data class Action(val steps: List<AIToolStep>) : AIResponse()
    data class Error(val message: String) : AIResponse()
}

data class AIToolStep(
    val action: String,
    val effect: String = "none",
    val text: String? = null,
    val x: Int? = null,
    val y: Int? = null,
    val w: Int? = null,
    val h: Int? = null,
    val dy: Int? = null,
    val seconds: Int? = null,
)

data class AIRequest(
    val messages: List<AIMessage>,
    val temperature: Double = 0.0,
    val maxTokens: Int = 4096,
    val useTools: Boolean = true,
)

data class AIMessage(
    val role: String,
    val content: String,
    val imageBase64: String? = null,
)

interface AIProvider {
    val id: String
    val name: String
    val requiresApiKey: Boolean
    val defaultModels: List<String>
    val supportsVision: Boolean
    val supportsLive: Boolean

    fun configure(apiKey: String, baseUrl: String?, model: String)
    suspend fun complete(request: AIRequest, scope: CoroutineScope): AIResponse
    suspend fun listModels(apiKey: String, baseUrl: String?): List<String>
    suspend fun validateKey(apiKey: String, baseUrl: String?): Boolean
}

abstract class BaseAIProvider : AIProvider {
    // No logging interceptor: request bodies contain API keys.
    protected val httpClient: OkHttpClient = OkHttpClient()

    protected fun postJson(url: String, body: String, apiKey: String): Response {
        val requestBody = body.toRequestBody("application/json; charset=utf-8".toMediaType())
        val builder = Request.Builder()
            .url(url)
            .header("Content-Type", "application/json")
            .post(requestBody)
        if (apiKey.isNotBlank()) {
            builder.header("Authorization", "Bearer $apiKey")
        }
        return httpClient.newCall(builder.build()).execute()
    }

    protected fun readBody(response: Response): String {
        return response.body?.string() ?: ""
    }
}
