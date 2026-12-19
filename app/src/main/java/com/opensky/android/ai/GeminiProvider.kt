package com.opensky.android.ai

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.withContext
import kotlinx.coroutines.Dispatchers
import org.json.JSONObject
import org.json.JSONArray

class GeminiProvider : BaseAIProvider() {
    override val id = "gemini"
    override val name = "Gemini"
    override val requiresApiKey = true
    override val defaultModels = listOf(
        "gemini-2.5-pro",
        "gemini-2.5-flash",
        "gemini-2.0-flash",
        "gemini-1.5-pro",
        "gemini-1.5-flash"
    )
    override val supportsVision = true
    override val supportsLive = true

    private var apiKey = ""
    private var model = "gemini-2.5-pro"
    private var baseUrl = "https://generativelanguage.googleapis.com/v1beta"

    override suspend fun configure(apiKey: String, baseUrl: String?, model: String) {
        this.apiKey = apiKey
        this.model = model
        this.baseUrl = baseUrl ?: "https://generativelanguage.googleapis.com/v1beta"
    }

    override suspend fun complete(request: AIRequest, scope: CoroutineScope): AIResponse {
        return withContext(Dispatchers.IO) {
            try {
                val jsonBody = JSONObject()
                val contents = JSONArray()
                for (msg in request.messages) {
                    val contentObj = JSONObject()
                    val parts = JSONArray()
                    val part = JSONObject()
                    part.put("text", msg.content)
                    parts.put(part)
                    contentObj.put("parts", parts)
                    contentObj.put("role", if (msg.role == "assistant") "model" else "user")
                    contents.put(contentObj)
                }
                jsonBody.put("contents", contents)

                if (request.useTools) {
                    val tools = JSONArray()
                    val funcDecl = JSONObject()
                    funcDecl.put("name", "desktop")
                    funcDecl.put("description", "Perform actions on Android screen")
                    val params = JSONObject()
                    params.put("type", "object")
                    val props = JSONObject()
                    val stepsSchema = JSONObject()
                    stepsSchema.put("type", "array")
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
                    funcDecl.put("parameters", params)
                    tools.put(funcDecl)
                    jsonBody.put("tools", tools)
                }

                val generationConfig = JSONObject()
                generationConfig.put("temperature", request.temperature)
                generationConfig.put("maxOutputTokens", request.maxTokens)
                jsonBody.put("generationConfig", generationConfig)

                val url = "$baseUrl/models/$model:generateContent?key=$apiKey"
                val response = postJson(url, jsonBody.toString(), apiKey)
                val body = readBody(response)
                response.close()

                if (!response.isSuccessful) {
                    AIResponse.Error(message = "Gemini error: $body")
                } else {
                    val resp = JSONObject(body)
                    val candidates = resp.getJSONArray("candidates")
                    val candidate = candidates.getJSONObject(0)
                    val content = candidate.getJSONObject("content")
                    val parts = content.getJSONArray("parts")
                    val part = parts.getJSONObject(0)
                    val text = part.optString("text", "")

                    // Check for function calls
                    if (part.has("functionCall")) {
                        val fc = part.getJSONObject("functionCall")
                        val args = JSONObject(fc.optString("args", "{}"))
                        val stepsArr = args.optJSONArray("steps")
                        if (stepsArr != null) {
                            val steps = mutableListOf<AIToolStep>()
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
                            AIResponse.Action(steps = steps.toList())
                        } else {
                            AIResponse.Text(text = text)
                        }
                    } else {
                        AIResponse.Text(text = text)
                    }
                }
            } catch (e: Exception) {
                AIResponse.Error(message = "Gemini failed: ${e.message}")
            }
        }
    }

    override suspend fun listModels(apiKey: String, baseUrl: String?): List<String> {
        return defaultModels
    }

    override suspend fun validateKey(apiKey: String, baseUrl: String?): Boolean {
        return withContext(Dispatchers.IO) {
            try {
                val url = (baseUrl ?: "https://generativelanguage.googleapis.com/v1beta") + "/models?key=$apiKey"
                val request = okhttp3.Request.Builder().url(url).get().build()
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
