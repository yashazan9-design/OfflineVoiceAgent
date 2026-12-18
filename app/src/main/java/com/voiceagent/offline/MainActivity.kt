package com.voiceagent.offline

import android.Manifest
import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import com.voiceagent.offline.brain.CommandParser
import com.voiceagent.offline.executor.PhoneActionExecutor
import com.voiceagent.offline.service.AgentAccessibilityService
import com.voiceagent.offline.service.VoiceListeningService

class MainActivity : ComponentActivity() {

    private lateinit var parser: CommandParser
    private lateinit var executor: PhoneActionExecutor

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        parser = CommandParser()
        executor = PhoneActionExecutor(this)

        setContent {
            MaterialTheme {
                Surface(modifier = Modifier.fillMaxSize()) {
                    VoiceAgentDashboard(parser = parser, executor = executor)
                }
            }
        }
    }

    override fun onDestroy() {
        executor.shutdown()
        super.onDestroy()
    }
}

@Composable
fun VoiceAgentDashboard(
    parser: CommandParser,
    executor: PhoneActionExecutor
) {
    val context = LocalContext.current
    val isListening by VoiceListeningService.isRunning.collectAsState()
    val lastTranscript by VoiceListeningService.lastTranscript.collectAsState()
    val lastStatus by VoiceListeningService.lastStatus.collectAsState()

    var manualCommand by remember { mutableStateOf("") }
    var manualFeedback by remember { mutableStateOf("") }
    var accessibilityEnabled by remember { mutableStateOf(AgentAccessibilityService.isConnected()) }

    val requiredPermissions = remember {
        buildList {
            add(Manifest.permission.RECORD_AUDIO)
            add(Manifest.permission.CALL_PHONE)
            add(Manifest.permission.READ_CONTACTS)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                add(Manifest.permission.POST_NOTIFICATIONS)
            }
        }.toTypedArray()
    }

    val permissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions()
    ) { /* Permissions updated */ }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(20.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        Text(
            text = "OfflineVoiceAgent",
            style = MaterialTheme.typography.headlineMedium,
            fontWeight = FontWeight.Bold
        )
        Text(
            text = "100% Offline Voice Control — Calls, WhatsApp, Alarms, Settings & Screen Tap",
            style = MaterialTheme.typography.bodyMedium
        )

        // Setup Controls
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            OutlinedButton(
                onClick = { permissionLauncher.launch(requiredPermissions) },
                modifier = Modifier.weight(1f)
            ) {
                Text("1. Permissions")
            }
            OutlinedButton(
                onClick = {
                    context.startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))
                    accessibilityEnabled = AgentAccessibilityService.isConnected()
                },
                modifier = Modifier.weight(1f)
            ) {
                Text(if (accessibilityEnabled) "Accessibility: ON" else "2. Accessibility")
            }
        }

        // Main Voice Toggle Button
        Button(
            onClick = {
                val serviceIntent = Intent(context, VoiceListeningService::class.java)
                if (isListening) {
                    context.stopService(serviceIntent)
                } else {
                    ContextCompat.startForegroundService(context, serviceIntent)
                }
            },
            modifier = Modifier
                .fillMaxWidth()
                .height(56.dp),
            colors = ButtonDefaults.buttonColors(
                containerColor = if (isListening) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary
            )
        ) {
            Text(
                text = if (isListening) "Stop Voice Agent" else "Start Offline Voice Agent",
                style = MaterialTheme.typography.titleMedium
            )
        }

        // Live Status Card
        Card(modifier = Modifier.fillMaxWidth()) {
            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text("Status: $lastStatus", fontWeight = FontWeight.SemiBold)
                Text("Last Heard: ${lastTranscript.ifBlank { "—" }}")
                if (manualFeedback.isNotBlank()) {
                    Text("Test Output: $manualFeedback", color = MaterialTheme.colorScheme.primary)
                }
            }
        }

        // Quick Text Command Tester (Test any Hinglish command immediately)
        OutlinedTextField(
            value = manualCommand,
            onValueChange = { manualCommand = it },
            label = { Text("Command test karein (e.g. Torch on karo)") },
            modifier = Modifier.fillMaxWidth(),
            singleLine = true
        )

        Button(
            onClick = {
                if (manualCommand.isNotBlank()) {
                    val action = parser.parse(manualCommand)
                    manualFeedback = executor.execute(action)
                }
            },
            modifier = Modifier.align(Alignment.End)
        ) {
            Text("Run Command")
        }

        Text(
            text = "Try commands:\n• Papa ko call lagao\n• WhatsApp pe Rahul ko bhejo main aa raha hoon\n• Subah 6 baje alarm laga do\n• Torch on karo / Volume kam karo\n• YouTube kholo / Send par tap karo / Neeche scroll karo",
            style = MaterialTheme.typography.bodySmall
        )
    }
}
