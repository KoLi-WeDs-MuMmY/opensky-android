package com.opensky.android.command

import com.opensky.android.ai.AIAction

data class ParsedCommand(
    val action: String,
    val text: String = "",
    val x: Int = -1,
    val y: Int = -1,
    val w: Int = -1,
    val h: Int = -1,
    val dy: Int = 0,
    val seconds: Int = 0,
    val effect: String = "none",
    val raw: String = ""
)

data class AIToolStep(
    val action: String,
    val effect: String,
    val text: String? = null,
    val x: Int? = null,
    val y: Int? = null,
    val w: Int? = null,
    val h: Int? = null,
    val dy: Int? = null,
    val seconds: Int? = null
)

object CommandParser {

    private val appNames = listOf(
        "calendar", "mail", "calculator", "notes", "files", "browser",
        "settings", "music", "camera", "spotify", "chrome", "slack",
        "textedit", "notepad"
    )

    private val folders = listOf("desktop", "downloads", "documents", "pictures", "videos")

    private val aliases = mapOf(
        "safari" to "browser",
        "web browser" to "browser",
        "default browser" to "browser",
        "google chrome" to "chrome",
        "microsoft edge" to "edge",
        "microsoft word" to "word",
        "microsoft excel" to "excel",
        "microsoft teams" to "teams",
        "visual studio code" to "vscode",
        "vs code" to "vscode",
        "finder" to "files",
        "file explorer" to "files",
        "system settings" to "settings",
        "system preferences" to "settings",
        "photo booth" to "camera",
        "apple music" to "music"
    )

    private val chordPattern = Regex("""^(?:(?:primary|ctrl|alt|shift|meta)\s*\+\s*){0,4}(?:[a-z0-9,./=\[\]-]|space|enter|tab|escape|backspace|delete|home|end|left|right|up|down|pageup|pagedown)$""")

    private val aliasKeys = mapOf(
        "control" to "ctrl", "ctl" to "ctrl", "cmd" to "primary", "command" to "primary",
        "win" to "meta", "windows" to "meta", "super" to "meta", "os" to "meta", "gui" to "meta",
        "option" to "alt", "opt" to "alt", "return" to "enter", "cr" to "enter",
        "esc" to "escape", "del" to "delete", "bs" to "backspace",
        "spacebar" to "space", "space bar" to "space",
        "arrowup" to "up", "arrow_up" to "up", "arrow up" to "up",
        "arrowdown" to "down", "arrow_down" to "down", "arrow down" to "down",
        "arrowleft" to "left", "arrow_left" to "left", "arrow left" to "left",
        "arrowright" to "right", "arrow_right" to "right", "arrow right" to "right",
        "pgup" to "pageup", "page_up" to "pageup", "page up" to "pageup",
        "prior" to "pageup", "pgdn" to "pagedown", "page_down" to "pagedown",
        "page down" to "pagedown", "next" to "pagedown",
        "equal" to "=", "equals" to "=",
        "minus" to "-", "dash" to "-", "hyphen" to "-",
        "comma" to ",", "period" to ".", "dot" to ".",
        "slash" to "/", "forwardslash" to "/",
        "bracketleft" to "[", "leftbracket" to "[",
        "bracketright" to "]", "rightbracket" to "]"
    )

    fun parse(input: String, language: String = "auto", platform: String = "android"): ParsedCommand {
        val text = spoken(input)
        return local(text, language, platform)
    }

    private fun spoken(input: String): String {
        var text = input.trim().lowercase()
        text = text.replace(Regex("""^(?:hey,?\s+)?open sky,?\s+""", RegexOption.IGNORE_CASE), "")
        text = text.replace(Regex("""^(?:please,?\s+)?(?:can|could)\s+you\s+""", RegexOption.IGNORE_CASE), "")
        text = text.replace(Regex("""^please,?\s+""", RegexOption.IGNORE_CASE), "")
        text = text.replace(Regex("""[.!?]+$"""), "").trim().replace(Regex("""\s+"""), " ")
        return text.replace(Regex(""",? please$"""), "")
    }

    private fun local(input: String, language: String, platform: String): ParsedCommand {
        val trimmed = input.trimStart()
        val typeMatch = Regex("""^type ([\s\S]+)$""").find(trimmed)
        if (typeMatch != null && typeMatch.groupValues[1].isNotBlank()) {
            return ParsedCommand("type", text = typeMatch.groupValues[1].trim(), raw = input)
        }
        val labelMatch = Regex("""^label ([\s\S]+)$""").find(input.trim())
        if (labelMatch != null) {
            return ParsedCommand("label", text = labelMatch.groupValues[1], x = 500, y = 400, raw = input)
        }

        if (chineseCommands(language)) {
            val arrow = Regex("""^按下?向([左右上下])[键鍵][。！.!]?$""").find(input.trim())
            if (arrow != null) {
                val dir = when (arrow.groupValues[1]) {
                    "左" -> "left"
                    "右" -> "right"
                    "上" -> "up"
                    "下" -> "down"
                    else -> "left"
                }
                return ParsedCommand("press", text = dir, raw = input)
            }
        }

        val textLower = text
        val openMatch = Regex("""^open (?:up )?(?:(?:my|the) )?([a-z ]+?)(?: (app|folder))?$""").find(textLower)
        if (openMatch != null) {
            val name = appName(openMatch.groupValues[1])
            val kind = openMatch.groupValues[2]
            if ((kind != "app" && folders.contains(name)) ||
                (kind != "folder" && (appNames.contains(name) || androidWindowsApps.contains(name)))) {
                return ParsedCommand("open", text = name, raw = input)
            }
        }

        val shortcut = shortcut(text, platform)
        if (shortcut != null) return shortcut

        val keyRegex = Regex("""^press ([\s\S]+)$""")
        val spaced = input.trim().replace(Regex("""\s+"""), " ")
        for (candidate in listOf(input.trim(), withoutCommandPrefix(spaced), textLower)) {
            val chord = keyRegex.find(candidate)
            if (chord != null) {
                val press = normalizeShortcut(chord.groupValues[1])
                if (chordPattern.matches(press)) {
                    return ParsedCommand("press", text = press, raw = input)
                }
            }
        }

        if (textLower == "click") return ParsedCommand("click", raw = input)

        val recordMatch = Regex("""^record (\d+)(?: seconds?)?$""").find(textLower)
        if (recordMatch != null) {
            return ParsedCommand("record", seconds = recordMatch.groupValues[1].toInt(), raw = input)
        }

        return quickCommand(input, language)
    }

    private fun appName(text: String): String {
        val name = text.trim().lowercase()
            .replace(Regex("""\s+"""), " ")
            .replace(Regex("""\.app$"""), "")
        return aliases[name] ?: name
    }

    private fun normalizeShortcut(value: String): String {
        return value.lowercase()
            .replace(Regex("""\s+"""), " ")
            .trim()
            .replace(Regex("""\s*\+\s*"""), "+")
            .split("+")
            .map { part -> aliasKeys[part] ?: part }
            .joinToString("+")
    }

    private fun withoutCommandPrefix(input: String): String {
        return input
            .replace(Regex("""^(?:hey,?\s+)?open sky,?\s+""", RegexOption.IGNORE_CASE), "")
            .replace(Regex("""^(?:please,?\s+)?(?:can|could)\s+you\s+""", RegexOption.IGNORE_CASE), "")
            .replace(Regex("""^please,?\s+""", RegexOption.IGNORE_CASE), "")
    }

    private fun shortcut(text: String, platform: String): ParsedCommand? {
        val chords = mapOf(
            "primary+c" to AIToolStep("copy_region", "none"),
            "primary+v" to AIToolStep("paste", "none"),
            "primary+a" to AIToolStep("press", "none", text = "primary+a"),
            "primary+z" to AIToolStep("press", "none", text = "primary+z"),
            "primary+tab" to AIToolStep("press", "none", text = "primary+tab"),
            "escape" to AIToolStep("press", "none", text = "escape"),
            "enter" to AIToolStep("press", "none", text = "enter"),
            "space" to AIToolStep("press", "none", text = "space")
        )
        val step = chords[text]
        if (step != null) {
            return ParsedCommand(
                action = step.action,
                text = step.text ?: "",
                effect = step.effect,
                raw = text
            )
        }
        return null
    }

    private val androidWindowsApps = listOf("calculator", "notepad", "files", "browser", "settings")

    private fun chineseCommands(language: String): Boolean {
        return listOf("auto", "zh", "zh-Hans", "zh-Hant").contains(language)
    }

    private fun quickCommand(input: String, language: String): ParsedCommand {
        // Fallback: treat as free-form AI request
        return ParsedCommand(action = "ask", text = input, effect = "none", raw = input)
    }

    fun toAISteps(parsed: ParsedCommand): List<AIToolStep> {
        return when (parsed.action) {
            "open" -> listOf(AIToolStep("open", "none", text = parsed.text))
            "click" -> listOf(AIToolStep("click", "none"))
            "type" -> listOf(AIToolStep("type", "none", text = parsed.text))
            "scroll" -> listOf(AIToolStep("scroll", "none", dy = parsed.dy))
            "press" -> listOf(AIToolStep("press", "none", text = parsed.text))
            "label" -> listOf(AIToolStep("label", "none", text = parsed.text, x = parsed.x, y = parsed.y))
            "record" -> listOf(AIToolStep("record", "none", seconds = parsed.seconds))
            else -> emptyList()
        }
    }
}
