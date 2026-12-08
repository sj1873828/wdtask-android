package com.example.notification

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.example.WdTaskApplication
import com.example.data.model.NotificationSettings
import com.example.data.model.TaskItem
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

class BootReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action == Intent.ACTION_BOOT_COMPLETED || intent.action == "android.intent.action.QUICKBOOT_POWERON") {
            NotificationHelper.createNotificationChannel(context)

            val app = context.applicationContext as? WdTaskApplication ?: return
            val taskRepo = app.container.taskRepository
            val settingsRepo = app.container.settingsRepository

            CoroutineScope(Dispatchers.IO).launch {
                val tasks: List<TaskItem> = taskRepo.tasksFlow.first()
                val notifSettings: NotificationSettings = settingsRepo.notificationSettingsFlow.first()
                NotificationScheduler.scheduleAlarmsForTasks(context, tasks, notifSettings)
            }
        }
    }
}
