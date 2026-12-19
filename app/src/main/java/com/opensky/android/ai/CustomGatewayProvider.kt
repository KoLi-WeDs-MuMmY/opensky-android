package com.opensky.android.ai

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.withContext
import kotlinx.coroutines.Dispatchers
import org.json.JSONObject
import org.json.JSONArray

class CustomGatewayProvider : BaseAIProvider() {
    override val id = "custom"
    override val name = "Custom Gateway"
    override val requiresApiKey = false
    override val defaultModels = emptyList()
    override val supportsVision = true
    override val supportsLive = false

    private var apiKey = ""
    private var model = ""
    private var baseUrl = ""

    override suspend fun configure(apiKey: String, baseUrl: String?, model: String) {
        this.apiKey = apiKey
        this.model = model
        this.baseUrl = baseUrl ?: ""
    }

    override suspend fun complete(request: AIRequest, scope: CoroutineScope): AIResponse {
        return withContext(Dispatchers.IO) {
            try {
                if (baseUrl.isBlank()) {
                    AIResponse.Error(message = "No gateway URL configured")
                } else {
                    val jsonBody = JSONObject()
                    jsonBody.put("model", model)
                    jsonBody.put("temperature", request.temperature)
                    jsonBody.put("max_tokens", request.maxTokens)
                    val messages = JSONArray()
                    for (msg in request.messages) {
                        val msgObj = JSONObject()
                        msgObj.put("role", msg.role)
                        msgObj.put("content", msg.content)
                        messages.put(msgObj)
                    }
                    jsonBody.put("messages", messages)

                    val requestBuilder = okhttp3.Request.Builder()
                        .url(baseUrl)
                        .post(okhttp3.RequestBody.create(jsonBody.toString(), okhttp3.MediaType.get("application/json")))
                    if (apiKey.isNotBlank()) {
                        requestBuilder.header("Authorization", "Bearer $apiKey")
                    }
                    requestBuilder.header("Content-Type", "application/json")

                    val response = httpClient.newCall(requestBuilder.build()).execute()
                    val body = readBody(response)
                    response.close()

                    if (!response.isSuccessful) {
                        AIResponse.Error(message = "Gateway error: $body")
                    } else {
                        val resp = JSONObject(body)
                        val choices = resp.optJSONArray("choices")
                        if (choices != null && choices.length() > 0) {
                            val msg = choices.getJSONObject(0).getJSONObject("message")
                            val content = msg.optString("content", "")
                            AIResponse.Text(text = content)
                        } else {
                            val text = resp.optString("text", resp.optString("response", ""))
                            AIResponse.Text(text = text)
                        }
                    }
                }
            } catch (e: Exception) {
                AIResponse.Error(message = "Custom gateway failed: ${e.message}")
            }
        }
    }

    override suspend fun listModels(apiKey: String, baseUrl: String?): List<String> {
        return defaultModels
    }

    override suspend fun validateKey(apiKey: String, baseUrl: String?): Boolean {
        return true
    }
}
