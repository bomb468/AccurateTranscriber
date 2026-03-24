package com.example.accuratetranscriber

import android.Manifest
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Bundle
import android.provider.Settings
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.lifecycle.lifecycleScope
import com.example.accuratetranscriber.ui.theme.AccurateTranscriberTheme
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {
    private lateinit var speechManager: SpeechRecognizerManager
    private lateinit var permissionPrefs: PermissionPrefs
    private var hasRecordAudioPermission by mutableStateOf(false)

    private val requestPermissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { isGranted ->
        hasRecordAudioPermission = isGranted
        if (!isGranted) {
            lifecycleScope.launch {
                permissionPrefs.setHasDeniedPermission(true)
            }
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        speechManager = SpeechRecognizerManager(this)
        permissionPrefs = PermissionPrefs(this)
        
        enableEdgeToEdge()
        setContent {
            val hasDeniedOnce by permissionPrefs.hasDeniedPermission.collectAsState(initial = false)

            AccurateTranscriberTheme {
                if (hasRecordAudioPermission) {
                    TranscriptionScreen(speechManager = speechManager)
                } else {
                    PermissionRequiredScreen(
                        hasDeniedOnce = hasDeniedOnce,
                        onRequestPermission = {
                            requestPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
                        },
                        onOpenSettings = {
                            val intent = Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
                                data = Uri.fromParts("package", packageName, null)
                            }
                            startActivity(intent)
                        }
                    )
                }
            }
        }
    }

    override fun onStart() {
        super.onStart()
        checkPermission()
    }

    private fun checkPermission() {
        hasRecordAudioPermission = ContextCompat.checkSelfPermission(
            this,
            Manifest.permission.RECORD_AUDIO
        ) == PackageManager.PERMISSION_GRANTED
    }

    override fun onDestroy() {
        super.onDestroy()
        speechManager.destroy()
    }
}

@Composable
fun PermissionRequiredScreen(
    hasDeniedOnce: Boolean,
    onRequestPermission: () -> Unit,
    onOpenSettings: () -> Unit
) {
    Scaffold { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .padding(32.dp),
            contentAlignment = Alignment.Center
        ) {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center
            ) {
                Text(
                    text = if (hasDeniedOnce) "Permission Permanently Denied" else "Microphone Access Required",
                    style = MaterialTheme.typography.headlineMedium,
                    fontWeight = FontWeight.Bold,
                    textAlign = TextAlign.Center,
                    color = if (hasDeniedOnce) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurface
                )
                Spacer(modifier = Modifier.height(16.dp))
                Text(
                    text = if (hasDeniedOnce) {
                        "You have previously denied microphone access. Since this is essential for transcription, please enable it in the system settings to use the app."
                    } else {
                        "This app needs microphone access to transcribe your speech. This is essential for the app to function correctly."
                    },
                    style = MaterialTheme.typography.bodyLarge,
                    textAlign = TextAlign.Center
                )
                Spacer(modifier = Modifier.height(32.dp))
                
                if (!hasDeniedOnce) {
                    Button(
                        onClick = onRequestPermission,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text("Grant Permission")
                    }
                    Spacer(modifier = Modifier.height(8.dp))
                }
                
                Button(
                    onClick = onOpenSettings,
                    modifier = Modifier.fillMaxWidth(),
                    colors = if (hasDeniedOnce) ButtonDefaults.buttonColors() else ButtonDefaults.filledTonalButtonColors()
                ) {
                    Text("Open App Settings")
                }
            }
        }
    }
}

@Composable
fun TranscriptionScreen(speechManager: SpeechRecognizerManager) {
    val context = LocalContext.current
    
    val partialText by speechManager.partialText
    val latestResult by speechManager.latestResult
    val isListening by speechManager.isListening
    val isStarting by speechManager.isStarting
    val isActive by speechManager.isActive

    val transcriptionHistory = remember { mutableStateListOf<TranscriptionResult>() }

    LaunchedEffect(latestResult) {
        latestResult?.let {
            transcriptionHistory.add(0, it)
        }
    }

    TranscriptionScreenContent(
        partialText = partialText,
        transcriptionHistory = transcriptionHistory,
        isListening = isListening,
        isStarting = isStarting,
        isActive = isActive,
        hasPermission = true,
        onCopyAll = {
            if (transcriptionHistory.isNotEmpty()) {
                val fullText = transcriptionHistory.reversed().joinToString("\n") { it.text }
                val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                val clip = ClipData.newPlainText("Transcription", fullText)
                clipboard.setPrimaryClip(clip)
                Toast.makeText(context, "Copied to clipboard", Toast.LENGTH_SHORT).show()
            }
        },
        onRequestPermission = { /* Handled in MainActivity */ },
        onToggleListening = { speechManager.toggleListening() }
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TranscriptionScreenContent(
    partialText: String,
    transcriptionHistory: List<TranscriptionResult>,
    isListening: Boolean,
    isStarting: Boolean,
    isActive: Boolean,
    hasPermission: Boolean,
    onCopyAll: () -> Unit,
    onRequestPermission: () -> Unit,
    onToggleListening: () -> Unit
) {
    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Accurate Transcriber", fontWeight = FontWeight.Bold) },
                actions = {
                    IconButton(onClick = onCopyAll) {
                        Icon(Icons.Default.ContentCopy, contentDescription = "Copy All")
                    }
                }
            )
        }
    ) { innerPadding ->
        TranscriptionBody(
            partialText = partialText,
            transcriptionHistory = transcriptionHistory,
            isListening = isListening,
            isStarting = isStarting,
            isActive = isActive,
            hasPermission = hasPermission,
            onRequestPermission = onRequestPermission,
            onToggleListening = onToggleListening,
            modifier = Modifier.padding(innerPadding)
        )
    }
}

@Composable
fun TranscriptionBody(
    partialText: String,
    transcriptionHistory: List<TranscriptionResult>,
    isListening: Boolean,
    isStarting: Boolean,
    isActive: Boolean,
    hasPermission: Boolean,
    onRequestPermission: () -> Unit,
    onToggleListening: () -> Unit,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .fillMaxSize()
            .padding(16.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Box(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .background(MaterialTheme.colorScheme.surfaceVariant, RoundedCornerShape(12.dp))
                .padding(12.dp)
        ) {
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                if (partialText.isNotEmpty()) {
                    item {
                        Text(
                            text = partialText,
                            color = Color.Gray,
                            style = MaterialTheme.typography.bodyLarge,
                            modifier = Modifier.padding(bottom = 8.dp)
                        )
                    }
                }

                items(transcriptionHistory) { result ->
                    Column(modifier = Modifier.padding(vertical = 4.dp)) {
                        Text(
                            text = result.text,
                            style = MaterialTheme.typography.bodyLarge
                        )
                        HorizontalDivider(modifier = Modifier.padding(top = 8.dp), thickness = 0.5.dp)
                    }
                }
            }
        }

        Spacer(modifier = Modifier.height(24.dp))

        val buttonColor by animateColorAsState(
            targetValue = when {
                isActive && isListening -> Color.Red
                isActive && isStarting -> Color.DarkGray
                isActive -> Color.Red
                else -> MaterialTheme.colorScheme.primary
            },
            label = "ButtonColor"
        )

        val buttonText = when {
            isActive && isListening -> "STOP TRANSCRIBING"
            isActive && isStarting -> "STARTING..."
            isActive -> "LISTENING..."
            else -> "START TRANSCRIBING"
        }

        Button(
            onClick = { if (hasPermission) onToggleListening() else onRequestPermission() },
            modifier = Modifier
                .height(80.dp)
                .fillMaxWidth(),
            colors = ButtonDefaults.buttonColors(containerColor = buttonColor),
            shape = RoundedCornerShape(20.dp)
        ) {
            Text(
                text = buttonText,
                fontSize = 18.sp,
                fontWeight = FontWeight.Bold
            )
        }

        Text(
            text = if (isActive) "Tap to stop. Continuous listening is active." else "Tap to start transcribing your speech.",
            style = MaterialTheme.typography.bodySmall,
            modifier = Modifier.padding(top = 8.dp)
        )
    }
}

@Preview(showBackground = true)
@Composable
private fun TranscriptionScreenPreview() {
    AccurateTranscriberTheme {
        TranscriptionScreenContent(
            partialText = "Listening to your voice...",
            transcriptionHistory = listOf(
                TranscriptionResult("First block of finalized text."),
                TranscriptionResult("Second block of finalized text.")
            ),
            isListening = true,
            isStarting = false,
            isActive = true,
            hasPermission = true,
            onCopyAll = {},
            onRequestPermission = {},
            onToggleListening = {}
        )
    }
}
