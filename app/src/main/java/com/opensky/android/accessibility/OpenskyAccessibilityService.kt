package com.opensky.android.accessibility

import android.accessibilityservice.AccessibilityService
import android.accessibilityservice.GestureDescription
import android.content.Intent
import android.content.pm.ApplicationInfo
import android.content.pm.PackageManager
import android.graphics.Path
import android.graphics.Rect
import android.os.Bundle
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo
import java.util.Locale

class OpenskyAccessibilityService : AccessibilityService() {

    companion object {
        @Volatile
        var instance: OpenskyAccessibilityService? = null
            private set
    }

    override fun onCreate() {
        super.onCreate()
        instance = this
    }

    override fun onDestroy() {
        if (instance === this) instance = null
        super.onDestroy()
    }

    override fun onServiceConnected() {
        super.onServiceConnected()
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        // Screen changes are observed on demand via rootInActiveWindow.
    }

    override fun onInterrupt() {}

    fun getRootNode(): AccessibilityNodeInfo? = rootInActiveWindow

    fun findClickableByText(root: AccessibilityNodeInfo?, query: String): List<AccessibilityNodeInfo> {
        val results = mutableListOf<AccessibilityNodeInfo>()
        if (root == null) return results
        collectMatches(root, query.lowercase(Locale.ROOT), results)
        return results
    }

    private fun collectMatches(node: AccessibilityNodeInfo, query: String, results: MutableList<AccessibilityNodeInfo>) {
        val text = node.text?.toString()?.lowercase(Locale.ROOT) ?: ""
        val desc = node.contentDescription?.toString()?.lowercase(Locale.ROOT) ?: ""
        val isClickable = node.isClickable ||
            node.actionList.any { it.id == AccessibilityNodeInfo.ACTION_CLICK }
        if (isClickable && (text.contains(query) || desc.contains(query))) {
            results.add(node)
        }
        for (i in 0 until node.childCount) {
            node.getChild(i)?.let { collectMatches(it, query, results) }
        }
    }

    fun clickNode(node: AccessibilityNodeInfo): Boolean {
        val bounds = Rect()
        node.getBoundsInScreen(bounds)
        return clickAt(bounds.centerX().toFloat(), bounds.centerY().toFloat())
    }

    fun clickAt(x: Float, y: Float): Boolean {
        val path = Path().apply { moveTo(x, y) }
        val stroke = GestureDescription.StrokeDescription(path, 0L, 100L, false)
        val gesture = GestureDescription.Builder().addStroke(stroke).build()
        return dispatchGesture(gesture, null, null)
    }

    fun scrollAt(x: Float, y: Float, dy: Int): Boolean {
        val root = rootInActiveWindow ?: return false
        val target = findNodeAt(root, x, y) ?: return false
        val action = if (dy >= 0) {
            AccessibilityNodeInfo.ACTION_SCROLL_FORWARD
        } else {
            AccessibilityNodeInfo.ACTION_SCROLL_BACKWARD
        }
        return target.performAction(action)
    }

    /** Type into the currently focused editable node, or the first editable node. */
    fun typeIntoFocused(text: String): Boolean {
        val root = rootInActiveWindow ?: return false
        var focused: AccessibilityNodeInfo? = null
        var firstEditable: AccessibilityNodeInfo? = null
        fun visit(node: AccessibilityNodeInfo) {
            if (node.isEditable) {
                if (firstEditable == null) firstEditable = node
                if (node.isFocused && focused == null) focused = node
            }
            for (i in 0 until node.childCount) {
                node.getChild(i)?.let { visit(it) }
            }
        }
        visit(root)
        val target = focused ?: firstEditable ?: return false
        return setText(target, text)
    }

    fun setText(node: AccessibilityNodeInfo, text: String): Boolean {
        val args = Bundle().apply {
            putCharSequence(AccessibilityNodeInfo.ACTION_ARGUMENT_SET_TEXT_CHARSEQUENCE, text)
        }
        return node.performAction(AccessibilityNodeInfo.ACTION_FOCUS) &&
            node.performAction(AccessibilityNodeInfo.ACTION_SET_TEXT, args)
    }

    /** Open by package name, or by user-visible app label (e.g. "chrome"). */
    fun openApp(nameOrPackage: String): Boolean {
        val pm = packageManager
        findLaunchablePackage(pm, nameOrPackage)?.let { pkg ->
            val intent = pm.getLaunchIntentForPackage(pkg)
            if (intent != null) {
                intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
                startActivity(intent)
                return true
            }
        }
        return false
    }

    private fun findLaunchablePackage(pm: PackageManager, input: String): String? {
        pm.getLaunchIntentForPackage(input)?.let { return input }
        val wanted = input.trim().lowercase(Locale.ROOT)
        if (wanted.isEmpty()) return null
        val apps = pm.getInstalledApplications(PackageManager.GET_META_DATA)
        var best: ApplicationInfo? = null
        var bestScore = Int.MAX_VALUE
        for (app in apps) {
            val label = pm.getApplicationLabel(app).toString().lowercase(Locale.ROOT)
            val pkg = app.packageName.lowercase(Locale.ROOT)
            val score = when {
                label == wanted || pkg == wanted -> 0
                label.startsWith(wanted) || pkg.startsWith(wanted) -> 1
                label.contains(wanted) || pkg.contains(wanted) -> 2
                else -> Int.MAX_VALUE
            }
            if (score < bestScore && pm.getLaunchIntentForPackage(app.packageName) != null) {
                best = app
                bestScore = score
                if (score == 0) break
            }
        }
        return best?.packageName
    }

    fun openUrl(url: String): Boolean {
        val intent = Intent(Intent.ACTION_VIEW, android.net.Uri.parse(url))
        intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        return try {
            startActivity(intent)
            true
        } catch (e: Exception) {
            false
        }
    }

    private fun findNodeAt(root: AccessibilityNodeInfo, x: Float, y: Float): AccessibilityNodeInfo? {
        val bounds = Rect()
        root.getBoundsInScreen(bounds)
        if (!bounds.contains(x.toInt(), y.toInt())) return null
        for (i in 0 until root.childCount) {
            val child = root.getChild(i) ?: continue
            findNodeAt(child, x, y)?.let { return it }
        }
        return root
    }

    fun captureScreenText(): String {
        val root = rootInActiveWindow ?: return ""
        val sb = StringBuilder()
        collectText(root, sb, 0)
        return sb.toString()
    }

    private fun collectText(node: AccessibilityNodeInfo, sb: StringBuilder, depth: Int) {
        val text = node.text?.toString()?.trim().orEmpty()
        val desc = node.contentDescription?.toString()?.trim().orEmpty()
        val meaningful = text.ifBlank { desc }
        if (meaningful.isNotBlank() && (node.isClickable || node.isEditable || depth <= 2)) {
            sb.append("  ".repeat(depth.coerceAtMost(10)))
            sb.append(meaningful)
            sb.append('\n')
        }
        for (i in 0 until node.childCount) {
            node.getChild(i)?.let { collectText(it, sb, depth + 1) }
        }
    }

    fun getFocusedWindowTitle(): String? {
        for (window in windows) {
            if (window.isFocused) return window.title?.toString()
        }
        return null
    }
}
