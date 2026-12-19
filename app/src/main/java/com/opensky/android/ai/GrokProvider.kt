package com.opensky.android.ai

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.withContext
import kotlinx.coroutines.Dispatchers
import org.json.JSONObject
import org.json.JSONArray

class GrokProvider : BaseAIProvider() {
    override val id = "grok"
    override val name = "Grok (xAI)"
    override val requiresApiKey = true
    override val defaultModels = listOf(
        "grok-4",
        "grok-3",
        "grok-3-mini"
    )
    override val supportsVision = true
    override val supportsLive = false

    private var apiKey = ""
    private var model = "grok-4"
    private var baseUrl = "https://api.x.ai/v1"

    override suspend fun configure(apiKey: String, baseUrl: String?, model: String) {
        this.apiKey = apiKey
        this.model = model
        this.baseUrl = baseUrl ?: "https://api.x.ai/v1"
    }

    override suspend fun complete(request: AIRequest, scope: CoroutineScope): AIResponse {
        return withContext(Dispatchers.IO) {
            try {
                val jsonBody = JSONObject()
                jsonBody.put("model", model)
                jsonBody.put("temperature", request.temperature)
                jsonBody.put("max_tokens", request.maxTokens)
                jsonBody.put("stream", false)

                val messages = JSONArray()
                for (msg in request.messages) {
                    val msgObj = JSONObject()
                    msgObj.put("role", msg.role)
                    msgObj.put("content", msg.content)
                    messages.put(msgObj)
                }
                jsonBody.put("messages", messages)

                if (request.useTools) {
                    val tools = JSONArray()
                    val desktopTool = JSONObject()
                    desktopTool.put("type", "function")
                    val func = JSONObject()
                    func.put("name", "desktop")
                    val params = JSONObject()
                    params.put("type", "object")
                    params.put("required", JSONArray().put("steps"))
                    val props = JSONObject()
                    val stepsSchema = JSONObject()
                    stepsSchema.put("type", "array")
                    stepsSchema.put("maxItems", 8)
                    val itemsSchema = JSONObject()
                    itemsSchema.put("type", "object")
                    val itemProps = JSONObject()
                    itemProps.put("action", JSONObject().put("type", "string"))
                    itemProps.put("effect", JSONObject().put("type", "string"))
                    itemProps.put("text", JSONObject().put("type", "string"))
                    itemProps.put("x", JSONObject().put("type", "integer"))
                    itemProps.put("y", JSONObject().put("type", "integer"))
                    itemProps.put("dy", JSONObject().put("type", "integer"))
                    itemProps.put("seconds", JSONObject().put("type", "integer"))
                    itemsSchema.put("properties", itemProps)
                    stepsSchema.put("items", itemsSchema)
                    props.put("steps", stepsSchema)
                    params.put("properties", props)
                    func.put("parameters", params)
                    desktopTool.put("function", func)
                    tools.put(desktopTool)
                    jsonBody.put("tools", tools)
                    jsonBody.put("tool_choice", "required")
                }

                val response = postJson("$baseUrl/chat/completions", jsonBody.toString(), apiKey)
                val body = readBody(response)
                response.close()

                if (!response.isSuccessful) {
                    AIResponse.Error(message = "Grok error: $body")
                } else {
                    val resp = JSONObject(body)
                    val choices = resp.getJSONArray("choices")
                    val choice = choices.getJSONObject(0)
                    val msg = choice.getJSONObject("message")
                    val content = msg.optString("content", "")

                    if (msg.has("tool_calls")) {
                        val toolCalls = msg.getJSONArray("tool_calls")
                        val steps = mutableListOf<AIToolStep>()
                        for (i in 0 until toolCalls.length()) {
                            val call = toolCalls.getJSONObject(i)
                            val fn = call.getJSONObject("function")
                            val args = JSONObject(fn.getString("arguments"))
                            val stepsArr = args.getJSONArray("steps")
                            for (j in 0 until stepsArr.length()) {
                                val step = stepsArr.getJSONObject(j)
                                steps.add(AIToolStep(
                                    action = step.getString("action"),
                                    effect = step.optString("effect", "none"),
                                    text = step.optString("text", null),
                                    x = step.optInt("x", -1),
                                    y = step.optInt("y", -1),
                                    dy = step.optInt("dy", 0),
                                    seconds = step.optInt("seconds", 0)
                                ))
                            }
                        }
                        AIResponse.Action(steps = steps.toList())
                    } else {
                        AIResponse.Text(text = content)
                    }
                }
            } catch (e: Exception) {
                AIResponse.Error(message = "Grok failed: ${e.message}")
            }
        }
    }

    override suspend fun listModels(apiKey: String, baseUrl: String?): List<String> {
        return defaultModels
    }

    override suspend fun validateKey(apiKey: String, baseUrl: String?): Boolean {
        return withContext(Dispatchers.IO) {
            try {
                val url = (baseUrl ?: "https://api.x.ai/v1") + "/models"
                val request = okhttp3.Request.Builder().url(url)
                    .header("Authorization", "Bearer $apiKey")
                    .get().build()
                val response = httpClient.newCall(request).execute()
                val result = response.isSuccessful
                response.close()
                result
            } catch (e: Exception) {
                false
            }
        }
    }
}
