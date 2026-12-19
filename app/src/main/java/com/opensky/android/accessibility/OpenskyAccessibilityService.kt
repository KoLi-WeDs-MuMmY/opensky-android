package com.opensky.android.accessibility

import android.accessibilityservice.AccessibilityService
import android.accessibilityservice.GestureDescription
import android.accessibilityservice.GestureDescription.Builder
import android.accessibilityservice.GestureDescription.StrokeDescription
import android.annotation.SuppressLint
import android.app.PendingIntent
import android.content.Intent
import android.graphics.Path
import android.os.Handler
import android.os.HandlerThread
import android.os.Looper
import android.os.SystemClock
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo
import android.view.accessibility.AccessibilityWindowInfo
import android.view.accessibility.CaptionStyle
import android.view.accessibility.GestureResultCallback
import android.view.accessibility.IAccessibilityServiceConnection
import android.view.accessibility.TouchExplorationState
import android.view.accessibility.IAccessibilityInteractionListener
import android.view.accessibility.IAccessibilityInteractionChannel
import android.view.accessibility.KeyEvent
import android.view.accessibility.AccessibilityRecord
import java.util.concurrent.ConcurrentHashMap

class OpenskyAccessibilityService : AccessibilityService() {

    companion {
        @Volatile var instance: OpenskyAccessibilityService? = null
    }

    private val nodeCache = ConcurrentHashMap<String, AccessibilityNodeInfo>()

    override fun onCreate() {
        super.onCreate()
        instance = this
    }

    override fun onDestroy() {
        instance = null
        nodeCache.clear()
        super.onDestroy()
    }

    override fun onServiceConnected() {
        super.onServiceConnected()
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent) {
        // Screen content changes are observed here
    }

    override fun onInterrupt() {}

    /** Root window node of the currently focused window */
    fun getRootNode(): AccessibilityNodeInfo? {
        return rootInActiveWindow
    }

    /** Find all clickable nodes matching text (case-insensitive contains) */
    fun findClickableByText(root: AccessibilityNodeInfo?, query: String): List<AccessibilityNodeInfo> {
        val results = mutableListOf<AccessibilityNodeInfo>()
        if (root == null) return results
        val q = query.lowercase()
        collectMatches(root, q, results)
        return results
    }

    private fun collectMatches(node: AccessibilityNodeInfo, query: String, results: MutableList<AccessibilityNodeInfo>) {
        if (node == null) return
        val text = (node.text ?: "").lowercase()
        val contentDesc = (node.contentDescription ?: "").lowercase()
        val isClickable = node.isClickable || node.actionList.any { it.id == AccessibilityNodeInfo.ACTION_CLICK }
        if (isClickable && (text.contains(query) || contentDesc.contains(query))) {
            results.add(node)
        }
        for (i in 0 until node.childCount) {
            collectMatches(node.getChild(i), query, results)
        }
    }

    /** Click a node by its bounds in screen coordinates */
    fun clickNode(node: AccessibilityNodeInfo): Boolean {
        val bounds = android.graphics.Rect()
        node.getBoundsInScreen(bounds)
        val cx = bounds.centerX()
        val cy = bounds.centerY()
        return clickAt(cx, cy)
    }

    /** Click at screen coordinates */
    fun clickAt(x: Float, y: Float): Boolean {
        val path = Path().apply { moveTo(x, y) }
        val stroke = StrokeDescription(path, 0, 100, null)
        val gesture = Builder().addStroke(stroke).build()
        return dispatchGesture(gesture, object : GestureResultCallback() {
            override fun onCompleted(gestureResult: android.os.Bundle?) {}
            override fun onCancelled(gestureResult: android.os.Bundle?) {}
        }, null)
    }

    /** Scroll at coordinates */
    fun scrollAt(x: Float, y: Float, dy: Int): Boolean {
        val path = Path().apply { moveTo(x, y) }
        val stroke = StrokeDescription(path, 0, 300, null)
        val gesture = Builder().addStroke(stroke).build()
        // Use accessibility gesture for scroll — dispatch as scroll action on the node at point
        val node = rootInActiveWindow
        val target = findNodeAt(node, x, y)
        val result = if (target != null) {
            target.performAction(AccessibilityNodeInfo.ACTION_SCROLL_FORWARD)
        } else false
        target?.recycle()
        node?.recycle()
        return result
    }

    /** Set text on an editable node */
    fun setText(node: AccessibilityNodeInfo, text: String): Boolean {
        return node.performAction(AccessibilityNodeInfo.ACTION_FOCUS) && node.performAction(AccessibilityNodeInfo.ACTION_SET_TEXT, android.os.Bundle().apply {
            putCharSequence(AccessibilityNodeInfo.ACTION_ARGUMENT_SET_TEXT_CHARSEQUENCE, text)
        })
    }

    /** Open an app by package name */
    fun openApp(packageName: String): Boolean {
        val pm = packageManager
        val intent = pm.getLaunchIntentForPackage(packageName)
        if (intent != null) {
            intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
            startActivity(intent)
            return true
        }
        return false
    }

    /** Open a URL */
    fun openUrl(url: String): Boolean {
        val intent = Intent(Intent.ACTION_VIEW, android.net.Uri.parse(url))
        intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        startActivity(intent)
        return true
    }

    private fun findNodeAt(root: AccessibilityNodeInfo?, x: Float, y: Float): AccessibilityNodeInfo? {
        if (root == null) return null
        return findNodeAtRecursive(root, x, y)
    }

    private fun findNodeAtRecursive(node: AccessibilityNodeInfo, x: Float, y: Float): AccessibilityNodeInfo? {
        val bounds = android.graphics.Rect()
        node.getBoundsInScreen(bounds)
        if (bounds.contains(x.toInt(), y.toInt())) {
            for (i in 0 until node.childCount) {
                val child = node.getChild(i) ?: continue
                val childResult = findNodeAtRecursive(child, x, y)
                if (childResult != null) return childResult
            }
            return node
        }
        return null
    }

    /** Capture a text snapshot of the screen for AI context */
    fun captureScreenText(): String {
        val root = rootInActiveWindow ?: return ""
        val sb = StringBuilder()
        collectText(root, sb, 0)
        return sb.toString()
    }

    private fun collectText(node: AccessibilityNodeInfo, sb: StringBuilder, depth: Int) {
        if (node == null) return
        val text = node.text?.trim() ?: ""
        val desc = node.contentDescription?.trim() ?: ""
        val meaningful = if (text.isNotBlank()) text else if (desc.isNotBlank()) desc else ""
        if (meaningful.isNotBlank() && (node.isClickable || node.isEditable || depth <= 2)) {
            sb.append("  ".repeat(depth.coerceAtMost(10)))
            sb.append(meaningful)
            sb.append("\n")
        }
        for (i in 0 until node.childCount) {
            collectText(node.getChild(i), sb, depth + 1)
        }
    }

    /** Get the focused window title */
    fun getFocusedWindowTitle(): String? {
        val windows = windowIds
        if (windows.isEmpty()) return null
        for (id in windows) {
            val window = getWindow(id)
            if (window?.focused == true) {
                return window.title
            }
        }
        return null
    }
}
