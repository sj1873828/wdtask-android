package com.example.ui.tasks.components

import android.Manifest
import android.content.pm.PackageManager
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import com.example.audio.VoiceAudioRecorder
import com.example.audio.VoiceAudioStorage
import kotlinx.coroutines.delay
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun VoiceMicIconButton(
    isSubtaskMode: Boolean = false,
    initialNote: String = "",
    onAudioTaskRecorded: (title: String, audioPath: String) -> Unit,
    modifier: Modifier = Modifier,
    tint: Color = MaterialTheme.colorScheme.primary
) {
    val context = LocalContext.current
    var showRecorderDialog by remember { mutableStateOf(false) }

    val permissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            showRecorderDialog = true
        } else {
            Toast.makeText(
                context,
                "Se necesita permiso de micrófono para grabar notas de voz",
                Toast.LENGTH_SHORT
            ).show()
        }
    }

    IconButton(
        onClick = {
            val hasPermission = ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.RECORD_AUDIO
            ) == PackageManager.PERMISSION_GRANTED
            if (hasPermission) {
                showRecorderDialog = true
            } else {
                permissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
            }
        },
        modifier = modifier
    ) {
        Icon(
            imageVector = Icons.Default.Mic,
            contentDescription = if (isSubtaskMode) "Grabar subtarea con voz" else "Grabar tarea con voz",
            tint = tint
        )
    }

    if (showRecorderDialog) {
        VoiceTaskRecorderDialog(
            isSubtaskMode = isSubtaskMode,
            initialNote = initialNote,
            onDismiss = { showRecorderDialog = false },
            onSaveAudioTask = { title, audioPath ->
                showRecorderDialog = false
                onAudioTaskRecorded(title, audioPath)
            }
        )
    }
}

@Composable
fun VoiceTaskRecorderDialog(
    isSubtaskMode: Boolean = false,
    initialNote: String = "",
    onDismiss: () -> Unit,
    onSaveAudioTask: (title: String, audioPath: String) -> Unit
) {
    val context = LocalContext.current
    val recorder = remember { VoiceAudioRecorder(context) }
    var isRecording by remember { mutableStateOf(false) }
    var recordingFailed by remember { mutableStateOf(false) }
    var elapsedSeconds by remember { mutableIntStateOf(0) }
    var customTitle by remember { mutableStateOf(initialNote) }

    LaunchedEffect(Unit) {
        val file = recorder.startRecording()
        if (file == null) {
            recordingFailed = true
            Toast.makeText(context, "No se pudo iniciar la grabación de audio", Toast.LENGTH_SHORT).show()
        } else {
            isRecording = true
            while (isRecording) {
                delay(1000L)
                elapsedSeconds += 1
            }
        }
    }

    DisposableEffect(Unit) {
        onDispose {
            recorder.cancelRecording()
        }
    }

    val pulseTransition = rememberInfiniteTransition(label = "micPulse")
    val pulseScale by pulseTransition.animateFloat(
        initialValue = 1f,
        targetValue = 1.18f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 700),
            repeatMode = RepeatMode.Reverse
        ),
        label = "pulseScale"
    )

    val mins = elapsedSeconds / 60
    val secs = elapsedSeconds % 60
    val formattedTimer = String.format(Locale.US, "%02d:%02d", mins, secs)

    AlertDialog(
        onDismissRequest = {
            isRecording = false
            recorder.cancelRecording()
            onDismiss()
        },
        title = {
            Text(
                text = if (isSubtaskMode) "Subtarea con voz" else "Tarea con voz",
                fontWeight = FontWeight.Bold
            )
        },
        text = {
            Column(
                modifier = Modifier.fillMaxWidth(),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                if (recordingFailed) {
                    Text(
                        text = "No se pudo acceder al micrófono del dispositivo.",
                        color = MaterialTheme.colorScheme.error,
                        style = MaterialTheme.typography.bodyMedium
                    )
                } else {
                    Box(
                        modifier = Modifier
                            .size(68.dp)
                            .scale(if (isRecording) pulseScale else 1f)
                            .clip(CircleShape)
                            .background(MaterialTheme.colorScheme.error.copy(alpha = 0.14f)),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Default.Mic,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.error,
                            modifier = Modifier.size(34.dp)
                        )
                    }

                    Text(
                        text = formattedTimer,
                        style = MaterialTheme.typography.headlineMedium,
                        fontWeight = FontWeight.Bold
                    )

                    Text(
                        text = "Grabando en carpeta audio (16 kbps)...",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }

                OutlinedTextField(
                    value = customTitle,
                    onValueChange = { customTitle = it },
                    label = { Text("Título o etiquetas (opcional)") },
                    placeholder = { Text("Ej. Nota de voz +Proyecto @Casa") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            Button(
                enabled = !recordingFailed,
                onClick = {
                    isRecording = false
                    val savedFile = recorder.stopAndSave()
                    if (savedFile != null) {
                        val timeStampLabel = SimpleDateFormat("HH:mm", Locale.getDefault()).format(Date())
                        val finalTitle = customTitle.trim().ifBlank { "Nota de voz ($timeStampLabel)" }
                        val audioPath = VoiceAudioStorage.toStoredPath(savedFile)
                        onSaveAudioTask(finalTitle, audioPath)
                    } else {
                        Toast.makeText(
                            context,
                            "Grabación demasiado corta o vacía",
                            Toast.LENGTH_SHORT
                        ).show()
                        onDismiss()
                    }
                }
            ) {
                Icon(Icons.Default.Stop, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.width(6.dp))
                Text("Guardar")
            }
        },
        dismissButton = {
            TextButton(
                onClick = {
                    isRecording = false
                    recorder.cancelRecording()
                    onDismiss()
                }
            ) {
                Text("Cancelar")
            }
        }
    )
}
