package com.opensky.android.ui

import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import com.opensky.android.OpenskyApplication
import com.opensky.android.ai.AIEngine
import com.opensky.android.settings.SettingsStore
import kotlinx.coroutines.launch

class SettingsScreen : ComponentActivity() {

    private val app: OpenskyApplication by lazy { application as OpenskyApplication }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            OpenskyTheme {
                SettingsContent(settingsAvailable = app.settings)
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun SettingsContent(settingsAvailable: com.opensky.android.settings.SettingsManager) {
    val store by settingsAvailable.settingsFlow().collectAsState(initial = SettingsStore())
    val scope = rememberCoroutineScope()
    val context = LocalContext.current
    val engine = remember { AIEngine(context.applicationContext) }

    var model by remember(store.model) { mutableStateOf(store.model) }
    var apiKey by remember(store.apiKey) { mutableStateOf(store.apiKey) }
    var baseUrl by remember(store.baseUrl) { mutableStateOf(store.baseUrl) }
    var voiceLanguage by remember(store.voiceLanguage) { mutableStateOf(store.voiceLanguage) }

    Scaffold(
        topBar = { TopAppBar(title = { Text(text = "Settings") }) },
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(padding)
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            SectionTitle(text = "AI provider")
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                engine.availableProviders().forEach { (id, name) ->
                    AssistChip(
                        onClick = {
                            scope.launch {
                                settingsAvailable.update { it.copy(provider = id) }
                            }
                        },
                        label = { Text(text = if (store.provider == id) "● $name" else name) },
                    )
                }
            }

            OutlinedTextField(
                value = model,
                onValueChange = { model = it },
                label = { Text(text = "Model") },
                supportingText = { Text(text = "Blank = provider default. Tap a chip above, then type a model name if needed.") },
                modifier = Modifier.fillMaxWidth(),
                singleLine = true,
            )
            OutlinedTextField(
                value = apiKey,
                onValueChange = { apiKey = it },
                label = { Text(text = "API key") },
                visualTransformation = PasswordVisualTransformation(),
                modifier = Modifier.fillMaxWidth(),
                singleLine = true,
            )
            OutlinedTextField(
                value = baseUrl,
                onValueChange = { baseUrl = it },
                label = { Text(text = "Base URL (custom gateway only)") },
                modifier = Modifier.fillMaxWidth(),
                singleLine = true,
            )

            SectionTitle(text = "Voice")
            OutlinedTextField(
                value = voiceLanguage,
                onValueChange = { voiceLanguage = it },
                label = { Text(text = "Voice language (e.g. en-US)") },
                modifier = Modifier.fillMaxWidth(),
                singleLine = true,
            )
            Row(verticalAlignment = Alignment.CenterVertically) {
                Switch(
                    checked = store.autoListen,
                    onCheckedChange = { checked ->
                        scope.launch {
                            settingsAvailable.update { it.copy(autoListen = checked) }
                        }
                    },
                )
                Text(
                    text = "Auto-listen when bar opens",
                    modifier = Modifier.padding(start = 12.dp),
                )
            }

            SectionTitle(text = "Safety")
            Row(verticalAlignment = Alignment.CenterVertically) {
                Switch(
                    checked = store.reviewMode,
                    onCheckedChange = { checked ->
                        scope.launch {
                            settingsAvailable.update { it.copy(reviewMode = checked) }
                        }
                    },
                )
                Text(
                    text = "Ask before acting",
                    modifier = Modifier.padding(start = 12.dp),
                )
            }

            Spacer(modifier = Modifier.height(8.dp))
            Button(
                onClick = {
                    scope.launch {
                        settingsAvailable.update {
                            it.copy(
                                model = model.trim(),
                                apiKey = apiKey.trim(),
                                baseUrl = baseUrl.trim(),
                                voiceLanguage = voiceLanguage.trim().ifBlank { "en" },
                            )
                        }
                        Toast.makeText(context, "Saved", Toast.LENGTH_SHORT).show()
                    }
                },
                modifier = Modifier.fillMaxWidth(),
            ) {
                Text(text = "Save")
            }
        }
    }
}

@Composable
private fun SectionTitle(text: String) {
    Text(
        text = text,
        style = MaterialTheme.typography.titleMedium,
        modifier = Modifier.padding(top = 12.dp, bottom = 4.dp),
    )
}
