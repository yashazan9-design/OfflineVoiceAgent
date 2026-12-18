package com.voiceagent.offline.brain

import java.util.Locale

/**
 * Ultra-fast (< 5ms) Offline Hinglish + English Command Parser.
 * Falls back to OfflineLlmRouter (FunctionGemma / LiteRT-LM) when configured.
 */
class CommandParser(
    private val llmRouter: OfflineLlmRouter = StubOfflineLlmRouter()
) {

    fun parse(rawInput: String): AgentAction {
        val text = rawInput.trim()
        if (text.isEmpty()) return AgentAction.Unknown(rawInput)
        val lower = text.lowercase(Locale.ROOT)

        // 1. WhatsApp Message
        // Examples:
        // "WhatsApp pe Rahul ko bhejo main 5 minute mein aa raha hoon"
        // "Send WhatsApp to Mom hello how are you"
        parseWhatsApp(text, lower)?.let { return it }

        // 2. Phone Call
        // Examples: "Papa ko call lagao", "Call Rahul", "9876543210 pe call karo"
        parseCall(text, lower)?.let { return it }

        // 3. Alarm
        // Examples: "Subah 6 baje alarm laga do", "Set alarm 7:30 am", "Shaam 5:15 baje alarm"
        parseAlarm(lower)?.let { return it }

        // 4. Reminder
        // Examples: "Reminder laga do dawai lena hai", "Remind me to pay bill"
        parseReminder(text, lower)?.let { return it }

        // 5. Torch / Flashlight
        if (lower.contains("torch") || lower.contains("flashlight") || lower.contains("light")) {
            if (lower.contains("on") || lower.contains("chalu") || lower.contains("jala")) {
                return AgentAction.ToggleTorch(true)
            }
            if (lower.contains("off") || lower.contains("band") || lower.contains("bujha")) {
                return AgentAction.ToggleTorch(false)
            }
        }

        // 6. Volume Control
        if (lower.contains("volume") || lower.contains("aawaz") || lower.contains("awaz") || lower.contains("sound")) {
            return when {
                lower.contains("mute") || lower.contains("silent") || lower.contains("band") ->
                    AgentAction.AdjustVolume(VolumeDirection.MUTE)
                lower.contains("kam") || lower.contains("down") || lower.contains("slow") || lower.contains("neeche") ->
                    AgentAction.AdjustVolume(VolumeDirection.DOWN)
                else ->
                    AgentAction.AdjustVolume(VolumeDirection.UP)
            }
        }

        // 7. Settings Panels (Wi-Fi, Bluetooth, Brightness/Display)
        if (lower.contains("wifi") || lower.contains("wi-fi")) {
            return AgentAction.OpenSettings(SettingsSection.WIFI)
        }
        if (lower.contains("bluetooth")) {
            return AgentAction.OpenSettings(SettingsSection.BLUETOOTH)
        }
        if (lower.contains("brightness") || lower.contains("display settings")) {
            return AgentAction.OpenSettings(SettingsSection.DISPLAY)
        }
        if (lower == "settings" || lower.contains("settings kholo") || lower.contains("open settings")) {
            return AgentAction.OpenSettings(SettingsSection.GENERAL)
        }

        // 8. Screen Navigation
        when {
            lower == "back" || lower.contains("back jao") || lower.contains("peeche jao") || lower.contains("go back") ->
                return AgentAction.SystemNav(NavAction.BACK)
            lower == "home" || lower.contains("home jao") || lower.contains("home screen") || lower.contains("go home") ->
                return AgentAction.SystemNav(NavAction.HOME)
            lower.contains("recent apps") || lower.contains("recents") ->
                return AgentAction.SystemNav(NavAction.RECENTS)
            lower.contains("notification") ->
                return AgentAction.SystemNav(NavAction.NOTIFICATIONS)
        }

        // 9. Screen Scroll
        if (lower.contains("scroll")) {
            return if (lower.contains("up") || lower.contains("upar")) {
                AgentAction.ScrollScreen(ScrollDirection.UP)
            } else {
                AgentAction.ScrollScreen(ScrollDirection.DOWN)
            }
        }

        // 10. Screen Tap by Text
        // Examples: "Send par tap karo", "Tap Login", "Click Play"
        parseTap(text, lower)?.let { return it }

        // 11. Type Text into Focused Field
        // Examples: "Type hello friend", "Likho main aa raha hoon"
        parseType(text, lower)?.let { return it }

        // 12. Open Any App
        // Examples: "YouTube kholo", "Open Instagram", "Camera chalu karo"
        parseOpenApp(text, lower)?.let { return it }

        // 13. Fallback to On-Device FunctionGemma / LiteRT-LM if loaded
        if (llmRouter.isReady()) {
            llmRouter.inferAction(text)?.let { return it }
        }

        return AgentAction.Unknown(text)
    }

    private fun parseWhatsApp(text: String, lower: String): AgentAction.SendWhatsApp? {
        if (!lower.contains("whatsapp")) return null

        // Pattern 1 (Hinglish): "whatsapp pe/par <name> ko bhejo/likho/message <msg>"
        val hinglish = Regex(
            """whatsapp\s+(?:pe|par|me|mein)?\s*(.+?)\s+ko\s+(?:message\s+)?(?:bhejo|likho|send\s+karo|bolo)\s+(.+)""",
            RegexOption.IGNORE_CASE
        ).find(text)
        if (hinglish != null) {
            return AgentAction.SendWhatsApp(
                contactOrNumber = hinglish.groupValues[1].trim(),
                message = hinglish.groupValues[2].trim()
            )
        }

        // Pattern 2 (English): "send whatsapp to <name> saying/message <msg>" or "whatsapp <name> <msg>"
        val english = Regex(
            """(?:send\s+)?whatsapp\s+(?:message\s+)?(?:to\s+)?(\S+)\s+(?:saying\s+|that\s+)?(.+)""",
            RegexOption.IGNORE_CASE
        ).find(text)
        if (english != null) {
            return AgentAction.SendWhatsApp(
                contactOrNumber = english.groupValues[1].trim(),
                message = english.groupValues[2].trim()
            )
        }
        return null
    }

    private fun parseCall(text: String, lower: String): AgentAction.MakeCall? {
        if (!lower.contains("call") && !lower.contains("phone lagao") && !lower.contains("dial")) return null

        // Hinglish: "<name> ko call lagao/karo"
        val hinglish = Regex(
            """(.+?)\s+(?:ko|pe|par)\s+(?:call|phone)\s*(?:lagao|karo|milao|laga\s+do)?""",
            RegexOption.IGNORE_CASE
        ).find(text)
        if (hinglish != null) {
            val target = hinglish.groupValues[1].trim()
            if (target.isNotEmpty()) return AgentAction.MakeCall(target)
        }

        // English: "call <name>" / "dial <number>"
        val english = Regex(
            """(?:call|dial)\s+(.+)""",
            RegexOption.IGNORE_CASE
        ).find(text)
        if (english != null) {
            val target = english.groupValues[1]
                .replace(Regex("""\s+(karo|lagao|laga\s+do)$""", RegexOption.IGNORE_CASE), "")
                .trim()
            if (target.isNotEmpty()) return AgentAction.MakeCall(target)
        }
        return null
    }

    private fun parseAlarm(lower: String): AgentAction.SetAlarm? {
        if (!lower.contains("alarm")) return null

        val timeMatch = Regex("""(\d{1,2})(?::(\d{2}))?\s*(am|pm|baje)?""").find(lower) ?: return null
        var hour = timeMatch.groupValues[1].toIntOrNull() ?: return null
        val minute = timeMatch.groupValues[2].toIntOrNull() ?: 0
        val suffix = timeMatch.groupValues[3]

        val isEvening = suffix == "pm" || lower.contains("shaam") || lower.contains("raat") || lower.contains("dopahar")
        val isMorning = suffix == "am" || lower.contains("subah")

        if (isEvening && hour in 1..11) hour += 12
        if (isMorning && hour == 12) hour = 0
        if (hour !in 0..23 || minute !in 0..59) return null

        return AgentAction.SetAlarm(hour24 = hour, minute = minute)
    }

    private fun parseReminder(text: String, lower: String): AgentAction.SetReminder? {
        if (!lower.contains("remind")) return null
        val cleaned = text.replace(
            Regex("""^(?:set\s+a\s+|set\s+)?(?:reminder|remind\s+me)(?:\s+laga\s+do|\s+to|\s+ki)?\s*""", RegexOption.IGNORE_CASE),
            ""
        ).trim()
        return if (cleaned.isNotEmpty()) AgentAction.SetReminder(cleaned) else null
    }

    private fun parseTap(text: String, lower: String): AgentAction.TapOnScreen? {
        if (!lower.contains("tap") && !lower.contains("click") && !lower.contains("dabao")) return null

        val hinglish = Regex("""(.+?)\s+(?:par|pe)\s+(?:tap|click)\s*(?:karo)?""", RegexOption.IGNORE_CASE).find(text)
        if (hinglish != null) return AgentAction.TapOnScreen(hinglish.groupValues[1].trim())

        val dabao = Regex("""(.+?)\s+dabao""", RegexOption.IGNORE_CASE).find(text)
        if (dabao != null) return AgentAction.TapOnScreen(dabao.groupValues[1].trim())

        val english = Regex("""(?:tap|click)\s+(?:on\s+)?(.+)""", RegexOption.IGNORE_CASE).find(text)
        if (english != null) return AgentAction.TapOnScreen(english.groupValues[1].trim())

        return null
    }

    private fun parseType(text: String, lower: String): AgentAction.TypeText? {
        val match = Regex("""^(?:type|likho|write)\s+(.+)""", RegexOption.IGNORE_CASE).find(text)
        return match?.let { AgentAction.TypeText(it.groupValues[1].trim()) }
    }

    private fun parseOpenApp(text: String, lower: String): AgentAction.OpenApp? {
        val hinglish = Regex("""(.+?)\s+(?:kholo|khol\s+do|chalu\s+karo|open\s+karo)$""", RegexOption.IGNORE_CASE).find(text)
        if (hinglish != null) return AgentAction.OpenApp(hinglish.groupValues[1].trim())

        val english = Regex("""^(?:open|launch|start)\s+(.+)""", RegexOption.IGNORE_CASE).find(text)
        if (english != null) return AgentAction.OpenApp(english.groupValues[1].trim())

        return null
    }
}
