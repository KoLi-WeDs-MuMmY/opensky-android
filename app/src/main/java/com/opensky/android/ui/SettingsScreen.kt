package com.opensky.android.settings

import android.app.Activity
import android.content.Intent
import android.os.Bundle
import android.provider.Settings
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.opensky.android.OpenskyApplication
import com.opensky.android.SettingsStore
import com.opensky.android.settings.SettingsKeys
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.editTransform

class SettingsScreen : ComponentActivity() {

    private val app: OpenskyApplication by lazy { application as OpenskyApplication }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.addFlags(WindowManager.LayoutParams.FLAG_SHOW_WHEN_LOCKED)
        setContent {
            MaterialTheme {
                Scaffold(
                    topBar = {
                        TopAppBar(title = { Text(text = "Settings") })
                    }
                ) { padding ->
                    SettingsContent(
                        settings = app.settings,
                        scope = rememberCoroutineScope(),
                        modifier = Modifier.fillMaxSize().padding(padding)
                    )
                }
            }
        }
    }

    private fun rememberCoroutineScope(): CoroutineScope {
        return androidx.compose.runtime.remember { CoroutineScope(Dispatchers.Main) }
    }
}

@Composable
private fun SettingsContent(
    settings: SettingsManager,
    scope: CoroutineScope,
    modifier: Modifier = Modifier
) {
    var store by settings.settingsFlow().collectAsState(initial = SettingsStore())

    LazyColumn(modifier = modifier) {
        item {
            SectionTitle(text = "AI Provider")
        }
        item {
            DropdownMenuItem(
                text = { Text(text = store.provider) },
                onClick = {
                    scope.launch {
                        settings.updateSettings {
                            it.provider = store.provider
                        }
                    }
                }
            )
        }
        // ... more settings items
        item {
            Spacer(modifier = Modifier.height(16.dp))
        }
        item {
            SectionTitle(text = "Voice")
        }
        item {
            Switch(
                checked = store.autoListen,
                onCheckedChange = { checked ->
                    scope.launch {
                        settings.updateSettings { it.autoListen = checked }
                    }
                }
            ) {
                Text(text = "Auto-listen when bar opens")
            }
        }
    }
}

@Composable
private fun SectionTitle(text: String) {
    Text(
        text = text,
        style = MaterialTheme.typography.titleMedium,
        modifier = Modifier.padding(top = 16.dp, start = 16.dp, bottom = 8.dp)
    )
}
