package com.example

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.Surface
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Density
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.notification.NotificationHelper
import com.example.ui.markdown.LocalMarkdownWorkspaceHost
import com.example.ui.markdown.MarkdownWorkspaceHost
import com.example.ui.navigation.WdTaskNavGraph
import com.example.ui.tasks.components.LocalTaskComposerOverlayHost
import com.example.ui.tasks.components.ReminderLaunchPayload
import com.example.ui.tasks.components.TaskComposerOverlayHost
import com.example.ui.theme.WdTaskTheme

data class SharedPayload(
    val id: Long = System.nanoTime(),
    val text: String,
    val subject: String? = null
)

class MainActivity : ComponentActivity() {

    private var sharedPayload by mutableStateOf<SharedPayload?>(null)
    private var reminderPayload by mutableStateOf<ReminderLaunchPayload?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        // Create notification channels for reminders and task deadlines
        NotificationHelper.createNotificationChannel(this)

        handleIntent(intent)

        val app = application as WdTaskApplication
        val container = app.container

        setContent {
            // Request POST_NOTIFICATIONS permission on Android 13+ (API 33+)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                val notifPermissionLauncher = rememberLauncherForActivityResult(
                    contract = ActivityResultContracts.RequestPermission()
                ) { /* no-op or handled */ }

                LaunchedEffect(Unit) {
                    if (ContextCompat.checkSelfPermission(
                            this@MainActivity,
                            Manifest.permission.POST_NOTIFICATIONS
                        ) != PackageManager.PERMISSION_GRANTED
                    ) {
                        notifPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                    }
                }
            }
            val themePreference by container.settingsRepository.themeFlow.collectAsStateWithLifecycle(initialValue = "light")
            val fontScalePreference by container.settingsRepository.fontScaleFlow.collectAsStateWithLifecycle(initialValue = 1.0f)
            val isDark = when (themePreference) {
                "dark" -> true
                "light" -> false
                else -> isSystemInDarkTheme()
            }

            val currentDensity = LocalDensity.current
            CompositionLocalProvider(
                LocalDensity provides Density(
                    density = currentDensity.density,
                    fontScale = (currentDensity.fontScale * fontScalePreference).coerceIn(0.75f, 2.0f)
                )
            ) {
                WdTaskTheme(darkTheme = isDark) {
                    val composerOverlayHost = remember { TaskComposerOverlayHost() }
                    val markdownWorkspaceHost = remember { MarkdownWorkspaceHost() }
                    CompositionLocalProvider(
                        LocalTaskComposerOverlayHost provides composerOverlayHost,
                        LocalMarkdownWorkspaceHost provides markdownWorkspaceHost
                    ) {
                        Surface(modifier = Modifier.fillMaxSize()) {
                            Box(modifier = Modifier.fillMaxSize()) {
                                WdTaskNavGraph(
                                    appContainer = container,
                                    sharedPayload = sharedPayload,
                                    onSharedPayloadConsumed = { sharedPayload = null },
                                    reminderPayload = reminderPayload,
                                    onReminderPayloadConsumed = { reminderPayload = null }
                                )
                                composerOverlayHost.content?.invoke()
                            }
                        }
                    }
                }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleIntent(intent)
    }

    private fun handleIntent(intent: Intent?) {
        if (intent?.action == Intent.ACTION_SEND) {
            val clipText = intent.clipData?.let { clip ->
                if (clip.itemCount > 0) {
                    clip.getItemAt(0).coerceToText(this)?.toString()?.trim()
                } else null
            }
            val htmlText = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.JELLY_BEAN) {
                intent.getStringExtra(Intent.EXTRA_HTML_TEXT)?.trim()
            } else null

            val sharedText = intent.getStringExtra(Intent.EXTRA_TEXT)?.trim()
                ?.takeIf { it.isNotEmpty() }
                ?: clipText?.takeIf { it.isNotEmpty() }
                ?: htmlText?.takeIf { it.isNotEmpty() }
                ?: intent.dataString?.trim()?.takeIf { it.isNotEmpty() }

            val sharedSubject = (intent.getStringExtra(Intent.EXTRA_SUBJECT)
                ?: intent.getStringExtra(Intent.EXTRA_TITLE))?.trim()

            val primaryText = sharedText?.takeIf { it.isNotEmpty() }
                ?: sharedSubject?.takeIf { it.isNotEmpty() }

            if (!primaryText.isNullOrBlank()) {
                val extraSubject = sharedSubject?.takeIf {
                    it.isNotEmpty() && !primaryText.contains(it, ignoreCase = true)
                }
                sharedPayload = SharedPayload(
                    text = primaryText,
                    subject = extraSubject
                )
                intent.action = null
            }
        }

        val reminderAction = intent?.getStringExtra(NotificationHelper.EXTRA_REMINDER_ACTION)
        val hasTaskExtra = intent?.hasExtra(NotificationHelper.EXTRA_TASK_ID) == true
        if (reminderAction != null || hasTaskExtra) {
            val taskId = intent?.getLongExtra(NotificationHelper.EXTRA_TASK_ID, 0L) ?: 0L
            val notificationId = intent?.getIntExtra(NotificationHelper.EXTRA_NOTIFICATION_ID, -1) ?: -1
            if (notificationId > 0) {
                NotificationManagerCompat.from(this).cancel(notificationId)
            }
            reminderPayload = ReminderLaunchPayload(
                taskId = taskId,
                notificationId = notificationId,
                actionMode = reminderAction ?: NotificationHelper.ACTION_MODE_OPEN,
                fallbackListTitle = intent?.getStringExtra(NotificationHelper.EXTRA_FALLBACK_LIST) ?: "Recordatorios",
                fallbackTaskTitle = intent?.getStringExtra(NotificationHelper.EXTRA_FALLBACK_TITLE) ?: "Tarea pendiente",
                fallbackSubtitle = intent?.getStringExtra(NotificationHelper.EXTRA_FALLBACK_SUBTITLE) ?: "",
                fallbackDateTime = intent?.getStringExtra(NotificationHelper.EXTRA_FALLBACK_DATETIME) ?: "",
                fallbackPriority = intent?.getStringExtra(NotificationHelper.EXTRA_FALLBACK_PRIORITY)
            )
            intent?.removeExtra(NotificationHelper.EXTRA_REMINDER_ACTION)
            intent?.removeExtra(NotificationHelper.EXTRA_TASK_ID)
        }
    }
}
