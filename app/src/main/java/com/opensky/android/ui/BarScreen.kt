package com.opensky.android

import android.app.Activity
import android.app.AlertDialog
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.provider.Settings
import android.view.WindowManager
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.Border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.collectAsState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.drawscope.drawShadow
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.softwareKeyboardController
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardOptions
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.opensky.android.accessibility.OpenskyAccessibilityService
import com.opensky.android.ai.AIEngine
import com.opensky.android.ai.AIResponse
import com.opensky.android.command.CommandParser
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import com.opensky.android.voice.VoiceController
import org.json.JSONObject

class BarScreenActivity : ComponentActivity() {

    private val app: OpenskyApplication by lazy { application as OpenskyApplication }
    private val aiEngine = AIEngine(applicationContext)
    private val voiceController = VoiceController(applicationContext)
    private var textValue = ""
    private var isProcessing = false
    private var isListening = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.addFlags(
            WindowManager.LayoutParams.FLAG_SHOW_WHEN_LOCKED or
                WindowManager.LayoutParams.FLAG_TURN_SCREEN_ON or
                WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON or
                WindowManager.LayoutParams.FLAG_FULLSCREEN
        )
        setContent {
            OpenskyTheme {
                BarUI(
                    onSend = { text ->
                        textValue = text
                        processRequest(text)
                    },
                    onListen = {
                        toggleListening()
                    },
                    onStop = {
                        voiceController.stopListening()
                        isListening = false
                    },
                    onSettings = {
                        val intent = Intent(this@BarScreenActivity, com.opensky.android.ui.SettingsScreen::class.java)
                        startActivity(intent)
                    },
                    onAccessibilityNeeded = {
                        requestAccessibility()
                    },
                    onMicrophoneNeeded = {
                        requestMicrophone()
                    },
                    isProcessing = isProcessing,
                    isListening = isListening,
                    onProcessingChange = { isProcessing = it },
                    onListeningChange = { isListening = it },
                )
            }
        }
    }

    private fun processRequest(text: String) {
        val scope = CoroutineScope(Dispatchers.Main)
        scope.launch {
            // 1. Try local command parsing
            val parsed = CommandParser.parse(text, language = "en", platform = "android")
            if (parsed.action != "ask") {
                executeLocal(parsed)
                return@launch
            }

            // 2. Otherwise, capture screen and ask AI
            val screenText = com.opensky.android.accessibility.OpenskyAccessibilityService.instance
                ?.captureScreenText() ?: ""

            val messages = listOf(
                com.opensky.android.ai.AIMessage("system", """You are Opensky, an AI agent for Android. You control apps by producing desktop tool calls.
Available actions: open (app name), click, type (text), scroll (dy), press (key combo), label (text at x,y), record (seconds).
Coordinates are 0-1000. Effects: none, pay, delete, send, move, run, agree (ask user first).
Screen text: $screenText"""),
                com.opensky.android.ai.AIMessage("user", text)
            )

            val response = aiEngine.request(messages, scope)
            when (response) {
                is AIResponse.Action -> executeAISteps(response.steps)
                is AIResponse.Text -> showReply(response.text)
                is AIResponse.Error -> showError(response.message)
            }
        }
    }

    private fun executeLocal(parsed: com.opensky.android.command.ParsedCommand) {
        val scope = CoroutineScope(Dispatchers.Main)
        scope.launch {
            val accessibility = OpenskyAccessibilityService.instance
            when (parsed.action) {
                "open" -> {
                    if (accessibility != null) {
                        val opened = accessibility.openApp(parsed.text)
                        if (!opened) {
                            // Try as URL
                            accessibility.openUrl("https://${parsed.text}.com")
                        }
                        showReply("Opened ${parsed.text}")
                    } else {
                        showError("Accessibility service not enabled")
                    }
                }
                "click" -> {
                    // Click at center of screen or last known position
                    showReply("Click - please specify what to click")
                }
                "type" -> {
                    showReply("Type: ${parsed.text}")
                }
                else -> showReply("Command: ${parsed.action}")
            }
        }
    }

    private fun executeAISteps(steps: List<com.opensky.android.ai.AIToolStep>) {
        val scope = CoroutineScope(Dispatchers.Main)
        scope.launch {
            val accessibility = OpenskyAccessibilityService.instance
            if (accessibility == null) {
                showError("Accessibility service not enabled")
                return@launch
            }

            for (step in steps) {
                when (step.action) {
                    "open" -> {
                        val appName = step.text ?: ""
                        if (accessibility.openApp(appName)) {
                            showReply("Opened $appName")
                        } else {
                            accessibility.openUrl("https://$appName.com")
                        }
                    }
                    "click" -> {
                        val x = step.x ?: 500
                        val y = step.y ?: 500
                        accessibility.clickAt(x.toFloat(), y.toFloat())
                    }
                    "type" -> {
                        showReply("Type: ${step.text ?: ""}")
                    }
                    "scroll" -> {
                        val dy = step.dy ?: 0
                        accessibility.scrollAt(500f, 500f, dy)
                    }
                    "press" -> {
                        showReply("Press: ${step.text ?: ""}")
                    }
                    "label" -> {
                        showReply("Label: ${step.text ?: ""}")
                    }
                    "record" -> {
                        showReply("Record: ${step.seconds ?: 0}s")
                    }
                }
                // Small delay between steps
                withContext(Dispatchers.Main) {
                    kotlinx.coroutines.delay(300)
                }
            }
        }
    }

    private fun toggleListening() {
        if (isListening) {
            voiceController.stopListening()
            isListening = false
        } else {
            val granted = android.content.pm.PackageManager.PERMISSION_GRANTED
            val perm = checkSelfPermission(android.Manifest.permission.RECORD_AUDIO)
            if (perm != granted) {
                requestPermissions(arrayOf(android.Manifest.permission.RECORD_AUDIO), 1002)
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
                    showError(error)
                }
            )
            if (started) {
                isListening = true
            } else {
                showError("Speech recognition not available")
            }
        }
    }

    private fun showReply(text: String) {
        runOnUiThread {
            Toast.makeText(this, text, Toast.LENGTH_LONG).show()
        }
    }

    private fun showError(text: String) {
        runOnUiThread {
            Toast.makeText(this, text, Toast.LENGTH_LONG).show()
        }
    }

    private fun requestAccessibility() {
        val intent = Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)
        startActivity(intent)
    }

    private fun requestMicrophone() {
        requestPermissions(arrayOf(android.Manifest.permission.RECORD_AUDIO), 1002)
    }
}

@Composable
fun BarUI(
    onSend: (String) -> Unit,
    onListen: () -> Unit,
    onStop: () -> Unit,
    onSettings: () -> Unit,
    onAccessibilityNeeded: () -> Unit,
    onMicrophoneNeeded: () -> Unit,
    isProcessing: Boolean,
    isListening: Boolean,
    onProcessingChange: (Boolean) -> Unit,
    onListeningChange: (Boolean) -> Unit,
) {
    var text by remember { mutableStateOf("") }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0xFF0B0C10))
            .padding(16.dp)
    ) {
        // Status row
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            val statusColor = if (isListening) Color(0xFF22D3EE) else if (isProcessing) Color(0xFFF59E0B) else Color(0xFF94A3B8)
            Box(
                modifier = Modifier
                    .size(8.dp)
                    .clip(CircleShape)
                    .background(statusColor)
            )
            Text(
                text = if (isListening) "Listening…" else if (isProcessing) "Working…" else "Ready",
                style = TextStyle(
                    color = Color(0xFF94A3B8),
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Medium
                ),
                modifier = Modifier.padding(start = 8.dp)
            )
        }

        Spacer(modifier = Modifier.height(12.dp))

        // Input field
        OutlinedTextField(
            value = text,
            onValueChange = { text = it },
            label = { Text(text = "Type or say what you want…") },
            modifier = Modifier
                .fillMaxWidth()
                .height(56.dp)
                .background(Color(0xFF11131A))
                .clip(RoundedCornerShape(12.dp)),
            singleLine = false,
            maxLines = 4,
            keyboardOptions = KeyboardOptions(imeAction = androidx.compose.ui.text.input.ImeAction.Send),
            keyboardActions = KeyboardActions(onEnter = {
                if (text.isNotBlank()) {
                    onSend(text)
                    text = ""
                }
            })
        )

        Spacer(modifier = Modifier.height(12.dp))

        // Action buttons
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            FilledButton(
                onClick = { onListen() },
                modifier = Modifier.weight(1f),
                colors = ButtonDefaults.buttonColors(
                    containerColor = Color(0xFF6366F1)
                )
            ) {
                IconButtonContent(icon = "\u25A0", label = if (isListening) "Stop" else "Listen")
            }

            OutlinedButton(
                onClick = { onSettings() },
                modifier = Modifier.weight(1f)
            ) {
                Text("Settings")
            }
        }
    }
}

@Composable
private fun IconButtonContent(icon: String, label: String) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(text = icon, style = TextStyle(fontSize = 16.sp))
        Text(text = label, style = TextStyle(fontSize = 14.sp, fontWeight = FontWeight.Medium))
    }
}
