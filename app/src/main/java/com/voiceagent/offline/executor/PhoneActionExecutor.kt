package com.voiceagent.offline.executor

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.hardware.camera2.CameraManager
import android.media.AudioManager
import android.net.Uri
import android.provider.AlarmClock
import android.provider.ContactsContract
import android.provider.Settings
import android.speech.tts.TextToSpeech
import androidx.core.content.ContextCompat
import com.voiceagent.offline.brain.*
import com.voiceagent.offline.service.AgentAccessibilityService
import java.net.URLEncoder
import java.util.Locale

/**
 * Executes parsed AgentActions on the Android device and speaks brief confirmation offline via TTS.
 */
class PhoneActionExecutor(private val context: Context) {

    private var tts: TextToSpeech? = null
    private var ttsReady = false

    init {
        tts = TextToSpeech(context.applicationContext) { status ->
            if (status == TextToSpeech.SUCCESS) {
                val hiLocale = Locale("hi", "IN")
                val res = tts?.setLanguage(hiLocale)
                if (res == TextToSpeech.LANG_MISSING_DATA || res == TextToSpeech.LANG_NOT_SUPPORTED) {
                    tts?.language = Locale.US
                }
                ttsReady = true
            }
        }
    }

    fun speak(message: String) {
        if (ttsReady) {
            tts?.speak(message, TextToSpeech.QUEUE_FLUSH, null, "agent_reply")
        }
    }

    fun shutdown() {
        tts?.stop()
        tts?.shutdown()
    }

    fun execute(action: AgentAction): String {
        val result = when (action) {
            is AgentAction.MakeCall -> handleCall(action.contactOrNumber)
            is AgentAction.SendWhatsApp -> handleWhatsApp(action.contactOrNumber, action.message)
            is AgentAction.SetAlarm -> handleSetAlarm(action.hour24, action.minute, action.label)
            is AgentAction.SetReminder -> handleSetReminder(action.text)
            is AgentAction.ToggleTorch -> handleTorch(action.enable)
            is AgentAction.AdjustVolume -> handleVolume(action.direction)
            is AgentAction.OpenSettings -> handleSettings(action.section)
            is AgentAction.OpenApp -> handleOpenApp(action.appName)
            is AgentAction.TapOnScreen -> handleTap(action.targetText)
            is AgentAction.TypeText -> handleType(action.text)
            is AgentAction.ScrollScreen -> handleScroll(action.direction)
            is AgentAction.SystemNav -> handleSystemNav(action.navAction)
            is AgentAction.Unknown -> "Command samajh nahi aaya: ${action.rawCommand}"
        }
        speak(result)
        return result
    }

    private fun handleCall(contactOrNumber: String): String {
        val number = resolvePhoneNumber(contactOrNumber)
            ?: return "$contactOrNumber ka number contacts mein nahi mila."

        val hasCallPerm = ContextCompat.checkSelfPermission(
            context, Manifest.permission.CALL_PHONE
        ) == PackageManager.PERMISSION_GRANTED

        val intent = Intent(
            if (hasCallPerm) Intent.ACTION_CALL else Intent.ACTION_DIAL,
            Uri.parse("tel:$number")
        ).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(intent)
        return "$contactOrNumber ko call laga raha hoon."
    }

    private fun handleWhatsApp(contactOrNumber: String, message: String): String {
        val rawNumber = resolvePhoneNumber(contactOrNumber)
            ?: return "$contactOrNumber ka number contacts mein nahi mila."

        // Normalize to digits with default India country code (+91) if 10 digits
        val digitsOnly = rawNumber.filter { it.isDigit() }
        val intlDigits = if (digitsOnly.length == 10) "91$digitsOnly" else digitsOnly
        val encodedMsg = URLEncoder.encode(message, "UTF-8")

        val uri = Uri.parse("https://api.whatsapp.com/send?phone=$intlDigits&text=$encodedMsg")
        val intent = Intent(Intent.ACTION_VIEW, uri).apply {
            setPackage("com.whatsapp")
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }

        return try {
            context.startActivity(intent)
            val service = AgentAccessibilityService.instance
            if (service != null) {
                service.scheduleWhatsAppSendClick(delayMs = 1700L)
                "$contactOrNumber ko WhatsApp message bhej raha hoon."
            } else {
                "WhatsApp khol diya hai. Auto-send ke liye Accessibility Service on karein."
            }
        } catch (e: Exception) {
            "WhatsApp installed nahi mila."
        }
    }

    private fun handleSetAlarm(hour24: Int, minute: Int, label: String): String {
        val intent = Intent(AlarmClock.ACTION_SET_ALARM).apply {
            putExtra(AlarmClock.EXTRA_HOUR, hour24)
            putExtra(AlarmClock.EXTRA_MINUTES, minute)
            putExtra(AlarmClock.EXTRA_MESSAGE, label)
            putExtra(AlarmClock.EXTRA_SKIP_UI, true)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(intent)
        val formatted = String.format(Locale.ROOT, "%02d:%02d", hour24, minute)
        return "$formatted ka alarm laga diya hai."
    }

    private fun handleSetReminder(text: String): String {
        val intent = Intent(AlarmClock.ACTION_SET_TIMER).apply {
            putExtra(AlarmClock.EXTRA_MESSAGE, text)
            putExtra(AlarmClock.EXTRA_LENGTH, 60)
            putExtra(AlarmClock.EXTRA_SKIP_UI, false)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        return try {
            context.startActivity(intent)
            "Reminder set karne ke liye screen khol di hai: $text"
        } catch (e: Exception) {
            "Reminder set nahi ho paya."
        }
    }

    private fun handleTorch(enable: Boolean): String {
        return try {
            val camManager = context.getSystemService(Context.CAMERA_SERVICE) as CameraManager
            val cameraId = camManager.cameraIdList.firstOrNull() ?: return "Flashlight nahi mili."
            camManager.setTorchMode(cameraId, enable)
            if (enable) "Torch on kar diya hai." else "Torch band kar diya hai."
        } catch (e: Exception) {
            "Torch control fail hua: ${e.message}"
        }
    }

    private fun handleVolume(direction: VolumeDirection): String {
        val audio = context.getSystemService(Context.AUDIO_SERVICE) as AudioManager
        when (direction) {
            VolumeDirection.UP -> audio.adjustStreamVolume(
                AudioManager.STREAM_MUSIC, AudioManager.ADJUST_RAISE, AudioManager.FLAG_SHOW_UI
            )
            VolumeDirection.DOWN -> audio.adjustStreamVolume(
                AudioManager.STREAM_MUSIC, AudioManager.ADJUST_LOWER, AudioManager.FLAG_SHOW_UI
            )
            VolumeDirection.MUTE -> audio.adjustStreamVolume(
                AudioManager.STREAM_MUSIC, AudioManager.ADJUST_MUTE, AudioManager.FLAG_SHOW_UI
            )
        }
        return when (direction) {
            VolumeDirection.UP -> "Volume badha diya."
            VolumeDirection.DOWN -> "Volume kam kar diya."
            VolumeDirection.MUTE -> "Phone mute kar diya."
        }
    }

    private fun handleSettings(section: SettingsSection): String {
        val action = when (section) {
            SettingsSection.WIFI -> Settings.Panel.ACTION_INTERNET_CONNECTIVITY
            SettingsSection.BLUETOOTH -> Settings.ACTION_BLUETOOTH_SETTINGS
            SettingsSection.DISPLAY -> Settings.ACTION_DISPLAY_SETTINGS
            SettingsSection.GENERAL -> Settings.ACTION_SETTINGS
        }
        val intent = Intent(action).apply { addFlags(Intent.FLAG_ACTIVITY_NEW_TASK) }
        context.startActivity(intent)
        return "${section.name.lowercase()} settings khol di hain."
    }

    private fun handleOpenApp(appName: String): String {
        val pm = context.packageManager
        val query = appName.lowercase(Locale.ROOT)
        val apps = pm.getInstalledApplications(PackageManager.GET_META_DATA)
        val matched = apps.firstOrNull { appInfo ->
            val label = pm.getApplicationLabel(appInfo).toString().lowercase(Locale.ROOT)
            label == query || label.contains(query)
        } ?: return "$appName app phone mein nahi mila."

        val launchIntent = pm.getLaunchIntentForPackage(matched.packageName)
            ?: return "$appName open nahi ho sakta."
        launchIntent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        context.startActivity(launchIntent)
        return "$appName khol raha hoon."
    }

    private fun handleTap(targetText: String): String {
        val service = AgentAccessibilityService.instance
            ?: return "Accessibility Service on nahi hai."
        val ok = service.tapByText(targetText)
        return if (ok) "$targetText par tap kar diya." else "Screen par $targetText nahi mila."
    }

    private fun handleType(text: String): String {
        val service = AgentAccessibilityService.instance
            ?: return "Accessibility Service on nahi hai."
        val ok = service.typeIntoFocusedField(text)
        return if (ok) "Likha diya: $text" else "Koi text box select nahi hai."
    }

    private fun handleScroll(direction: ScrollDirection): String {
        val service = AgentAccessibilityService.instance
            ?: return "Accessibility Service on nahi hai."
        service.scrollScreen(direction)
        return if (direction == ScrollDirection.DOWN) "Neeche scroll kiya." else "Upar scroll kiya."
    }

    private fun handleSystemNav(navAction: NavAction): String {
        val service = AgentAccessibilityService.instance
            ?: return "Accessibility Service on nahi hai."
        service.performSystemNav(navAction)
        return "Done."
    }

    private fun resolvePhoneNumber(contactOrNumber: String): String? {
        val cleanedDigits = contactOrNumber.filter { it.isDigit() || it == '+' }
        if (cleanedDigits.count { it.isDigit() } >= 7) {
            return cleanedDigits
        }

        val hasContactsPerm = ContextCompat.checkSelfPermission(
            context, Manifest.permission.READ_CONTACTS
        ) == PackageManager.PERMISSION_GRANTED
        if (!hasContactsPerm) return null

        val projection = arrayOf(
            ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME,
            ContactsContract.CommonDataKinds.Phone.NUMBER
        )
        val selection = "${ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME} LIKE ?"
        val selectionArgs = arrayOf("%$contactOrNumber%")

        context.contentResolver.query(
            ContactsContract.CommonDataKinds.Phone.CONTENT_URI,
            projection,
            selection,
            selectionArgs,
            null
        )?.use { cursor ->
            if (cursor.moveToFirst()) {
                val numIndex = cursor.getColumnIndex(ContactsContract.CommonDataKinds.Phone.NUMBER)
                if (numIndex >= 0) return cursor.getString(numIndex)
            }
        }
        return null
    }
}
