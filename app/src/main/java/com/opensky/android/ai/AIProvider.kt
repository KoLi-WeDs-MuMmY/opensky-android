package com.opensky.android.ai

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow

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
    val seconds: Int? = null
)

data class AIRequest(
    val messages: List<AIMessage>,
    val temperature: Double = 0.0,
    val maxTokens: Int = 4096,
    val useTools: Boolean = true
)

data class AIMessage(
    val role: String,
    val content: String,
    val imageBase64: String? = null
)

interface AIProvider {
    val id: String
    val name: String
    val requiresApiKey: Boolean
    val defaultModels: List<String>
    val supportsVision: Boolean
    val supportsLive: Boolean

    suspend fun configure(apiKey: String, baseUrl: String?, model: String)
    suspend fun complete(request: AIRequest, scope: CoroutineScope): AIResponse
    suspend fun listModels(apiKey: String, baseUrl: String?): List<String>
    suspend fun validateKey(apiKey: String, baseUrl: String?): Boolean
}

abstract class BaseAIProvider : AIProvider {
    protected val httpClient = okhttp3.OkHttpClient.Builder()
        .addInterceptor(okhttp3.logging.logging.HttpLoggingInterceptor().setLevel(okhttp3.logging.logging.HttpLoggingInterceptor.Level.BODY))
        .build()

    protected suspend fun postJson(url: String, body: String, apiKey: String): okhttp3.Response {
        val requestBody = okhttp3.RequestBody.create(body, okhttp3.MediaType.get("application/json; charset=utf-8"))
        val request = okhttp3.Request.Builder()
            .url(url)
            .header("Authorization", "Bearer $apiKey")
            .header("Content-Type", "application/json")
            .post(requestBody)
            .build()
        return httpClient.newCall(request).execute()
    }

    protected suspend fun readBody(response: okhttp3.Response): String {
        return response.body?.string() ?: ""
    }
}
