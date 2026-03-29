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
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ClearAll
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.filled.Undo
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.withStyle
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
    val isActive by speechManager.isActive
    val isModelLoaded by speechManager.isModelLoaded
    val error by speechManager.error

    val transcriptionHistory = remember { mutableStateListOf<String>() }

    LaunchedEffect(latestResult) {
        latestResult?.let { result ->
            val formatted = TextFormatter.format(result.text, transcriptionHistory)
            if (formatted.isNotEmpty()) {
                transcriptionHistory.add(formatted)
            }
        }
    }

    LaunchedEffect(error) {
        error?.let {
            Toast.makeText(context, it, Toast.LENGTH_LONG).show()
        }
    }

    TranscriptionScreenContent(
        partialText = partialText,
        transcriptionHistory = transcriptionHistory,
        isActive = isActive,
        isModelLoaded = isModelLoaded,
        onCopyAll = {
            if (transcriptionHistory.isNotEmpty()) {
                val fullText = transcriptionHistory.joinToString("")
                val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                val clip = ClipData.newPlainText("Transcription", fullText)
                clipboard.setPrimaryClip(clip)
                Toast.makeText(context, "Copied to clipboard", Toast.LENGTH_SHORT).show()
            }
        },
        onClearAll = { transcriptionHistory.clear() },
        onUndo = {
            if (transcriptionHistory.isNotEmpty()) {
                transcriptionHistory.removeAt(transcriptionHistory.size - 1)
            }
        },
        onToggleListening = {
            if (isActive) {
                speechManager.stopListening()
            } else {
                speechManager.startListening()
            }
        }
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TranscriptionScreenContent(
    partialText: String,
    transcriptionHistory: List<String>,
    isActive: Boolean,
    isModelLoaded: Boolean,
    onCopyAll: () -> Unit,
    onClearAll: () -> Unit,
    onUndo: () -> Unit,
    onToggleListening: () -> Unit
) {
    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Offline Transcriber", fontWeight = FontWeight.Bold) },
                actions = {
                    IconButton(onClick = onClearAll) {
                        Icon(Icons.Default.ClearAll, contentDescription = "Clear All")
                    }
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
            isActive = isActive,
            isModelLoaded = isModelLoaded,
            onToggleListening = onToggleListening,
            onUndo = onUndo,
            modifier = Modifier.padding(innerPadding)
        )
    }
}

@Composable
fun TranscriptionBody(
    partialText: String,
    transcriptionHistory: List<String>,
    isActive: Boolean,
    isModelLoaded: Boolean,
    onToggleListening: () -> Unit,
    onUndo: () -> Unit,
    modifier: Modifier = Modifier
) {
    val scrollState = rememberScrollState()
    
    LaunchedEffect(transcriptionHistory.size, partialText) {
        scrollState.animateScrollTo(scrollState.maxValue)
    }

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
                .background(
                    MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f), 
                    RoundedCornerShape(16.dp)
                )
                .padding(16.dp)
        ) {
            if (transcriptionHistory.isEmpty() && partialText.isEmpty()) {
                Text(
                    text = "Your transcription will appear here...",
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.5f),
                    modifier = Modifier.align(Alignment.Center),
                    textAlign = TextAlign.Center
                )
            }

            SelectionContainer {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .verticalScroll(scrollState)
                ) {
                    val annotatedString = buildAnnotatedString {
                        if (transcriptionHistory.size > 1) {
                            append(transcriptionHistory.dropLast(1).joinToString(""))
                        }
                        
                        if (transcriptionHistory.isNotEmpty()) {
                            withStyle(style = SpanStyle(color = MaterialTheme.colorScheme.onSurface)) {
                                append(transcriptionHistory.last())
                            }
                        }
                        
                        if (partialText.isNotEmpty()) {
                            val fullTextSoFar = transcriptionHistory.joinToString("")
                            if (fullTextSoFar.isNotEmpty() && !fullTextSoFar.endsWith(" ") && !fullTextSoFar.endsWith("\n")) {
                                append(" ")
                            }
                            
                            val displayPartial = TextFormatter.formatPartial(partialText)

                            withStyle(style = SpanStyle(color = MaterialTheme.colorScheme.primary.copy(alpha = 0.7f), fontWeight = FontWeight.Bold)) {
                                append(displayPartial)
                            }
                        }
                    }
                    
                    Text(
                        text = annotatedString,
                        style = MaterialTheme.typography.bodyLarge.copy(
                            lineHeight = 26.sp,
                            fontSize = 20.sp
                        )
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(32.dp))

        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(24.dp)
        ) {
            // Undo button near the mic for quick corrections while listening
            FilledTonalIconButton(
                onClick = onUndo,
                enabled = transcriptionHistory.isNotEmpty(),
                modifier = Modifier.size(56.dp)
            ) {
                Icon(Icons.Default.Undo, contentDescription = "Undo Last", modifier = Modifier.size(28.dp))
            }

            MicButton(
                isActive = isActive,
                isEnabled = isModelLoaded,
                onClick = onToggleListening
            )
            
            // Empty space or another button to balance the row
            Spacer(modifier = Modifier.size(56.dp))
        }

        Spacer(modifier = Modifier.height(16.dp))

        StatusIndicator(isModelLoaded = isModelLoaded, isActive = isActive)
    }
}

@Composable
fun MicButton(
    isActive: Boolean,
    isEnabled: Boolean,
    onClick: () -> Unit
) {
    val scale by animateFloatAsState(if (isActive) 1.2f else 1f, label = "ButtonScale")
    val color by animateColorAsState(if (isActive) Color.Red else MaterialTheme.colorScheme.primary, label = "ButtonColor")

    Box(
        modifier = Modifier
            .size(100.dp)
            .scale(scale)
            .clip(CircleShape)
            .background(color)
            .clickable(enabled = isEnabled, onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Icon(
            imageVector = if (isActive) Icons.Default.Stop else Icons.Default.Mic,
            contentDescription = if (isActive) "Stop" else "Mic",
            modifier = Modifier.size(48.dp),
            tint = Color.White
        )
    }
}

@Composable
fun StatusIndicator(isModelLoaded: Boolean, isActive: Boolean) {
    val text = when {
        !isModelLoaded -> "Initializing Model..."
        isActive -> "Listening... Tap to stop"
        else -> "Tap to Start"
    }
    
    val color = if (isActive) Color.Red else MaterialTheme.colorScheme.primary

    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text(
            text = text,
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.Bold,
            color = color
        )
        Text(
            text = if (!isModelLoaded) "Please wait a moment." else "Transcription is fully offline.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

@Preview(showBackground = true)
@Composable
private fun TranscriptionScreenPreview() {
    AccurateTranscriberTheme {
        TranscriptionScreenContent(
            partialText = "Listening...",
            transcriptionHistory = listOf("This is your first sentence.", " This is the last one."),
            isActive = true,
            isModelLoaded = true,
            onCopyAll = {},
            onClearAll = {},
            onUndo = {},
            onToggleListening = {}
        )
    }
}
