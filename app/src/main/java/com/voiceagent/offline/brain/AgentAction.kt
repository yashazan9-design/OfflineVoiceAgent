package com.voiceagent.offline.brain

/**
 * Structured actions that the offline brain produces and PhoneActionExecutor runs.
 */
sealed class AgentAction {
    data class MakeCall(val contactOrNumber: String) : AgentAction()
    data class SendWhatsApp(val contactOrNumber: String, val message: String) : AgentAction()
    data class SetAlarm(val hour24: Int, val minute: Int, val label: String = "Voice Alarm") : AgentAction()
    data class SetReminder(val text: String) : AgentAction()
    data class ToggleTorch(val enable: Boolean) : AgentAction()
    data class AdjustVolume(val direction: VolumeDirection) : AgentAction()
    data class OpenSettings(val section: SettingsSection) : AgentAction()
    data class OpenApp(val appName: String) : AgentAction()
    data class TapOnScreen(val targetText: String) : AgentAction()
    data class TypeText(val text: String) : AgentAction()
    data class ScrollScreen(val direction: ScrollDirection) : AgentAction()
    data class SystemNav(val navAction: NavAction) : AgentAction()
    data class Unknown(val rawCommand: String) : AgentAction()
}

enum class VolumeDirection { UP, DOWN, MUTE }
enum class SettingsSection { WIFI, BLUETOOTH, DISPLAY, GENERAL }
enum class ScrollDirection { UP, DOWN }
enum class NavAction { BACK, HOME, RECENTS, NOTIFICATIONS }
