package com.opensky.android.ai

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.withContext
import kotlinx.coroutines.Dispatchers
import org.json.JSONObject
import org.json.JSONArray

class ClaudeProvider : BaseAIProvider() {
    override val id = "claude"
    override val name = "Claude (Anthropic)"
    override val requiresApiKey = true
    override val defaultModels = listOf(
        "claude-3-5-sonnet-20241022",
        "claude-3-5-haiku-20241022",
        "claude-3-opus-20240229",
        "claude-sonnet-4-20250514"
    )
    override val supportsVision = true
    override val supportsLive = false

    private var apiKey = ""
    private var model = "claude-3-5-sonnet-20241022"
    private var baseUrl = "https://api.anthropic.com/v1"

    override suspend fun configure(apiKey: String, baseUrl: String?, model: String) {
        this.apiKey = apiKey
        this.model = model
        this.baseUrl = baseUrl ?: "https://api.anthropic.com/v1"
    }

    override suspend fun complete(request: AIRequest, scope: CoroutineScope): AIResponse {
        return withContext(Dispatchers.IO) {
            try {
                val jsonBody = JSONObject()
                jsonBody.put("model", model)
                jsonBody.put("max_tokens", request.maxTokens)
                jsonBody.put("temperature", request.temperature)
                jsonBody.put("system", "You are Opensky, an Android AI agent. You can control the screen by producing desktop tool calls.")

                val messages = JSONArray()
                for (msg in request.messages) {
                    val msgObj = JSONObject()
                    msgObj.put("role", msg.role)
                    val contentArr = JSONArray()
                    val contentObj = JSONObject()
                    contentObj.put("type", "text")
                    contentObj.put("text", msg.content)
                    contentArr.put(contentObj)
                    msgObj.put("content", contentArr)
                    messages.put(msgObj)
                }
                jsonBody.put("messages", messages)

                if (request.useTools) {
                    val tools = JSONArray()
                    val desktopTool = JSONObject()
                    desktopTool.put("name", "desktop")
                    desktopTool.put("description", "Perform actions on Android screen")
                    val inputSchema = JSONObject()
                    inputSchema.put("type", "object")
                    inputSchema.put("required", JSONArray().listOf("steps"))
                    val props = JSONObject()
                    val stepsSchema = JSONObject()
                    stepsSchema.put("type", "array")
                    stepsSchema.put("maxItems", 8)
                    val itemsSchema = JSONObject()
                    itemsSchema.put("type", "object")
                    itemsSchema.put("required", JSONArray().listOf("action", "effect"))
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
                    inputSchema.put("properties", props)
                    desktopTool.put("input_schema", inputSchema)
                    tools.put(desktopTool)
                    jsonBody.put("tools", tools)
                }

                val response = postJson("$baseUrl/messages", jsonBody.toString(), apiKey)
                val body = readBody(response)
                response.close()

                if (!response.isSuccessful) {
                    AIResponse.Error(message = "Claude error: $body")
                } else {
                    val resp = JSONObject(body)
                    val content = resp.getJSONArray("content")
                    for (i in 0 until content.length()) {
                        val block = content.getJSONObject(i)
                        if (block.getString("type") == "tool_use") {
                            val tool = block.getJSONObject("input")
                            val stepsArr = tool.getJSONArray("steps")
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
                            return@withContext AIResponse.Action(steps = steps.toList())
                        }
                    }
                    val textBlock = content.getJSONObject(0)
                    AIResponse.Text(text = textBlock.optString("text", ""))
                }
            } catch (e: Exception) {
                AIResponse.Error(message = "Claude failed: ${e.message}")
            }
        }
    }

    override suspend fun listModels(apiKey: String, baseUrl: String?): List<String> {
        return defaultModels
    }

    override suspend fun validateKey(apiKey: String, baseUrl: String?): Boolean {
        return withContext(Dispatchers.IO) {
            try {
                val url = (baseUrl ?: "https://api.anthropic.com/v1") + "/models"
                val request = okhttp3.Request.Builder().url(url)
                    .header("x-api-key", apiKey)
                    .header("anthropic-version", "2023-06-01")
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
