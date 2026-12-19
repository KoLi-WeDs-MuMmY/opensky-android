package com.opensky.android.ui

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Bundle
import android.provider.Settings
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.lifecycleScope
import com.opensky.android.OpenskyApplication
import com.opensky.android.accessibility.OpenskyAccessibilityService
import com.opensky.android.ai.AIResponse
import com.opensky.android.ai.AIToolStep
import com.opensky.android.ai.AIEngine
import com.opensky.android.ai.AIMessage
import com.opensky.android.command.CommandParser
import com.opensky.android.command.ParsedCommand
import com.opensky.android.voice.VoiceController
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

class BarScreenActivity : ComponentActivity() {

    private val app: OpenskyApplication by lazy { application as OpenskyApplication }
    private val aiEngine by lazy { AIEngine(applicationContext) }
    private val voiceController by lazy { VoiceController(applicationContext) }

    private var isProcessing by mutableStateOf(false)
    private var isListening by mutableStateOf(false)
    private var reply by mutableStateOf("")

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            OpenskyTheme {
                BarUI(
                    isProcessing = isProcessing,
                    isListening = isListening,
                    reply = reply,
                    onSend = { text -> processRequest(text) },
                    onListen = { toggleListening() },
                    onSettings = {
                        startActivity(Intent(this@BarScreenActivity, SettingsScreen::class.java))
                    },
                )
            }
        }
    }

    private fun processRequest(text: String) {
        if (text.isBlank() || isProcessing) return
        isProcessing = true
        reply = ""
        lifecycleScope.launch {
            try {
                val parsed = CommandParser.parse(text, language = "en", platform = "android")
                if (parsed.action != "ask") {
                    executeLocal(parsed)
                    return@launch
                }
                val settings = app.settings.settingsFlow().first()
                aiEngine.configure(settings)
                val screenText = OpenskyAccessibilityService.instance?.captureScreenText().orEmpty()
                val messages = listOf(
                    AIMessage(
                        "system",
                        """
                        You are Opensky, an AI agent for Android. You control apps by producing desktop tool calls.
                        Available actions: open (app name), click, type (text), scroll (dy), press (key combo), label (text at x,y), record (seconds).
                        Coordinates are 0-1000. Effects: none, pay, delete, send, move, run, agree (ask user first).
                        Screen text:
                        $screenText
                        """.trimIndent(),
                    ),
                    AIMessage("user", text),
                )
                when (val response = aiEngine.request(messages, lifecycleScope)) {
                    is AIResponse.Action -> executeAISteps(response.steps)
                    is AIResponse.Text -> reply = response.text
                    is AIResponse.Error -> reply = response.message
                }
            } catch (e: Exception) {
                reply = e.message ?: "Something went wrong"
            } finally {
                isProcessing = false
            }
        }
    }

    private fun executeLocal(parsed: ParsedCommand) {
        val accessibility = OpenskyAccessibilityService.instance
        when (parsed.action) {
            "open" -> {
                reply = when {
                    accessibility == null -> "Accessibility service not enabled"
                    accessibility.openApp(parsed.text) -> "Opened ${parsed.text}"
                    accessibility.openUrl("https://${parsed.text}.com") -> "Opened ${parsed.text} in browser"
                    else -> "Could not open ${parsed.text}"
                }
            }
            "type" -> {
                reply = if (accessibility?.typeIntoFocused(parsed.text) == true) {
                    "Typed: ${parsed.text}"
                } else {
                    "No editable field focused. Tap a text field first, then type again."
                }
            }
            else -> reply = "Command: ${parsed.action} ${parsed.text}".trim()
        }
    }

    private suspend fun executeAISteps(steps: List<AIToolStep>) {
        val accessibility = OpenskyAccessibilityService.instance
        if (accessibility == null) {
            reply = "Accessibility service not enabled"
            return
        }
        val metrics = resources.displayMetrics
        val width = metrics.widthPixels.toFloat()
        val height = metrics.heightPixels.toFloat()
        val log = StringBuilder()
        for (step in steps) {
            when (step.action) {
                "open" -> {
                    val name = step.text.orEmpty()
                    if (accessibility.openApp(name)) log.append("Opened $name\n")
                    else if (accessibility.openUrl("https://$name.com")) log.append("Opened $name in browser\n")
                    else log.append("Could not open $name\n")
                }
                "click" -> {
                    val x = (step.x ?: 500) / 1000f * width
                    val y = (step.y ?: 500) / 1000f * height
                    accessibility.clickAt(x, y)
                    log.append("Clicked\n")
                }
                "scroll" -> {
                    accessibility.scrollAt(width / 2f, height / 2f, step.dy ?: 0)
                    log.append("Scrolled\n")
                }
                "type" -> {
                    val text = step.text.orEmpty()
                    if (accessibility.typeIntoFocused(text)) log.append("Typed: $text\n")
                    else log.append("No editable field focused\n")
                }
                else -> log.append("${step.action} ${step.text.orEmpty()}\n")
            }
            kotlinx.coroutines.delay(300)
            reply = log.toString().trim()
        }
    }

    private fun toggleListening() {
        if (isListening) {
            voiceController.stopListening()
            isListening = false
            return
        }
        if (checkSelfPermission(Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) {
            requestPermissions(arrayOf(Manifest.permission.RECORD_AUDIO), REQUEST_MICROPHONE)
            return
        }
        val started = voiceController.startListening(
            language = "en-US",
            onResult = { result ->
                isListening = false
                voiceController.stopListening()
                processRequest(result)
            },
            onError = { error ->
                isListening = false
                reply = error
            },
        )
        if (started) {
            isListening = true
        } else {
            reply = "Speech recognition not available"
        }
    }

    private fun showToast(text: String) {
        Toast.makeText(this, text, Toast.LENGTH_LONG).show()
    }

    @Suppress("unused")
    private fun requestAccessibility() {
        startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))
    }

    private companion object {
        const val REQUEST_MICROPHONE = 1002
    }
}

@Composable
fun BarUI(
    isProcessing: Boolean,
    isListening: Boolean,
    reply: String,
    onSend: (String) -> Unit,
    onListen: () -> Unit,
    onSettings: () -> Unit,
) {
    var text by remember { mutableStateOf("") }

    fun submit() {
        if (text.isNotBlank()) {
            onSend(text)
            text = ""
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .padding(16.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            val statusColor = when {
                isListening -> Color(0xFF22D3EE)
                isProcessing -> Color(0xFFF59E0B)
                else -> Color(0xFF94A3B8)
            }
            Box(
                modifier = Modifier
                    .size(8.dp)
                    .clip(CircleShape)
                    .background(statusColor),
            )
            Text(
                text = when {
                    isListening -> "Listening…"
                    isProcessing -> "Working…"
                    else -> "Ready"
                },
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                fontSize = 14.sp,
                modifier = Modifier.padding(start = 8.dp),
            )
        }

        Spacer(modifier = Modifier.height(12.dp))

        OutlinedTextField(
            value = text,
            onValueChange = { text = it },
            label = { Text(text = "Type or say what you want…") },
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(12.dp)),
            singleLine = false,
            maxLines = 4,
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send),
            keyboardActions = KeyboardActions(onSend = { submit() }),
        )

        if (reply.isNotBlank()) {
            Spacer(modifier = Modifier.height(12.dp))
            Text(
                text = reply,
                color = MaterialTheme.colorScheme.onSurface,
                fontSize = 15.sp,
                lineHeight = 20.sp,
            )
        }

        Spacer(modifier = Modifier.height(12.dp))

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Button(
                onClick = onListen,
                modifier = Modifier.weight(1f),
                colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.primary),
            ) {
                Text(text = if (isListening) "Stop" else "Listen")
            }
            Button(
                onClick = { submit() },
                modifier = Modifier.weight(1f),
                enabled = text.isNotBlank() && !isProcessing,
            ) {
                Text(text = "Send")
            }
            OutlinedButton(
                onClick = onSettings,
                modifier = Modifier.weight(1f),
            ) {
                Text(text = "Settings")
            }
        }
    }
}
