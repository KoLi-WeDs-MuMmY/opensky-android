package com.opensky.android

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Bundle
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat
import com.opensky.android.accessibility.OpenskyAccessibilityService

class MainActivity : ComponentActivity() {

    private val app: OpenskyApplication by lazy { application as OpenskyApplication }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        // Request permissions and then launch the bar
        requestNeededPermissions()
    }

    private fun requestNeededPermissions() {
        val perms = mutableListOf<String>()
        if (ContextCompat.checkSelfPermission(this, Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) {
            perms.add(Manifest.permission.RECORD_AUDIO)
        }
        if (ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) {
            perms.add(Manifest.permission.POST_NOTIFICATIONS)
        }
        if (perms.isNotEmpty()) {
            ActivityCompat.requestPermissions(this, perms.toTypedArray(), 2001)
        } else {
            launchBar()
        }
    }

    override fun onRequestPermissionsResult(requestCode: Int, permissions: Array<out String>, grantResults: IntArray) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        if (requestCode == 2001) {
            launchBar()
        }
    }

    private fun launchBar() {
        // Check accessibility
        val accessibilityEnabled = isAccessibilityEnabled()
        if (!accessibilityEnabled) {
            // Prompt user to enable accessibility
            androidx.appcompat.app.AlertDialog.Builder(this)
                .setTitle(R.string.permission_accessibility_title)
                .setMessage(R.string.permission_accessibility_message)
                .setPositiveButton(R.string.button_settings) { _, _ ->
                    val intent = android.content.Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)
                    startActivity(intent)
                    launchBar()
                }
                .setNegativeButton(R.string.button_cancel) { _, _ ->
                    launchBar() // proceed anyway
                }
                .show()
        } else {
            startActivity(Intent(this, com.opensky.android.ui.BarScreenActivity::class.java))
        }
    }

    private fun isAccessibilityEnabled(): Boolean {
        val manager = getSystemService(android.content.Context.ACCESSIBILITY_SERVICE) as android.view.accessibility.AccessibilityManager
        val services = manager.getEnabledAccessibilityServiceList(android.view.accessibility.AccessibilityServiceInfo.FEEDBACK_ALL_MASK)
        return services.any { it.id == "${packageName}/.accessibility.OpenskyAccessibilityService" }
    }
}
