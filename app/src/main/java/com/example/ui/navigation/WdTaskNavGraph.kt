package com.example.ui.navigation

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavHostController
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.example.SharedPayload
import com.example.data.model.TaskItem
import com.example.di.AppContainer
import com.example.ui.dashboard.CalendarScreen
import com.example.ui.dashboard.DashboardScreen
import com.example.ui.dashboard.TimelineScreen
import com.example.ui.markdown.LocalMarkdownWorkspaceHost
import com.example.ui.markdown.MarkdownViewerScreen
import com.example.ui.markdown.MarkdownWorkspaceController
import com.example.ui.settings.SettingsScreen
import com.example.ui.settings.SettingsViewModel
import com.example.ui.stats.AgendaStatsScreen
import com.example.ui.tasks.TaskListScreen
import com.example.ui.tasks.TaskViewModel
import com.example.ui.tasks.components.EditTaskDialog
import com.example.ui.tasks.components.ReminderLaunchPayload
import com.example.ui.tasks.components.ReminderOverlayDialog

@Composable
fun WdTaskNavGraph(
    appContainer: AppContainer,
    modifier: Modifier = Modifier,
    navController: NavHostController = rememberNavController(),
    sharedPayload: SharedPayload? = null,
    onSharedPayloadConsumed: () -> Unit = {},
    reminderPayload: ReminderLaunchPayload? = null,
    onReminderPayloadConsumed: () -> Unit = {}
) {
    val taskViewModel: TaskViewModel = viewModel(
        factory = TaskViewModel.provideFactory(
            context = appContainer.context,
            taskRepository = appContainer.taskRepository,
            settingsRepository = appContainer.settingsRepository,
            linkMetadataExtractor = appContainer.linkMetadataExtractor,
            sttModelManager = appContainer.sttModelManager,
            transcriptionEngine = appContainer.transcriptionEngine
        )
    )

    val settingsViewModel: SettingsViewModel = viewModel(
        factory = SettingsViewModel.provideFactory(
            settingsRepository = appContainer.settingsRepository,
            taskRepository = appContainer.taskRepository,
            sttModelManager = appContainer.sttModelManager
        )
    )

    val openOnDashboardPref by appContainer.settingsRepository.openOnDashboardFlow
        .collectAsStateWithLifecycle(initialValue = null)

    val resolvedOpenOnDashboard = openOnDashboardPref
    if (resolvedOpenOnDashboard == null) {
        Box(modifier = modifier.fillMaxSize())
        return
    }

    val initialDestination = remember {
        if (resolvedOpenOnDashboard && sharedPayload == null) {
            Screen.Dashboard.route
        } else {
            Screen.TaskList.createRoute("today")
        }
    }

    LaunchedEffect(sharedPayload?.id) {
        val payload = sharedPayload ?: return@LaunchedEffect
        taskViewModel.handleSharedContent(payload.text, payload.subject)
        if (navController.currentDestination?.route == Screen.Dashboard.route) {
            navController.navigate(Screen.TaskList.createRoute("shared")) {
                launchSingleTop = true
            }
        }
        onSharedPayloadConsumed()
    }

    val navigateToTaskInList: (TaskItem) -> Unit = remember(taskViewModel, navController) {
        { targetTask ->
            taskViewModel.navigateToLinkedTask(targetTask)
            val popped = navController.popBackStack(Screen.TaskList.route, inclusive = false)
            if (!popped) {
                navController.navigate(Screen.TaskList.createRoute("all")) {
                    launchSingleTop = true
                }
            }
        }
    }

    val markdownWorkspaceHost = LocalMarkdownWorkspaceHost.current
    val markdownController = remember(taskViewModel, appContainer.taskRepository, navController) {
        MarkdownWorkspaceController(
            taskRepository = appContainer.taskRepository,
            tasksProvider = { taskViewModel.uiState.value.tasks },
            onOpenTaskInList = navigateToTaskInList,
            onToggleTaskCompleted = { task -> taskViewModel.toggleTaskCompleted(task) },
            onDeleteMarkdownFile = { filename -> taskViewModel.deleteMarkdownFileAndUnlink(filename) },
            onFindOrphanMarkdownFiles = { taskViewModel.findOrphanMarkdownFiles() },
            onDeleteOrphanMarkdownFiles = { orphans -> taskViewModel.deleteOrphanMarkdownFiles(orphans) },
            onRefreshMarkdownFiles = { taskViewModel.refreshMarkdownFiles() }
        )
    }
    DisposableEffect(markdownWorkspaceHost, markdownController) {
        markdownWorkspaceHost?.controller = markdownController
        onDispose {
            if (markdownWorkspaceHost?.controller === markdownController) {
                markdownWorkspaceHost.controller = null
            }
        }
    }

    NavHost(
        navController = navController,
        startDestination = initialDestination,
        modifier = modifier
    ) {
        composable(
            route = Screen.TaskList.route,
            arguments = listOf(navArgument("filter") {
                type = NavType.StringType
                defaultValue = "today"
            })
        ) { _ ->
            TaskListScreen(
                viewModel = taskViewModel,
                onNavigateToDashboard = {
                    if (navController.previousBackStackEntry?.destination?.route == Screen.Dashboard.route) {
                        navController.popBackStack()
                    } else {
                        navController.navigate(Screen.Dashboard.route) {
                            launchSingleTop = true
                        }
                    }
                },
                onNavigateToStats = {
                    navController.navigate(Screen.AgendaStats.route)
                },
                onNavigateToSettings = {
                    navController.navigate(Screen.Settings.route)
                },
                onOpenMarkdownFile = { filename ->
                    navController.navigate(Screen.MarkdownViewer.createRoute(filename))
                }
            )
        }

        composable(route = Screen.Dashboard.route) {
            val openTaskListFromDashboard: (String) -> Unit = { filterId ->
                if (!navController.popBackStack()) {
                    navController.navigate(Screen.TaskList.createRoute(filterId)) {
                        launchSingleTop = true
                    }
                }
            }

            DashboardScreen(
                taskViewModel = taskViewModel,
                onNavigateBack = {
                    openTaskListFromDashboard("today")
                },
                onOpenTimeline = {
                    navController.navigate(Screen.Timeline.route) {
                        launchSingleTop = true
                    }
                },
                onOpenCalendar = {
                    navController.navigate(Screen.Calendar.route) {
                        launchSingleTop = true
                    }
                },
                onSelectFilterAndBack = { filter ->
                    taskViewModel.setFilter(filter)
                    openTaskListFromDashboard(filter.id)
                }
            )
        }

        composable(route = Screen.Timeline.route) {
            TimelineScreen(
                taskViewModel = taskViewModel,
                onNavigateBack = {
                    navController.popBackStack()
                }
            )
        }

        composable(route = Screen.Calendar.route) {
            CalendarScreen(
                taskViewModel = taskViewModel,
                onNavigateBack = {
                    navController.popBackStack()
                }
            )
        }

        composable(route = Screen.AgendaStats.route) {
            AgendaStatsScreen(
                taskViewModel = taskViewModel,
                onNavigateBack = {
                    navController.popBackStack()
                }
            )
        }

        composable(route = Screen.Settings.route) {
            SettingsScreen(
                viewModel = settingsViewModel,
                onNavigateBack = {
                    navController.popBackStack()
                }
            )
        }

        composable(
            route = Screen.MarkdownViewer.route,
            arguments = listOf(navArgument("filename") { type = NavType.StringType })
        ) { backStackEntry ->
            val filename = backStackEntry.arguments?.getString("filename") ?: ""
            MarkdownViewerScreen(
                filename = filename,
                taskRepository = appContainer.taskRepository,
                onNavigateBack = {
                    navController.popBackStack()
                },
                onOpenLinkedTask = navigateToTaskInList
            )
        }
    }

    val taskUiState by taskViewModel.uiState.collectAsStateWithLifecycle()
    var reminderTaskToEdit by remember { mutableStateOf<TaskItem?>(null) }

    if (reminderPayload != null) {
        val targetTask = remember(reminderPayload.taskId, taskUiState.tasks) {
            if (reminderPayload.taskId > 0L) {
                taskUiState.tasks.find { it.id == reminderPayload.taskId }
            } else null
        }
        ReminderOverlayDialog(
            payload = reminderPayload,
            task = targetTask,
            availableProjects = taskUiState.projectCounts.keys.toList(),
            onDismiss = onReminderPayloadConsumed,
            onCompleteTask = { task -> taskViewModel.toggleTaskCompleted(task) },
            onRescheduleTask = { task, newDue, newStart ->
                taskViewModel.rescheduleTaskWithTime(task, newDue, newStart)
            },
            onSetPriority = { task, prio -> taskViewModel.setTaskPriority(task, prio) },
            onSetProject = { task, proj -> taskViewModel.setTaskProject(task, proj) },
            onOpenFullEditor = { task -> reminderTaskToEdit = task }
        )
    }

    if (reminderTaskToEdit != null) {
        EditTaskDialog(
            task = reminderTaskToEdit!!,
            availableProjects = taskUiState.projectCounts.keys.toList(),
            availableContexts = taskUiState.contextCounts.keys.toList(),
            availableMarkdownFiles = taskUiState.availableMarkdownFiles,
            onDismiss = { reminderTaskToEdit = null },
            onSave = { updated -> taskViewModel.updateTask(updated) },
            onDelete = {
                taskViewModel.deleteTask(reminderTaskToEdit!!.id)
                reminderTaskToEdit = null
            },
            onCreateMarkdownFile = { name, onCreated -> taskViewModel.createMarkdownFile(name, onCreated) }
        )
    }
}
