package com.example.ui.tasks

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.List
import androidx.compose.material.icons.automirrored.filled.Sort
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.ArrowDownward
import androidx.compose.material.icons.filled.ArrowUpward
import androidx.compose.material.icons.filled.BarChart
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.CheckBox
import androidx.compose.material.icons.filled.CheckBoxOutlineBlank
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.ChevronLeft
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.CloudUpload
import androidx.compose.material.icons.filled.Dashboard
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Inbox
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.Layers
import androidx.compose.material.icons.filled.Link
import androidx.compose.material.icons.filled.Menu
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.NightsStay
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.PushPin
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.Sync
import androidx.compose.material.icons.filled.TextSnippet
import androidx.compose.material.icons.filled.WbSunny
import androidx.compose.material.icons.filled.WbTwilight
import androidx.compose.material.icons.outlined.CalendarMonth
import androidx.compose.material.icons.outlined.CalendarToday
import androidx.compose.material.icons.outlined.CleaningServices
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.DateRange
import androidx.compose.material.icons.outlined.LocalOffer
import androidx.compose.material.icons.outlined.PushPin
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalDrawerSheet
import androidx.compose.material3.ModalNavigationDrawer
import androidx.compose.material3.NavigationDrawerItem
import androidx.compose.material3.NavigationDrawerItemDefaults
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.rememberDrawerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.audio.VoiceAudioStorage
import com.example.data.model.FilterType
import com.example.data.model.SortDirection
import com.example.data.model.TagSortCriterion
import com.example.data.model.TaskItem
import com.example.data.model.TaskOrdering
import com.example.data.model.TaskOrdering.sortedByPriorityAndManualOrder
import com.example.data.model.TaskSearchAndSort
import com.example.data.model.TaskTextFormatter
import com.example.data.model.TodoTxtParser
import com.example.ui.markdown.OrphanMarkdownCleanupDialog
import com.example.ui.tasks.components.AddSubtaskDialog
import com.example.ui.tasks.components.AudioTaskListContent
import com.example.ui.tasks.components.BottomSubtaskComposerBar
import com.example.ui.tasks.components.ComposerPanel
import com.example.ui.tasks.components.EditTaskDialog
import com.example.ui.tasks.components.ImportUrlDialog
import com.example.ui.tasks.components.NotificationsDialog
import com.example.ui.tasks.components.QuickNewTaskDialog
import com.example.ui.tasks.components.RescheduleDialog
import com.example.ui.tasks.components.SearchDialog
import com.example.ui.tasks.components.SttModelManagerDialog
import com.example.ui.tasks.components.TagCloudDialog
import com.example.ui.tasks.components.TaskItemRow
import com.example.ui.tasks.components.TranscriptionDialog
import com.example.ui.tasks.components.buildAudioTaskEntries
import com.example.ui.tasks.components.extractTaskMedia
import com.example.ui.theme.LinkBlue
import com.example.ui.theme.LinkBlueDark
import com.example.ui.theme.LinkBlueLight
import com.example.ui.theme.PriorityA
import com.example.ui.theme.PriorityB
import com.example.ui.theme.PriorityC
import com.example.ui.theme.SuccessGreen
import com.example.ui.theme.TaskCardDark
import com.example.ui.theme.TaskCardLight
import com.example.ui.theme.WarningOrange
import com.example.ui.theme.getTagColor
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun TaskListScreen(
    viewModel: TaskViewModel,
    onNavigateToDashboard: () -> Unit,
    onNavigateToStats: () -> Unit,
    onNavigateToSettings: () -> Unit,
    onOpenMarkdownFile: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val drawerState = rememberDrawerState(initialValue = androidx.compose.material3.DrawerValue.Closed)
    val scope = rememberCoroutineScope()
    val snackbarHostState = remember { SnackbarHostState() }
    val context = LocalContext.current

    var optionsMenuExpanded by remember { mutableStateOf(false) }
    var showNewTaskSheet by remember { mutableStateOf(false) }
    var taskToEdit by remember { mutableStateOf<TaskItem?>(null) }
    var taskToReschedule by remember { mutableStateOf<TaskItem?>(null) }
    var parentForQuickSubtask by remember { mutableStateOf<TaskItem?>(null) }
    var subtaskComposerInitialPanel by remember { mutableStateOf(ComposerPanel.NONE) }
    var subtaskComposerDetailsExpanded by remember { mutableStateOf(false) }
    var subtaskComposerTriggerVoice by remember { mutableStateOf(false) }
    var subtaskComposerTriggerImage by remember { mutableStateOf(false) }
    var searchDialogOpen by remember { mutableStateOf(false) }
    var notificationsDialogOpen by remember { mutableStateOf(false) }
    var tagCloudDialogOpen by remember { mutableStateOf(false) }
    var newProjectDialogOpen by remember { mutableStateOf(false) }
    var newContextDialogOpen by remember { mutableStateOf(false) }
    var importUrlDialogOpen by remember { mutableStateOf(false) }
    var audioRefToTranscribe by remember { mutableStateOf<String?>(null) }
    var batchAudioRefsToTranscribe by remember { mutableStateOf<List<String>?>(null) }
    var showSttModelManagerDialog by remember { mutableStateOf(false) }
    var sttModelsRevision by remember { mutableStateOf(0) }
    var showOrphanMarkdownCleanupDialog by remember { mutableStateOf(false) }

    var drawerTagFilterQuery by remember { mutableStateOf("") }
    var drawerTagSortCriterion by remember { mutableStateOf(TagSortCriterion.PENDING_TASKS) }
    var drawerTagSortDirection by remember { mutableStateOf(SortDirection.DESCENDING) }
    var drawerTagSortMenuOpen by remember { mutableStateOf(false) }

    val isDarkTheme = MaterialTheme.colorScheme.background.luminance() < 0.5f
    val adaptiveLinkColor = if (isDarkTheme) LinkBlueDark else LinkBlueLight

    BackHandler(enabled = uiState.activeSubtaskParent != null) {
        viewModel.exitSubtaskFocus()
    }

    LaunchedEffect(Unit) {
        viewModel.events.collectLatest { message ->
            snackbarHostState.showSnackbar(message)
        }
    }

    ModalNavigationDrawer(
        drawerState = drawerState,
        drawerContent = {
            ModalDrawerSheet(
                modifier = Modifier.width(300.dp),
                drawerContainerColor = MaterialTheme.colorScheme.surface
            ) {
                // Header
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 12.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier
                            .clip(RoundedCornerShape(8.dp))
                            .clickable { scope.launch { drawerState.close() } }
                            .padding(horizontal = 4.dp, vertical = 2.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(32.dp)
                                .clip(CircleShape)
                                .background(MaterialTheme.colorScheme.primary),
                            contentAlignment = Alignment.Center
                        ) {
                            Text("wd", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 13.sp)
                        }
                        Spacer(modifier = Modifier.width(10.dp))
                        Text("Task", fontWeight = FontWeight.Bold, fontSize = 16.sp)
                    }

                    Row(verticalAlignment = Alignment.CenterVertically) {
                        IconButton(onClick = { notificationsDialogOpen = true }) {
                            BadgedBox(
                                badge = {
                                    if (uiState.todayNotifications.isNotEmpty()) {
                                        Badge(containerColor = WarningOrange) {
                                            Text(uiState.todayNotifications.size.toString())
                                        }
                                    }
                                }
                            ) {
                                Icon(Icons.Default.Notifications, contentDescription = "Notificaciones")
                            }
                        }
                    }
                }

                HorizontalDivider()

                LazyColumn(
                    modifier = Modifier.weight(1f),
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp)
                ) {
                    // Quick Search Item
                    item {
                        NavigationDrawerItem(
                            label = { Text("Buscar") },
                            icon = { Icon(Icons.Default.Search, contentDescription = null) },
                            selected = false,
                            onClick = {
                                scope.launch { drawerState.close() }
                                searchDialogOpen = true
                            },
                            modifier = Modifier.padding(vertical = 2.dp)
                        )
                    }

                    // Main Filters
                    item {
                        DrawerFilterItem(
                            title = "Bandeja de entrada",
                            icon = Icons.Default.Inbox,
                            iconColor = PriorityC,
                            count = uiState.filterCounts["all"] ?: 0,
                            selected = uiState.currentFilter == FilterType.All,
                            onClick = {
                                viewModel.setFilter(FilterType.All)
                                scope.launch { drawerState.close() }
                            }
                        )
                    }

                    item {
                        DrawerFilterItem(
                            title = "Hoy",
                            icon = Icons.Outlined.CalendarToday,
                            iconColor = SuccessGreen,
                            count = uiState.filterCounts["today"] ?: 0,
                            selected = uiState.currentFilter == FilterType.Today,
                            onClick = {
                                viewModel.setFilter(FilterType.Today)
                                scope.launch { drawerState.close() }
                            }
                        )
                    }

                    item {
                        DrawerFilterItem(
                            title = "Ayer",
                            icon = Icons.Default.History,
                            iconColor = MaterialTheme.colorScheme.onSurfaceVariant,
                            count = uiState.filterCounts["yesterday"] ?: 0,
                            selected = uiState.currentFilter == FilterType.Yesterday,
                            onClick = {
                                viewModel.setFilter(FilterType.Yesterday)
                                scope.launch { drawerState.close() }
                            }
                        )
                    }

                    item {
                        DrawerFilterItem(
                            title = "Hace una semana",
                            icon = Icons.Default.History,
                            iconColor = MaterialTheme.colorScheme.onSurfaceVariant,
                            count = uiState.filterCounts["past7days"] ?: 0,
                            selected = uiState.currentFilter == FilterType.Past7Days,
                            onClick = {
                                viewModel.setFilter(FilterType.Past7Days)
                                scope.launch { drawerState.close() }
                            }
                        )
                    }

                    item {
                        DrawerFilterItem(
                            title = "Compartido",
                            icon = Icons.Default.Share,
                            iconColor = adaptiveLinkColor,
                            count = uiState.filterCounts["shared"] ?: 0,
                            selected = uiState.currentFilter == FilterType.Shared,
                            onClick = {
                                viewModel.setFilter(FilterType.Shared)
                                scope.launch { drawerState.close() }
                            }
                        )
                    }

                    item {
                        DrawerFilterItem(
                            title = "Próximo",
                            icon = Icons.Outlined.DateRange,
                            iconColor = MaterialTheme.colorScheme.tertiary,
                            count = uiState.filterCounts["week"] ?: 0,
                            selected = uiState.currentFilter == FilterType.Week,
                            onClick = {
                                viewModel.setFilter(FilterType.Week)
                                scope.launch { drawerState.close() }
                            }
                        )
                    }

                    item {
                        DrawerFilterItem(
                            title = "Prioritarias",
                            icon = Icons.Default.Star,
                            iconColor = PriorityB,
                            count = uiState.filterCounts["high"] ?: 0,
                            selected = uiState.currentFilter == FilterType.High,
                            onClick = {
                                viewModel.setFilter(FilterType.High)
                                scope.launch { drawerState.close() }
                            }
                        )
                    }

                    item {
                        DrawerFilterItem(
                            title = "Sin Proyectos ni Etiquetas",
                            icon = Icons.Default.Layers,
                            iconColor = MaterialTheme.colorScheme.onSurfaceVariant,
                            count = uiState.filterCounts["no-project-tag"] ?: 0,
                            selected = uiState.currentFilter == FilterType.NoProjectTag,
                            onClick = {
                                viewModel.setFilter(FilterType.NoProjectTag)
                                scope.launch { drawerState.close() }
                            }
                        )
                    }

                    item {
                        DrawerFilterItem(
                            title = "Completado",
                            icon = Icons.Default.CheckCircle,
                            iconColor = MaterialTheme.colorScheme.onSurfaceVariant,
                            count = uiState.filterCounts["done"] ?: 0,
                            selected = uiState.currentFilter == FilterType.Done,
                            onClick = {
                                viewModel.setFilter(FilterType.Done)
                                scope.launch { drawerState.close() }
                            }
                        )
                    }

                    item {
                        DrawerFilterItem(
                            title = "Audios",
                            icon = Icons.Default.GraphicEq,
                            iconColor = MaterialTheme.colorScheme.primary,
                            count = uiState.filterCounts["audios"] ?: 0,
                            selected = uiState.currentFilter == FilterType.Audios,
                            onClick = {
                                viewModel.setFilter(FilterType.Audios)
                                scope.launch { drawerState.close() }
                            }
                        )
                    }

                    // Special Modals
                    item {
                        NavigationDrawerItem(
                            label = { Text("Proyectos y Contextos") },
                            icon = { Icon(Icons.Outlined.LocalOffer, contentDescription = null, tint = PriorityB) },
                            selected = false,
                            onClick = {
                                scope.launch { drawerState.close() }
                                tagCloudDialogOpen = true
                            },
                            modifier = Modifier.padding(vertical = 2.dp)
                        )
                    }

                    // Pinned Projects & Tags directly below "Proyectos y Contextos"
                    if (uiState.pinnedTags.isNotEmpty()) {
                        item {
                            Text(
                                text = "Anclados",
                                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 4.dp)
                            )
                        }
                        items(uiState.pinnedTags, key = { "pinned_$it" }) { tag ->
                            val isProject = tag.startsWith("+")
                            val cleanName = if (tag.length > 1) tag.substring(1) else tag
                            val count = if (isProject) {
                                uiState.projectCounts[cleanName] ?: 0
                            } else {
                                uiState.contextCounts[cleanName] ?: 0
                            }
                            val isSel = if (isProject) {
                                uiState.currentFilter is FilterType.Project && (uiState.currentFilter as FilterType.Project).projectName == cleanName
                            } else {
                                uiState.currentFilter is FilterType.Context && (uiState.currentFilter as FilterType.Context).contextName == cleanName
                            }
                            val labelText = if (isProject) "#$cleanName" else "@$cleanName"
                            NavigationDrawerItem(
                                label = { Text(labelText) },
                                icon = {
                                    Icon(
                                        imageVector = Icons.Filled.PushPin,
                                        contentDescription = null,
                                        tint = getTagColor(cleanName),
                                        modifier = Modifier.size(18.dp)
                                    )
                                },
                                badge = {
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Text(count.toString(), style = MaterialTheme.typography.labelSmall)
                                        if (uiState.showPinActions) {
                                            IconButton(
                                                onClick = { viewModel.togglePinTag(tag) },
                                                modifier = Modifier.size(36.dp)
                                            ) {
                                                Icon(
                                                    imageVector = Icons.Filled.PushPin,
                                                    contentDescription = "Desanclar $labelText",
                                                    tint = MaterialTheme.colorScheme.primary,
                                                    modifier = Modifier.size(16.dp)
                                                )
                                            }
                                        }
                                    }
                                },
                                selected = isSel,
                                onClick = {
                                    val filter = if (isProject) FilterType.Project(cleanName) else FilterType.Context(cleanName)
                                    viewModel.setFilter(filter)
                                    scope.launch { drawerState.close() }
                                },
                                colors = NavigationDrawerItemDefaults.colors(selectedTextColor = getTagColor(cleanName)),
                                modifier = Modifier.padding(vertical = 2.dp)
                            )
                        }
                    }

                    // Drawer Filter & Sort bar for Projects and Contexts
                    item {
                        Spacer(modifier = Modifier.height(14.dp))
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            OutlinedTextField(
                                value = drawerTagFilterQuery,
                                onValueChange = { drawerTagFilterQuery = it },
                                placeholder = { Text("Filtrar...", fontSize = 13.sp) },
                                leadingIcon = {
                                    Icon(
                                        Icons.Default.Search,
                                        contentDescription = null,
                                        modifier = Modifier.size(16.dp)
                                    )
                                },
                                trailingIcon = {
                                    if (drawerTagFilterQuery.isNotEmpty()) {
                                        IconButton(onClick = { drawerTagFilterQuery = "" }) {
                                            Icon(
                                                Icons.Default.Close,
                                                contentDescription = "Limpiar filtro",
                                                modifier = Modifier.size(16.dp)
                                            )
                                        }
                                    }
                                },
                                singleLine = true,
                                shape = RoundedCornerShape(10.dp),
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("drawer_tag_filter_input")
                            )

                            Box {
                                IconButton(
                                    onClick = { drawerTagSortMenuOpen = true },
                                    modifier = Modifier
                                        .size(40.dp)
                                        .testTag("drawer_tag_sort_button")
                                ) {
                                    Icon(
                                        imageVector = Icons.AutoMirrored.Filled.Sort,
                                        contentDescription = "Ordenar proyectos y contextos",
                                        tint = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                                DropdownMenu(
                                    expanded = drawerTagSortMenuOpen,
                                    onDismissRequest = { drawerTagSortMenuOpen = false }
                                ) {
                                    TagSortCriterion.entries.forEach { criterion ->
                                        val isSel = drawerTagSortCriterion == criterion
                                        DropdownMenuItem(
                                            text = {
                                                Text(
                                                    text = criterion.label,
                                                    fontWeight = if (isSel) FontWeight.Bold else FontWeight.Normal
                                                )
                                            },
                                            leadingIcon = {
                                                if (isSel) {
                                                    Icon(Icons.Default.Check, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                                                }
                                            },
                                            onClick = {
                                                drawerTagSortCriterion = criterion
                                                drawerTagSortMenuOpen = false
                                            }
                                        )
                                    }
                                    HorizontalDivider()
                                    DropdownMenuItem(
                                        text = { Text("Mayor a menor") },
                                        leadingIcon = {
                                            if (drawerTagSortDirection == SortDirection.DESCENDING) {
                                                Icon(Icons.Default.Check, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                                            }
                                        },
                                        onClick = {
                                            drawerTagSortDirection = SortDirection.DESCENDING
                                            drawerTagSortMenuOpen = false
                                        }
                                    )
                                    DropdownMenuItem(
                                        text = { Text("Menor a mayor") },
                                        leadingIcon = {
                                            if (drawerTagSortDirection == SortDirection.ASCENDING) {
                                                Icon(Icons.Default.Check, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                                            }
                                        },
                                        onClick = {
                                            drawerTagSortDirection = SortDirection.ASCENDING
                                            drawerTagSortMenuOpen = false
                                        }
                                    )
                                }
                            }

                            IconButton(
                                onClick = {
                                    drawerTagSortDirection = if (drawerTagSortDirection == SortDirection.DESCENDING) {
                                        SortDirection.ASCENDING
                                    } else {
                                        SortDirection.DESCENDING
                                    }
                                },
                                modifier = Modifier
                                    .size(40.dp)
                                    .testTag("drawer_tag_sort_direction_button")
                            ) {
                                Icon(
                                    imageVector = if (drawerTagSortDirection == SortDirection.DESCENDING) {
                                        Icons.Default.ArrowDownward
                                    } else {
                                        Icons.Default.ArrowUpward
                                    },
                                    contentDescription = drawerTagSortDirection.label,
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }
                        Text(
                            text = "${drawerTagSortCriterion.label} · ${drawerTagSortDirection.label}",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 2.dp)
                        )
                    }

                    val sortedDrawerProjects = TaskSearchAndSort.filterAndSortTagMetrics(
                        items = uiState.projectMetrics,
                        query = drawerTagFilterQuery,
                        criterion = drawerTagSortCriterion,
                        direction = drawerTagSortDirection
                    )
                    val sortedDrawerContexts = TaskSearchAndSort.filterAndSortTagMetrics(
                        items = uiState.contextMetrics,
                        query = drawerTagFilterQuery,
                        criterion = drawerTagSortCriterion,
                        direction = drawerTagSortDirection
                    )

                    // Projects Section
                    item {
                        Spacer(modifier = Modifier.height(6.dp))
                        Text(
                            text = "Mis Proyectos",
                            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                        )
                    }

                    items(sortedDrawerProjects, key = { "drawer_proj_${it.name}" }) { metric ->
                        val proj = metric.name
                        val tagKey = "+$proj"
                        val isPinned = uiState.pinnedTags.any { it.equals(tagKey, ignoreCase = true) }
                        val isSel = uiState.currentFilter is FilterType.Project && (uiState.currentFilter as FilterType.Project).projectName == proj
                        val badgeLabel = if (metric.pendingSubtaskCount > 0) {
                            "${metric.pendingTaskCount} · ${metric.pendingSubtaskCount} sub"
                        } else {
                            metric.pendingTaskCount.toString()
                        }
                        NavigationDrawerItem(
                            label = { Text("#$proj") },
                            badge = {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Text(badgeLabel, style = MaterialTheme.typography.labelSmall)
                                    if (uiState.showPinActions) {
                                        IconButton(
                                            onClick = { viewModel.togglePinTag(tagKey) },
                                            modifier = Modifier.size(36.dp)
                                        ) {
                                            Icon(
                                                imageVector = if (isPinned) Icons.Filled.PushPin else Icons.Outlined.PushPin,
                                                contentDescription = if (isPinned) "Desanclar #$proj" else "Anclar #$proj",
                                                tint = if (isPinned) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                                                modifier = Modifier.size(16.dp)
                                            )
                                        }
                                    }
                                }
                            },
                            selected = isSel,
                            onClick = {
                                viewModel.setFilter(FilterType.Project(proj))
                                scope.launch { drawerState.close() }
                            },
                            colors = NavigationDrawerItemDefaults.colors(selectedTextColor = getTagColor(proj)),
                            modifier = Modifier.padding(vertical = 2.dp)
                        )
                    }

                    item {
                        NavigationDrawerItem(
                            label = { Text("+ Nuevo Proyecto") },
                            selected = false,
                            onClick = {
                                scope.launch { drawerState.close() }
                                newProjectDialogOpen = true
                            },
                            modifier = Modifier.padding(vertical = 2.dp)
                        )
                    }

                    // Contexts Section
                    item {
                        Spacer(modifier = Modifier.height(16.dp))
                        Text(
                            text = "Etiquetas",
                            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                        )
                    }

                    items(sortedDrawerContexts, key = { "drawer_ctx_${it.name}" }) { metric ->
                        val ctx = metric.name
                        val tagKey = "@$ctx"
                        val isPinned = uiState.pinnedTags.any { it.equals(tagKey, ignoreCase = true) }
                        val isSel = uiState.currentFilter is FilterType.Context && (uiState.currentFilter as FilterType.Context).contextName == ctx
                        val badgeLabel = if (metric.pendingSubtaskCount > 0) {
                            "${metric.pendingTaskCount} · ${metric.pendingSubtaskCount} sub"
                        } else {
                            metric.pendingTaskCount.toString()
                        }
                        NavigationDrawerItem(
                            label = { Text("@$ctx") },
                            badge = {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Text(badgeLabel, style = MaterialTheme.typography.labelSmall)
                                    if (uiState.showPinActions) {
                                        IconButton(
                                            onClick = { viewModel.togglePinTag(tagKey) },
                                            modifier = Modifier.size(36.dp)
                                        ) {
                                            Icon(
                                                imageVector = if (isPinned) Icons.Filled.PushPin else Icons.Outlined.PushPin,
                                                contentDescription = if (isPinned) "Desanclar @$ctx" else "Anclar @$ctx",
                                                tint = if (isPinned) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                                                modifier = Modifier.size(16.dp)
                                            )
                                        }
                                    }
                                }
                            },
                            selected = isSel,
                            onClick = {
                                viewModel.setFilter(FilterType.Context(ctx))
                                scope.launch { drawerState.close() }
                            },
                            colors = NavigationDrawerItemDefaults.colors(selectedTextColor = getTagColor(ctx)),
                            modifier = Modifier.padding(vertical = 2.dp)
                        )
                    }

                    item {
                        NavigationDrawerItem(
                            label = { Text("+ Nueva Etiqueta") },
                            selected = false,
                            onClick = {
                                scope.launch { drawerState.close() }
                                newContextDialogOpen = true
                            },
                            modifier = Modifier.padding(vertical = 2.dp)
                        )
                    }
                }
            }
        }
    ) {
        Scaffold(
            snackbarHost = { SnackbarHost(snackbarHostState) },
            topBar = {
                val activeParent = uiState.activeSubtaskParent
                TopAppBar(
                    title = {
                        if (activeParent != null) {
                            Text(
                                text = "Detalle y Subtareas",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1,
                                softWrap = false,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    },
                    navigationIcon = {
                        if (activeParent != null) {
                            IconButton(onClick = { viewModel.exitSubtaskFocus() }) {
                                Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Volver a la lista")
                            }
                        } else {
                            IconButton(onClick = { scope.launch { drawerState.open() } }) {
                                Icon(Icons.Default.Menu, contentDescription = "Menú")
                            }
                        }
                    },
                    actions = {
                        // Copy visible tasks and subtasks as clean plain text
                        IconButton(onClick = {
                            val visible = getFilteredTasks(uiState)
                            val plainText = TaskTextFormatter.formatTasksListWithSubtasksPlainText(
                                visibleTasks = visible,
                                allTasks = uiState.tasks,
                                activeParent = activeParent
                            )
                            copyPlainTextToClipboard(context, plainText)
                        }) {
                            Icon(Icons.Outlined.ContentCopy, contentDescription = "Copiar tareas en texto")
                        }

                        // Dashboard button right next to Copy icon
                        IconButton(onClick = onNavigateToDashboard) {
                            Icon(Icons.Default.Dashboard, contentDescription = "Panel de control")
                        }

                        // Sync button with spinner
                        val isSyncing = uiState.syncStatus == SyncStatus.SYNCING
                        val infiniteTransition = rememberInfiniteTransition(label = "sync")
                        val angle by infiniteTransition.animateFloat(
                            initialValue = 0f,
                            targetValue = 360f,
                            animationSpec = infiniteRepeatable(tween(1000, easing = LinearEasing), RepeatMode.Restart),
                            label = "spin"
                        )

                        IconButton(onClick = { viewModel.syncWithWebDav() }) {
                            Icon(
                                imageVector = Icons.Default.Sync,
                                contentDescription = "Sincronizar",
                                modifier = if (isSyncing) Modifier.rotate(angle) else Modifier
                            )
                        }

                        // Sync Status dot
                        val statusDotColor = when (uiState.syncStatus) {
                            SyncStatus.SAVED -> SuccessGreen
                            SyncStatus.UNSAVED -> WarningOrange
                            SyncStatus.SYNCING -> LinkBlue
                            SyncStatus.ERROR -> MaterialTheme.colorScheme.error
                        }
                        Box(
                            modifier = Modifier
                                .size(8.dp)
                                .clip(CircleShape)
                                .background(statusDotColor)
                        )

                        Spacer(modifier = Modifier.width(6.dp))

                        // Overflow menu
                        IconButton(onClick = { optionsMenuExpanded = true }) {
                            Icon(Icons.Default.MoreVert, contentDescription = "Opciones")
                        }

                        DropdownMenu(
                            expanded = optionsMenuExpanded,
                            onDismissRequest = { optionsMenuExpanded = false }
                        ) {
                            if (uiState.availableLists.isNotEmpty()) {
                                Text(
                                    text = "Listas (todo.txt)",
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp)
                                )
                                uiState.availableLists.forEach { profile ->
                                    val isActive = profile.id == uiState.activeListId
                                    DropdownMenuItem(
                                        text = {
                                            Text(
                                                text = profile.name,
                                                fontWeight = if (isActive) FontWeight.Bold else FontWeight.Normal,
                                                color = if (isActive) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface
                                            )
                                        },
                                        leadingIcon = {
                                            Icon(
                                                imageVector = if (isActive) Icons.Default.Check else Icons.AutoMirrored.Filled.List,
                                                contentDescription = null,
                                                tint = if (isActive) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        },
                                        onClick = {
                                            optionsMenuExpanded = false
                                            if (!isActive) {
                                                viewModel.selectTaskList(profile.id)
                                            }
                                        }
                                    )
                                }
                                HorizontalDivider()
                            }
                            DropdownMenuItem(
                                text = { Text("Anclar Proyectos y Contextos") },
                                leadingIcon = {
                                    Icon(
                                        imageVector = if (uiState.showPinActions) Icons.Default.CheckBox else Icons.Default.CheckBoxOutlineBlank,
                                        contentDescription = null,
                                        tint = if (uiState.showPinActions) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                },
                                onClick = {
                                    viewModel.toggleShowPinActions()
                                }
                            )
                            DropdownMenuItem(
                                text = { Text("Mostrar imágenes") },
                                leadingIcon = {
                                    Icon(
                                        imageVector = if (uiState.showImages) Icons.Default.CheckBox else Icons.Default.CheckBoxOutlineBlank,
                                        contentDescription = null,
                                        tint = if (uiState.showImages) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                },
                                onClick = {
                                    viewModel.toggleShowImages()
                                }
                            )
                            DropdownMenuItem(
                                text = { Text("Mostrar favicons") },
                                leadingIcon = {
                                    Icon(
                                        imageVector = if (uiState.showFavicons) Icons.Default.CheckBox else Icons.Default.CheckBoxOutlineBlank,
                                        contentDescription = null,
                                        tint = if (uiState.showFavicons) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                },
                                onClick = {
                                    viewModel.toggleShowFavicons()
                                }
                            )
                            DropdownMenuItem(
                                text = { Text("Resubir audios") },
                                leadingIcon = {
                                    Icon(
                                        imageVector = Icons.Default.CloudUpload,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.primary
                                    )
                                },
                                onClick = {
                                    optionsMenuExpanded = false
                                    viewModel.reuploadMissingAudios()
                                }
                            )
                            DropdownMenuItem(
                                text = { Text("Transcribir audios") },
                                leadingIcon = {
                                    Icon(
                                        imageVector = Icons.Default.GraphicEq,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.primary
                                    )
                                },
                                onClick = {
                                    optionsMenuExpanded = false
                                    val rawUrl = uiState.audioTranscriptionUrl.trim()
                                        .ifBlank { "http://192.168.1.116:8439/" }
                                    val targetUrl = if (rawUrl.startsWith("http://", ignoreCase = true) ||
                                        rawUrl.startsWith("https://", ignoreCase = true)
                                    ) {
                                        rawUrl
                                    } else {
                                        "http://$rawUrl"
                                    }
                                    runCatching {
                                        val browserIntent = Intent(Intent.ACTION_VIEW, Uri.parse(targetUrl)).apply {
                                            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                                        }
                                        context.startActivity(browserIntent)
                                    }.onFailure {
                                        Toast.makeText(
                                            context,
                                            "No se pudo abrir la URL en el navegador: $targetUrl",
                                            Toast.LENGTH_SHORT
                                        ).show()
                                    }
                                }
                            )
                            DropdownMenuItem(
                                text = { Text("Transcribir audios sin transcripción") },
                                leadingIcon = {
                                    Icon(
                                        imageVector = Icons.Default.TextSnippet,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.primary
                                    )
                                },
                                onClick = {
                                    optionsMenuExpanded = false
                                    val pendingRefs = viewModel.getUntranscribedAudioRefs()
                                    if (pendingRefs.isEmpty()) {
                                        Toast.makeText(
                                            context,
                                            "Todos los audios ya tienen transcripción",
                                            Toast.LENGTH_SHORT
                                        ).show()
                                    } else {
                                        batchAudioRefsToTranscribe = pendingRefs
                                    }
                                }
                            )
                            DropdownMenuItem(
                                text = { Text("Limpiar markdowns huérfanos") },
                                leadingIcon = {
                                    Icon(
                                        imageVector = Icons.Outlined.CleaningServices,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.primary
                                    )
                                },
                                onClick = {
                                    optionsMenuExpanded = false
                                    showOrphanMarkdownCleanupDialog = true
                                }
                            )
                            HorizontalDivider()
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 12.dp, vertical = 6.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = "Texto (${(uiState.fontScale * 100).roundToInt()}%)",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    OutlinedButton(
                                        onClick = { viewModel.decreaseFontScale() },
                                        enabled = uiState.fontScale > 0.76f,
                                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 2.dp),
                                        modifier = Modifier.height(34.dp)
                                    ) {
                                        Text("-a", fontWeight = FontWeight.Bold)
                                    }
                                    OutlinedButton(
                                        onClick = { viewModel.increaseFontScale() },
                                        enabled = uiState.fontScale < 1.54f,
                                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 2.dp),
                                        modifier = Modifier.height(34.dp)
                                    ) {
                                        Text("+A", fontWeight = FontWeight.Bold)
                                    }
                                }
                            }
                            DropdownMenuItem(
                                text = { Text("Estadísticas (Your Agenda)") },
                                leadingIcon = { Icon(Icons.Default.BarChart, contentDescription = null, tint = MaterialTheme.colorScheme.primary) },
                                onClick = {
                                    optionsMenuExpanded = false
                                    onNavigateToStats()
                                }
                            )
                            DropdownMenuItem(
                                text = { Text("Ajustes WebDAV y Proxy") },
                                leadingIcon = { Icon(Icons.Default.Settings, contentDescription = null) },
                                onClick = {
                                    optionsMenuExpanded = false
                                    onNavigateToSettings()
                                }
                            )
                        }
                    },
                    colors = TopAppBarDefaults.topAppBarColors(
                        containerColor = MaterialTheme.colorScheme.surface
                    )
                )
            }
        ) { paddingValues ->
            val activeParent = uiState.activeSubtaskParent
            Column(
                modifier = modifier
                    .fillMaxSize()
                    .padding(paddingValues)
            ) {
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp)
                ) {
                    // View Header
                    val filteredTasks = remember(uiState) { getFilteredTasks(uiState) }
                    val audioEntries = remember(uiState.tasks, uiState.currentFilter) {
                        if (uiState.currentFilter == FilterType.Audios) buildAudioTaskEntries(uiState.tasks) else emptyList()
                    }
                    val isWeeklyFilter = uiState.currentFilter == FilterType.Today ||
                        uiState.currentFilter == FilterType.Yesterday ||
                        uiState.currentFilter == FilterType.Past7Days

                if (activeParent == null) {
                    val headerTitle = remember(uiState.currentFilter, uiState.selectedWeekDate) {
                        resolveHeaderTitle(uiState.currentFilter, uiState.selectedWeekDate)
                    }
                    val totalDurationMinutes = remember(filteredTasks) {
                        filteredTasks.sumOf { it.spentMinutes }
                    }

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 12.dp, bottom = if (isWeeklyFilter) 8.dp else 12.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalArrangement = Arrangement.Center
                            ) {
                                Text(
                                    text = headerTitle,
                                    style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                                    modifier = Modifier.align(Alignment.CenterVertically)
                                )
                                if (isWeeklyFilter) {
                                    SummaryStatPill(
                                        icon = Icons.Default.CheckCircle,
                                        text = "${filteredTasks.size}"
                                    )
                                    val timeSummary = if (totalDurationMinutes >= 60) {
                                        val hrs = totalDurationMinutes / 60
                                        val rem = totalDurationMinutes % 60
                                        if (rem == 0) "$hrs h" else "$hrs h $rem min"
                                    } else {
                                        "$totalDurationMinutes min"
                                    }
                                    SummaryStatPill(
                                        icon = Icons.Default.Schedule,
                                        text = timeSummary
                                    )
                                }
                            }
                            if (!isWeeklyFilter) {
                                val countLabel = if (uiState.currentFilter == FilterType.Audios) {
                                    if (audioEntries.size == 1) "1 audio" else "${audioEntries.size} audios"
                                } else {
                                    "${filteredTasks.size} tareas"
                                }
                                Text(
                                    text = countLabel,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }

                        Row(verticalAlignment = Alignment.CenterVertically) {
                            IconButton(
                                onClick = { importUrlDialogOpen = true },
                                modifier = Modifier
                                    .clip(CircleShape)
                                    .background(MaterialTheme.colorScheme.surfaceVariant)
                            ) {
                                Icon(Icons.Default.Link, contentDescription = "Importar URL", tint = MaterialTheme.colorScheme.primary)
                            }
                            Spacer(modifier = Modifier.width(8.dp))
                            IconButton(
                                onClick = { showNewTaskSheet = true },
                                modifier = Modifier
                                    .clip(CircleShape)
                                    .background(MaterialTheme.colorScheme.surfaceVariant)
                            ) {
                                Icon(Icons.Default.Add, contentDescription = "Añadir tarea rápida", tint = MaterialTheme.colorScheme.primary)
                            }
                        }
                    }

                    if (uiState.currentFilter is FilterType.Project || uiState.currentFilter is FilterType.Context) {
                        val isProjectSection = uiState.currentFilter is FilterType.Project
                        OutlinedTextField(
                            value = uiState.sectionSearchQuery,
                            onValueChange = { viewModel.updateSectionSearchQuery(it) },
                            placeholder = {
                                Text(
                                    if (isProjectSection) "Buscar tareas en este proyecto..."
                                    else "Buscar tareas en este contexto..."
                                )
                            },
                            leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
                            trailingIcon = {
                                if (uiState.sectionSearchQuery.isNotEmpty()) {
                                    IconButton(onClick = { viewModel.updateSectionSearchQuery("") }) {
                                        Icon(Icons.Default.Close, contentDescription = "Limpiar búsqueda")
                                    }
                                }
                            },
                            singleLine = true,
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(bottom = 10.dp)
                                .testTag("section_search_input")
                        )
                    }

                    if (uiState.currentFilter == FilterType.Done) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(bottom = 10.dp),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Button(
                                onClick = { viewModel.deleteCompletedTasks() },
                                colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error)
                            ) {
                                Text("Borrar", fontSize = 12.sp)
                            }
                            Button(
                                onClick = { viewModel.archiveCompletedTasks() }
                            ) {
                                Text("Archivar", fontSize = 12.sp)
                            }
                        }
                    }

                    if (isWeeklyFilter) {
                        WeeklyDayStrip(
                            filter = uiState.currentFilter,
                            selectedDate = uiState.selectedWeekDate,
                            allTasks = uiState.tasks,
                            onSelectDate = { viewModel.selectWeekDate(it) }
                        )
                    }
                } else {
                    val allSubtasksForParent = remember(activeParent, uiState.tasks) {
                        viewModel.getSubtasksForTask(activeParent, uiState.tasks)
                    }
                    // Maximized Parent Task Detail Card & Quick Subtask Entry
                    Spacer(modifier = Modifier.height(8.dp))
                    Surface(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(bottom = 12.dp),
                        shape = RoundedCornerShape(12.dp),
                        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.65f),
                        border = androidx.compose.foundation.BorderStroke(
                            1.dp,
                            MaterialTheme.colorScheme.primary.copy(alpha = 0.3f)
                        ),
                        tonalElevation = 1.dp
                    ) {
                        Column(modifier = Modifier.padding(12.dp)) {
                            Text(
                                text = "TAREA PRINCIPAL",
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.primary
                            )
                            Spacer(modifier = Modifier.height(4.dp))
                            TaskItemRow(
                                task = activeParent,
                                subtasks = allSubtasksForParent,
                                isMaximizedHeader = true,
                                isExpanded = true,
                                isTracking = uiState.activeTimeTrackingTaskId == activeParent.id,
                                trackingSeconds = uiState.activeTimeElapsedSeconds,
                                showImages = uiState.showImages,
                                showFavicons = uiState.showFavicons,
                                availableProjects = uiState.projectCounts.keys.toList(),
                                availableContexts = uiState.contextCounts.keys.toList(),
                                onToggleComplete = { viewModel.toggleTaskCompleted(activeParent) },
                                onToggleExpand = {},
                                onOpenSubtaskFocus = {},
                                onQuickAddSubtask = {
                                    subtaskComposerInitialPanel = ComposerPanel.NONE
                                    subtaskComposerDetailsExpanded = false
                                    subtaskComposerTriggerVoice = false
                                    subtaskComposerTriggerImage = false
                                    parentForQuickSubtask = activeParent
                                },
                                onCopyTask = {
                                    copyPlainTextToClipboard(
                                        context,
                                        TaskTextFormatter.formatTaskWithSubtasksPlainText(activeParent, uiState.tasks)
                                    )
                                },
                                onEditTask = { taskToEdit = activeParent },
                                onDeleteTask = { viewModel.deleteTask(activeParent.id) },
                                onReschedule = { taskToReschedule = activeParent },
                                onSetPriority = { viewModel.setTaskPriority(activeParent, it) },
                                onSetProject = { viewModel.setTaskProject(activeParent, it) },
                                onSetContext = { viewModel.setTaskContext(activeParent, it) },
                                onToggleTimeTracker = { viewModel.toggleTimeTracker(activeParent.id) },
                                onOpenMarkdownFile = onOpenMarkdownFile,
                                onEnsureLocalImage = { viewModel.ensureLocalImageAvailable(it) },
                                activeTranscriptions = uiState.activeTranscriptions,
                                transcriptRevision = uiState.transcriptRevision,
                                onTranscribeAudio = { audioRefToTranscribe = it }
                            )
                            if (allSubtasksForParent.isNotEmpty()) {
                                Spacer(modifier = Modifier.height(8.dp))
                                OutlinedTextField(
                                    value = uiState.subtaskSearchQuery,
                                    onValueChange = { viewModel.updateSubtaskSearchQuery(it) },
                                    placeholder = { Text("Buscar subtareas...") },
                                    leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
                                    trailingIcon = {
                                        if (uiState.subtaskSearchQuery.isNotEmpty()) {
                                            IconButton(onClick = { viewModel.updateSubtaskSearchQuery("") }) {
                                                Icon(Icons.Default.Close, contentDescription = "Limpiar búsqueda de subtareas")
                                            }
                                        }
                                    },
                                    singleLine = true,
                                    shape = RoundedCornerShape(10.dp),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .testTag("subtask_search_input")
                                )
                            }
                        }
                    }

                    val completedAllSubs = allSubtasksForParent.count { it.isCompleted }
                    val subtaskAudioPaths = remember(allSubtasksForParent) {
                        allSubtasksForParent.mapNotNull { extractTaskMedia(it.text).audioPath }
                    }
                    var isMergingMaximizedAudios by remember { mutableStateOf(false) }

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(bottom = 6.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        val subtasksHeaderLabel = if (uiState.subtaskSearchQuery.isNotBlank()) {
                            "Subtareas (${filteredTasks.size} de ${allSubtasksForParent.size})"
                        } else {
                            "Subtareas (${allSubtasksForParent.size})"
                        }
                        Text(
                            text = subtasksHeaderLabel,
                            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold)
                        )
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            if (subtaskAudioPaths.isNotEmpty()) {
                                Surface(
                                    shape = RoundedCornerShape(16.dp),
                                    color = MaterialTheme.colorScheme.primaryContainer,
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(16.dp))
                                        .clickable(enabled = !isMergingMaximizedAudios) {
                                            scope.launch {
                                                isMergingMaximizedAudios = true
                                                VoiceAudioStorage.mergeAndShareAudioFiles(context, subtaskAudioPaths)
                                                isMergingMaximizedAudios = false
                                            }
                                        }
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(5.dp)
                                    ) {
                                        if (isMergingMaximizedAudios) {
                                            CircularProgressIndicator(
                                                modifier = Modifier.size(13.dp),
                                                strokeWidth = 1.8.dp,
                                                color = MaterialTheme.colorScheme.primary
                                            )
                                        } else {
                                            Icon(
                                                imageVector = Icons.Default.Share,
                                                contentDescription = "Compartir audios en uno",
                                                tint = MaterialTheme.colorScheme.primary,
                                                modifier = Modifier.size(14.dp)
                                            )
                                        }
                                        Text(
                                            text = if (subtaskAudioPaths.size > 1) {
                                                "Unir y compartir (${subtaskAudioPaths.size})"
                                            } else {
                                                "Compartir audio"
                                            },
                                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                            color = MaterialTheme.colorScheme.onPrimaryContainer
                                        )
                                    }
                                }
                            }
                            if (allSubtasksForParent.isNotEmpty()) {
                                Text(
                                    text = "$completedAllSubs/${allSubtasksForParent.size} completadas",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                    if (allSubtasksForParent.isNotEmpty()) {
                        LinearProgressIndicator(
                            progress = { completedAllSubs.toFloat() / allSubtasksForParent.size.toFloat() },
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(bottom = 8.dp)
                                .clip(RoundedCornerShape(4.dp))
                        )
                        if (filteredTasks.isEmpty() && uiState.subtaskSearchQuery.isNotBlank()) {
                            Text(
                                text = "No hay subtareas que coincidan con \"${uiState.subtaskSearchQuery}\"",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(vertical = 12.dp)
                            )
                        }
                    } else {
                        Text(
                            text = "Sin subtareas aún. Toca Nueva subtarea abajo o + para crear una.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(vertical = 12.dp)
                        )
                    }
                }

                // Flat one-after-another Audios view OR Grouped Tasks List
                if (activeParent == null && uiState.currentFilter == FilterType.Audios) {
                    AudioTaskListContent(
                        entries = audioEntries,
                        onToggleComplete = { viewModel.toggleTaskCompleted(it) },
                        onEditTask = { taskToEdit = it },
                        onDeleteTask = { viewModel.deleteTask(it.id) },
                        onOpenParentTask = { viewModel.openSubtaskFocus(it) },
                        activeTranscriptions = uiState.activeTranscriptions,
                        transcriptRevision = uiState.transcriptRevision,
                        onTranscribeAudio = { audioRefToTranscribe = it },
                        onTranscribeUntranscribed = { refs -> batchAudioRefsToTranscribe = refs },
                        modifier = Modifier.weight(1f)
                    )
                } else {
                    val groups = remember(filteredTasks, uiState.currentFilter, uiState.selectedWeekDate) {
                        groupTasks(filteredTasks, uiState.currentFilter, uiState.selectedWeekDate)
                    }
                    val lazyListState = rememberLazyListState()
                    val haptic = LocalHapticFeedback.current

                    var draggedGroupKey by remember { mutableStateOf<String?>(null) }
                    var draggedTaskId by remember { mutableStateOf<Long?>(null) }
                    var dragOffsetY by remember { mutableFloatStateOf(0f) }
                    var dragInitialOrder by remember { mutableStateOf<List<TaskItem>>(emptyList()) }
                    var liveGroupOrders by remember { mutableStateOf<Map<String, List<TaskItem>>>(emptyMap()) }

                    var subDraggedTaskId by remember { mutableStateOf<Long?>(null) }
                    var subDragOffsetY by remember { mutableFloatStateOf(0f) }
                    var subDragInitialOrder by remember { mutableStateOf<List<TaskItem>>(emptyList()) }
                    var liveSubOrders by remember { mutableStateOf<Map<Long, List<TaskItem>>>(emptyMap()) }
                    val subItemHeights = remember { mutableMapOf<Long, Int>() }

                    LazyColumn(
                        state = lazyListState,
                        modifier = Modifier.weight(1f),
                        contentPadding = PaddingValues(bottom = 80.dp)
                    ) {
                        groups.forEach { (groupTitle, tasksInGroup) ->
                            val isCollapsed = uiState.collapsedGroupKeys.contains(groupTitle)
                            val displayedGroupTasks = liveGroupOrders[groupTitle] ?: tasksInGroup

                            item(key = "header_$groupTitle") {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clickable { viewModel.toggleGroup(groupTitle) }
                                        .padding(vertical = 8.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Row(
                                        modifier = Modifier.weight(1f),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Icon(
                                            imageVector = Icons.Default.KeyboardArrowDown,
                                            contentDescription = null,
                                            modifier = Modifier
                                                .size(18.dp)
                                                .rotate(if (isCollapsed) -90f else 0f)
                                        )
                                        Spacer(modifier = Modifier.width(6.dp))
                                        val sectionIcon = when (groupTitle) {
                                            "Mañana" -> Icons.Default.WbTwilight
                                            "Tarde" -> Icons.Default.WbSunny
                                            "Noche" -> Icons.Default.NightsStay
                                            else -> null
                                        }
                                        if (sectionIcon != null) {
                                            Icon(
                                                imageVector = sectionIcon,
                                                contentDescription = null,
                                                modifier = Modifier.size(16.dp),
                                                tint = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                            Spacer(modifier = Modifier.width(6.dp))
                                        }
                                        Text(
                                            text = groupTitle,
                                            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                                            color = if (groupTitle == "Vencidas") MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
                                            maxLines = 2,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                }
                            }

                            if (!isCollapsed) {
                                items(displayedGroupTasks, key = { it.id }) { task ->
                                    val subtasks = remember(task.id, uiState.tasks) {
                                        viewModel.getSubtasksForTask(task, uiState.tasks)
                                    }
                                    val isExpanded = uiState.expandedParentTaskIds.contains(task.id)
                                    val isDragging = draggedTaskId == task.id

                                    val latestTask by rememberUpdatedState(task)
                                    val latestGroupTasks by rememberUpdatedState(displayedGroupTasks)
                                    val latestGroupKey by rememberUpdatedState(groupTitle)

                                    fun startGroupDrag() {
                                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                        draggedGroupKey = latestGroupKey
                                        draggedTaskId = latestTask.id
                                        dragOffsetY = 0f
                                        dragInitialOrder = latestGroupTasks
                                        liveGroupOrders = mapOf(latestGroupKey to latestGroupTasks)
                                    }

                                    fun stepGroupDrag(deltaY: Float) {
                                        if (draggedTaskId != latestTask.id) return
                                        dragOffsetY += deltaY
                                        val activeList = liveGroupOrders[latestGroupKey] ?: latestGroupTasks
                                        val fromIdx = activeList.indexOfFirst { it.id == latestTask.id }
                                        if (fromIdx == -1) return
                                        val visibleInfos = lazyListState.layoutInfo.visibleItemsInfo
                                        val currentInfo = visibleInfos.find { it.key == latestTask.id } ?: return
                                        val draggedCenter = currentInfo.offset + currentInfo.size / 2f + dragOffsetY

                                        val candidateIdx = when {
                                            dragOffsetY < 0f && fromIdx > 0 -> fromIdx - 1
                                            dragOffsetY > 0f && fromIdx < activeList.lastIndex -> fromIdx + 1
                                            else -> -1
                                        }
                                        if (candidateIdx != -1) {
                                            val neighbor = activeList[candidateIdx]
                                            val neighborInfo = visibleInfos.find { it.key == neighbor.id }
                                            if (neighborInfo != null) {
                                                val neighborCenter = neighborInfo.offset + neighborInfo.size / 2f
                                                val crossed = (candidateIdx < fromIdx && draggedCenter < neighborCenter) ||
                                                    (candidateIdx > fromIdx && draggedCenter > neighborCenter)
                                                if (crossed) {
                                                    if (TaskOrdering.samePriorityBucket(activeList[fromIdx], neighbor)) {
                                                        val reordered = TaskOrdering.reorderGroupWithinPriority(
                                                            groupTasks = activeList,
                                                            fromIndex = fromIdx,
                                                            toIndex = candidateIdx
                                                        )
                                                        liveGroupOrders = mapOf(latestGroupKey to reordered)
                                                        dragOffsetY += (currentInfo.offset - neighborInfo.offset).toFloat()
                                                    } else {
                                                        val maxPull = (currentInfo.size * 0.2f).coerceAtLeast(14f)
                                                        dragOffsetY = dragOffsetY.coerceIn(-maxPull, maxPull)
                                                    }
                                                }
                                            }
                                        }
                                    }

                                    fun finishGroupDrag() {
                                        val finalList = liveGroupOrders[latestGroupKey]
                                        val initialIds = dragInitialOrder.map { it.id }
                                        draggedTaskId = null
                                        draggedGroupKey = null
                                        dragOffsetY = 0f
                                        dragInitialOrder = emptyList()
                                        liveGroupOrders = emptyMap()
                                        if (finalList != null && finalList.map { it.id } != initialIds) {
                                            viewModel.reorderGroupTasks(finalList)
                                        }
                                    }

                                    val handleDragModifier = Modifier.pointerInput(task.id, groupTitle) {
                                        detectDragGestures(
                                            onDragStart = { startGroupDrag() },
                                            onDrag = { change, dragAmount ->
                                                change.consume()
                                                stepGroupDrag(dragAmount.y)
                                            },
                                            onDragEnd = { finishGroupDrag() },
                                            onDragCancel = { finishGroupDrag() }
                                        )
                                    }

                                    val cardDragModifier = Modifier
                                        .zIndex(if (isDragging) 10f else 0f)
                                        .graphicsLayer {
                                            if (isDragging) {
                                                translationY = dragOffsetY
                                                scaleX = 1.015f
                                                scaleY = 1.015f
                                            }
                                        }
                                        .pointerInput(task.id, groupTitle) {
                                            detectDragGesturesAfterLongPress(
                                                onDragStart = { startGroupDrag() },
                                                onDrag = { change, dragAmount ->
                                                    change.consume()
                                                    stepGroupDrag(dragAmount.y)
                                                },
                                                onDragEnd = { finishGroupDrag() },
                                                onDragCancel = { finishGroupDrag() }
                                            )
                                        }

                                    TaskItemRow(
                                        task = task,
                                        subtasks = subtasks,
                                        isSubtaskRow = activeParent != null,
                                        isExpanded = isExpanded,
                                        isDragging = isDragging,
                                        dragHandleModifier = handleDragModifier,
                                        isTracking = uiState.activeTimeTrackingTaskId == task.id,
                                        trackingSeconds = uiState.activeTimeElapsedSeconds,
                                        showImages = uiState.showImages,
                                        showFavicons = uiState.showFavicons,
                                        availableProjects = uiState.projectCounts.keys.toList(),
                                        availableContexts = uiState.contextCounts.keys.toList(),
                                        onToggleComplete = { viewModel.toggleTaskCompleted(task) },
                                        onToggleExpand = { viewModel.toggleSubtasksExpanded(task.id) },
                                        onOpenSubtaskFocus = { viewModel.openSubtaskFocus(task) },
                                        onQuickAddSubtask = {
                                            subtaskComposerInitialPanel = ComposerPanel.NONE
                                            subtaskComposerDetailsExpanded = false
                                            subtaskComposerTriggerVoice = false
                                            subtaskComposerTriggerImage = false
                                            parentForQuickSubtask = task
                                        },
                                        onCopyTask = {
                                            copyPlainTextToClipboard(
                                                context,
                                                TaskTextFormatter.formatTaskWithSubtasksPlainText(task, uiState.tasks)
                                            )
                                        },
                                        onEditTask = { taskToEdit = task },
                                        onDeleteTask = { viewModel.deleteTask(task.id) },
                                        onReschedule = { taskToReschedule = task },
                                        onSetPriority = { viewModel.setTaskPriority(task, it) },
                                        onSetProject = { viewModel.setTaskProject(task, it) },
                                        onSetContext = { viewModel.setTaskContext(task, it) },
                                        onToggleTimeTracker = { viewModel.toggleTimeTracker(task.id) },
                                        onOpenMarkdownFile = onOpenMarkdownFile,
                                        onEnsureLocalImage = { viewModel.ensureLocalImageAvailable(it) },
                                        activeTranscriptions = uiState.activeTranscriptions,
                                        transcriptRevision = uiState.transcriptRevision,
                                        onTranscribeAudio = { audioRefToTranscribe = it },
                                        modifier = cardDragModifier
                                    )

                                    // Inline subtasks rendering (also supports drag-and-drop within priority)
                                    if (activeParent == null && isExpanded && subtasks.isNotEmpty()) {
                                        val displayedSubtasks = liveSubOrders[task.id] ?: subtasks
                                        Column(modifier = Modifier.padding(start = 24.dp)) {
                                            displayedSubtasks.forEach { sub ->
                                                val isSubDragging = subDraggedTaskId == sub.id
                                                val latestSub by rememberUpdatedState(sub)
                                                val latestSubList by rememberUpdatedState(displayedSubtasks)
                                                val latestParentId by rememberUpdatedState(task.id)

                                                fun startInlineSubDrag() {
                                                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                                    subDraggedTaskId = latestSub.id
                                                    subDragOffsetY = 0f
                                                    subDragInitialOrder = latestSubList
                                                    liveSubOrders = mapOf(latestParentId to latestSubList)
                                                }

                                                fun stepInlineSubDrag(deltaY: Float) {
                                                    if (subDraggedTaskId != latestSub.id) return
                                                    subDragOffsetY += deltaY
                                                    val activeSubs = liveSubOrders[latestParentId] ?: latestSubList
                                                    val fromIdx = activeSubs.indexOfFirst { it.id == latestSub.id }
                                                    if (fromIdx == -1) return
                                                    val candidateIdx = when {
                                                        subDragOffsetY < 0f && fromIdx > 0 -> fromIdx - 1
                                                        subDragOffsetY > 0f && fromIdx < activeSubs.lastIndex -> fromIdx + 1
                                                        else -> -1
                                                    }
                                                    if (candidateIdx != -1) {
                                                        val neighbor = activeSubs[candidateIdx]
                                                        val neighborHeight = (subItemHeights[neighbor.id] ?: 110).toFloat()
                                                        val threshold = neighborHeight * 0.65f
                                                        val crossed = kotlin.math.abs(subDragOffsetY) > threshold
                                                        if (crossed) {
                                                            if (TaskOrdering.samePriorityBucket(activeSubs[fromIdx], neighbor)) {
                                                                val reordered = TaskOrdering.reorderGroupWithinPriority(
                                                                    groupTasks = activeSubs,
                                                                    fromIndex = fromIdx,
                                                                    toIndex = candidateIdx
                                                                )
                                                                liveSubOrders = mapOf(latestParentId to reordered)
                                                                subDragOffsetY += if (candidateIdx < fromIdx) neighborHeight else -neighborHeight
                                                            } else {
                                                                val maxPull = (neighborHeight * 0.22f).coerceAtLeast(12f)
                                                                subDragOffsetY = subDragOffsetY.coerceIn(-maxPull, maxPull)
                                                            }
                                                        }
                                                    }
                                                }

                                                fun finishInlineSubDrag() {
                                                    val finalList = liveSubOrders[latestParentId]
                                                    val initialIds = subDragInitialOrder.map { it.id }
                                                    subDraggedTaskId = null
                                                    subDragOffsetY = 0f
                                                    subDragInitialOrder = emptyList()
                                                    liveSubOrders = emptyMap()
                                                    if (finalList != null && finalList.map { it.id } != initialIds) {
                                                        viewModel.reorderGroupTasks(finalList)
                                                    }
                                                }

                                                val subHandleMod = Modifier.pointerInput(sub.id, task.id) {
                                                    detectDragGestures(
                                                        onDragStart = { startInlineSubDrag() },
                                                        onDrag = { change, dragAmount ->
                                                            change.consume()
                                                            stepInlineSubDrag(dragAmount.y)
                                                        },
                                                        onDragEnd = { finishInlineSubDrag() },
                                                        onDragCancel = { finishInlineSubDrag() }
                                                    )
                                                }

                                                val subRowMod = Modifier
                                                    .onSizeChanged { subItemHeights[sub.id] = it.height }
                                                    .zIndex(if (isSubDragging) 10f else 0f)
                                                    .graphicsLayer {
                                                        if (isSubDragging) {
                                                            translationY = subDragOffsetY
                                                            scaleX = 1.015f
                                                            scaleY = 1.015f
                                                        }
                                                    }
                                                    .pointerInput(sub.id, task.id) {
                                                        detectDragGesturesAfterLongPress(
                                                            onDragStart = { startInlineSubDrag() },
                                                            onDrag = { change, dragAmount ->
                                                                change.consume()
                                                                stepInlineSubDrag(dragAmount.y)
                                                            },
                                                            onDragEnd = { finishInlineSubDrag() },
                                                            onDragCancel = { finishInlineSubDrag() }
                                                        )
                                                    }

                                                TaskItemRow(
                                                    task = sub,
                                                    subtasks = emptyList(),
                                                    isSubtaskRow = true,
                                                    isDragging = isSubDragging,
                                                    dragHandleModifier = subHandleMod,
                                                    showImages = uiState.showImages,
                                                    showFavicons = uiState.showFavicons,
                                                    onToggleComplete = { viewModel.toggleTaskCompleted(sub) },
                                                    onToggleExpand = {},
                                                    onOpenSubtaskFocus = {},
                                                    onCopyTask = {
                                                        copyPlainTextToClipboard(
                                                            context,
                                                            TaskTextFormatter.toPlainText(sub)
                                                        )
                                                    },
                                                    onEditTask = { taskToEdit = sub },
                                                    onDeleteTask = { viewModel.deleteTask(sub.id) },
                                                    onReschedule = { taskToReschedule = sub },
                                                    onSetPriority = { viewModel.setTaskPriority(sub, it) },
                                                    onSetProject = {},
                                                    onSetContext = {},
                                                    onToggleTimeTracker = {},
                                                    onOpenMarkdownFile = onOpenMarkdownFile,
                                                    onEnsureLocalImage = { viewModel.ensureLocalImageAvailable(it) },
                                                    activeTranscriptions = uiState.activeTranscriptions,
                                                    transcriptRevision = uiState.transcriptRevision,
                                                    onTranscribeAudio = { audioRefToTranscribe = it },
                                                    modifier = subRowMod
                                                )
                                            }
                                        }
                                    }

                                    if (activeParent != null) {
                                        HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.2f))
                                    }
                                }
                            }
                        }
                    }
                }
                }

                if (activeParent != null) {
                    BottomSubtaskComposerBar(
                        onOpenComposer = { panel, details, voice, image ->
                            subtaskComposerInitialPanel = panel
                            subtaskComposerDetailsExpanded = details
                            subtaskComposerTriggerVoice = voice
                            subtaskComposerTriggerImage = image
                            parentForQuickSubtask = activeParent
                        }
                    )
                }
            }
        }
    }

    // Dialogs
    if (showNewTaskSheet) {
        val defaultDueDate = when (uiState.currentFilter) {
            FilterType.Today, FilterType.Yesterday, FilterType.Past7Days ->
                uiState.selectedWeekDate ?: TodoTxtParser.getTodayString()
            else -> null
        }
        val defaultPriority = if (uiState.currentFilter == FilterType.High) "A" else null
        QuickNewTaskDialog(
            initialDueDate = defaultDueDate,
            initialPriority = defaultPriority,
            availableProjects = uiState.projectCounts.keys.toList(),
            availableContexts = uiState.contextCounts.keys.toList(),
            availableMarkdownFiles = uiState.availableMarkdownFiles,
            onCreateMarkdownFile = { name, onCreated -> viewModel.createMarkdownFile(name, onCreated) },
            onDismiss = { showNewTaskSheet = false },
            onCreate = { rawText, priority, dueDate, startTime, endTime ->
                var finalText = rawText
                when (val filter = uiState.currentFilter) {
                    is FilterType.Project -> if (!finalText.contains("+${filter.projectName}")) {
                        finalText = "$finalText +${filter.projectName}"
                    }
                    is FilterType.Context -> if (!finalText.contains("@${filter.contextName}")) {
                        finalText = "$finalText @${filter.contextName}"
                    }
                    FilterType.Shared -> if (!finalText.contains("+compartido", ignoreCase = true)) {
                        finalText = "$finalText +compartido"
                    }
                    else -> Unit
                }
                viewModel.addCustomTask(
                    rawText = finalText,
                    priority = priority,
                    creationDate = TodoTxtParser.getTodayString(),
                    dueDate = dueDate,
                    startTime = startTime,
                    endTime = endTime
                )
            }
        )
    }

    taskToEdit?.let { task ->
        EditTaskDialog(
            task = task,
            availableProjects = uiState.projectCounts.keys.toList(),
            availableContexts = uiState.contextCounts.keys.toList(),
            availableMarkdownFiles = uiState.availableMarkdownFiles,
            onDismiss = { taskToEdit = null },
            onSave = { viewModel.updateTask(it) },
            onDelete = { viewModel.deleteTask(task.id) },
            onCreateMarkdownFile = { name, onCreated -> viewModel.createMarkdownFile(name, onCreated) }
        )
    }

    taskToReschedule?.let { task ->
        RescheduleDialog(
            currentDate = task.dueDate,
            onDismiss = { taskToReschedule = null },
            onApplyDate = { viewModel.rescheduleTask(task, it) }
        )
    }

    parentForQuickSubtask?.let { parent ->
        AddSubtaskDialog(
            parentTask = parent,
            availableProjects = uiState.projectCounts.keys.toList(),
            availableContexts = uiState.contextCounts.keys.toList(),
            availableMarkdownFiles = uiState.availableMarkdownFiles,
            onCreateMarkdownFile = { name, onCreated -> viewModel.createMarkdownFile(name, onCreated) },
            initialPanel = subtaskComposerInitialPanel,
            initialDetailsExpanded = subtaskComposerDetailsExpanded,
            initialTriggerVoice = subtaskComposerTriggerVoice,
            initialTriggerImage = subtaskComposerTriggerImage,
            onDismiss = {
                parentForQuickSubtask = null
                subtaskComposerInitialPanel = ComposerPanel.NONE
                subtaskComposerDetailsExpanded = false
                subtaskComposerTriggerVoice = false
                subtaskComposerTriggerImage = false
            },
            onAddSubtask = { subText -> viewModel.addSubtaskToParent(parent, subText) },
            onAddCustomSubtask = { rawText, priority, dueDate, startTime, endTime ->
                viewModel.addCustomSubtask(
                    parent = parent,
                    rawText = rawText,
                    priority = priority,
                    dueDate = dueDate,
                    startTime = startTime,
                    endTime = endTime
                )
            }
        )
    }

    if (searchDialogOpen) {
        SearchDialog(
            query = uiState.searchQuery,
            results = uiState.searchResults,
            projectMetrics = uiState.projectMetrics,
            contextMetrics = uiState.contextMetrics,
            selectedProjects = uiState.searchSelectedProjects,
            selectedContexts = uiState.searchSelectedContexts,
            onQueryChange = { viewModel.performSearch(query = it) },
            onToggleProjectFilter = { viewModel.toggleSearchProjectFilter(it) },
            onToggleContextFilter = { viewModel.toggleSearchContextFilter(it) },
            onClearFilters = { viewModel.clearSearchFilters() },
            onSelectTask = { viewModel.navigateToLinkedTask(it) },
            onEditTask = { taskToEdit = it },
            onDismiss = { searchDialogOpen = false }
        )
    }

    if (notificationsDialogOpen) {
        NotificationsDialog(
            notifications = uiState.todayNotifications,
            onSelectTask = { viewModel.navigateToLinkedTask(it) },
            onDismiss = { notificationsDialogOpen = false }
        )
    }

    if (tagCloudDialogOpen) {
        TagCloudDialog(
            projectMetrics = uiState.projectMetrics,
            contextMetrics = uiState.contextMetrics,
            pinnedTags = uiState.pinnedTags,
            showPinActions = uiState.showPinActions,
            onTogglePinTag = { viewModel.togglePinTag(it) },
            onSelectTag = { tag ->
                if (tag.startsWith("+")) viewModel.setFilter(FilterType.Project(tag.substring(1)))
                else if (tag.startsWith("@")) viewModel.setFilter(FilterType.Context(tag.substring(1)))
            },
            onDismiss = { tagCloudDialogOpen = false }
        )
    }

    if (importUrlDialogOpen) {
        ImportUrlDialog(
            onDismiss = { importUrlDialogOpen = false },
            onImport = { url, note -> viewModel.importUrlTask(url, note) }
        )
    }

    // Prompt Dialog for New Project
    if (newProjectDialogOpen) {
        var newProjName by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { newProjectDialogOpen = false },
            title = { Text("Nuevo Proyecto") },
            text = {
                OutlinedTextField(
                    value = newProjName,
                    onValueChange = { newProjName = it },
                    label = { Text("Nombre (sin '+')") },
                    singleLine = true
                )
            },
            confirmButton = {
                Button(onClick = {
                    val clean = newProjName.trim().removePrefix("+").replace(" ", "_")
                    if (clean.isNotBlank()) {
                        viewModel.submitQuickTask("+${clean} Tarea inicial de +$clean")
                        viewModel.setFilter(FilterType.Project(clean))
                    }
                    newProjectDialogOpen = false
                }) { Text("Crear") }
            },
            dismissButton = { TextButton(onClick = { newProjectDialogOpen = false }) { Text("Cancelar") } }
        )
    }

    // Prompt Dialog for New Context
    if (newContextDialogOpen) {
        var newCtxName by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { newContextDialogOpen = false },
            title = { Text("Nueva Etiqueta") },
            text = {
                OutlinedTextField(
                    value = newCtxName,
                    onValueChange = { newCtxName = it },
                    label = { Text("Nombre (sin '@')") },
                    singleLine = true
                )
            },
            confirmButton = {
                Button(onClick = {
                    val clean = newCtxName.trim().removePrefix("@").replace(" ", "_")
                    if (clean.isNotBlank()) {
                        viewModel.submitQuickTask("Tarea inicial @$clean")
                        viewModel.setFilter(FilterType.Context(clean))
                    }
                    newContextDialogOpen = false
                }) { Text("Crear") }
            },
            dismissButton = { TextButton(onClick = { newContextDialogOpen = false }) { Text("Cancelar") } }
        )
    }

    audioRefToTranscribe?.let { targetAudioRef ->
        val localModels = remember(sttModelsRevision) { viewModel.getLocalSttModels() }
        TranscriptionDialog(
            audioRef = targetAudioRef,
            localModels = localModels,
            initialPreferences = uiState.transcriptionPreferences,
            onOpenModelManager = { showSttModelManagerDialog = true },
            onStartTranscription = { model, updatedPrefs ->
                viewModel.startAudioTranscription(
                    audioRef = targetAudioRef,
                    model = model,
                    preferences = updatedPrefs
                )
            },
            onDismiss = { audioRefToTranscribe = null }
        )
    }

    batchAudioRefsToTranscribe?.let { targetRefs ->
        val localModels = remember(sttModelsRevision) { viewModel.getLocalSttModels() }
        TranscriptionDialog(
            audioRef = targetRefs.firstOrNull().orEmpty(),
            batchAudioCount = targetRefs.size,
            localModels = localModels,
            initialPreferences = uiState.transcriptionPreferences,
            onOpenModelManager = { showSttModelManagerDialog = true },
            onStartTranscription = { model, updatedPrefs ->
                viewModel.startBatchAudioTranscription(
                    audioRefs = targetRefs,
                    model = model,
                    preferences = updatedPrefs
                )
            },
            onDismiss = { batchAudioRefsToTranscribe = null }
        )
    }

    if (showSttModelManagerDialog) {
        SttModelManagerDialog(
            sttModelManager = viewModel.getSttModelManager(),
            webDavConfig = viewModel.getWebDavConfigSnapshot(),
            selectedModelId = uiState.transcriptionPreferences.selectedModelId,
            onSelectModel = { model ->
                viewModel.updateTranscriptionPreferences(
                    uiState.transcriptionPreferences.copy(selectedModelId = model.id)
                )
            },
            onModelsChanged = { sttModelsRevision++ },
            onDismiss = {
                sttModelsRevision++
                showSttModelManagerDialog = false
            }
        )
    }

    if (showOrphanMarkdownCleanupDialog) {
        OrphanMarkdownCleanupDialog(
            onFindOrphans = { viewModel.findOrphanMarkdownFiles() },
            onDeleteOrphans = { orphans -> viewModel.deleteOrphanMarkdownFiles(orphans) },
            onDismiss = { showOrphanMarkdownCleanupDialog = false }
        )
    }
}

@Composable
private fun DrawerFilterItem(
    title: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    iconColor: Color,
    count: Int,
    selected: Boolean,
    onClick: () -> Unit
) {
    NavigationDrawerItem(
        label = { Text(title) },
        icon = { Icon(icon, contentDescription = null, tint = iconColor) },
        badge = { Text(count.toString(), style = MaterialTheme.typography.labelSmall) },
        selected = selected,
        onClick = onClick,
        modifier = Modifier.padding(vertical = 2.dp)
    )
}

private data class WeekDayCell(
    val isoDate: String,
    val dayShort: String,
    val dayNumber: String,
    val hasTasks: Boolean
)

@Composable
private fun SummaryStatPill(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    text: String
) {
    val isDark = MaterialTheme.colorScheme.background.luminance() < 0.5f
    Surface(
        shape = RoundedCornerShape(50),
        color = if (isDark) TaskCardDark else TaskCardLight
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(5.dp)
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                modifier = Modifier.size(14.dp),
                tint = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Text(
                text = text,
                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Medium),
                color = MaterialTheme.colorScheme.onSurface
            )
        }
    }
}

@Composable
private fun WeeklyDayStrip(
    filter: FilterType,
    selectedDate: String?,
    allTasks: List<TaskItem>,
    onSelectDate: (String?) -> Unit
) {
    val todayStr = remember { TodoTxtParser.getTodayString() }
    var weekOffset by remember(filter) { mutableStateOf(0) }

    val activeTaskDates = remember(allTasks) {
        allTasks
            .filter { !it.isSubtask && !it.isCompleted }
            .flatMap { listOfNotNull(it.creationDate, it.dueDate) }
            .toSet()
    }

    val days = remember(filter, selectedDate, weekOffset, activeTaskDates) {
        buildWeekDayCells(
            filter = filter,
            selectedDate = selectedDate,
            weekOffset = weekOffset,
            todayStr = todayStr,
            activeTaskDates = activeTaskDates
        )
    }

    val isDark = MaterialTheme.colorScheme.background.luminance() < 0.5f
    val activeCellBg = if (isDark) TaskCardDark else TaskCardLight

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(bottom = 10.dp)
    ) {
        if (filter == FilterType.Past7Days && selectedDate != null) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 6.dp),
                horizontalArrangement = Arrangement.End
            ) {
                Surface(
                    shape = RoundedCornerShape(50),
                    color = MaterialTheme.colorScheme.primaryContainer,
                    modifier = Modifier.clickable { onSelectDate(null) }
                ) {
                    Text(
                        text = "Ver los 7 días",
                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                        color = MaterialTheme.colorScheme.onPrimaryContainer,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                    )
                }
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            if (filter != FilterType.Past7Days) {
                IconButton(
                    onClick = { weekOffset -= 1 },
                    modifier = Modifier.size(32.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.ChevronLeft,
                        contentDescription = "Semana anterior",
                        modifier = Modifier.size(18.dp),
                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            Row(
                modifier = Modifier.weight(1f),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                days.forEach { day ->
                    val isSelected = selectedDate == day.isoDate
                    val isToday = day.isoDate == todayStr
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = if (isSelected) activeCellBg else Color.Transparent,
                        tonalElevation = if (isSelected) 1.dp else 0.dp,
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(12.dp))
                            .clickable {
                                if (filter == FilterType.Past7Days && isSelected) {
                                    onSelectDate(null)
                                } else {
                                    onSelectDate(day.isoDate)
                                }
                            }
                    ) {
                        Column(
                            modifier = Modifier.padding(vertical = 8.dp),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Text(
                                text = day.dayShort,
                                style = MaterialTheme.typography.labelSmall.copy(
                                    fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Normal
                                ),
                                color = if (isSelected) {
                                    MaterialTheme.colorScheme.onSurface
                                } else {
                                    MaterialTheme.colorScheme.onSurfaceVariant
                                }
                            )
                            Spacer(modifier = Modifier.height(4.dp))
                            Text(
                                text = day.dayNumber,
                                style = MaterialTheme.typography.bodyMedium.copy(
                                    fontWeight = if (isSelected || isToday) FontWeight.Bold else FontWeight.Medium
                                ),
                                color = when {
                                    isSelected -> MaterialTheme.colorScheme.onSurface
                                    isToday -> MaterialTheme.colorScheme.primary
                                    else -> MaterialTheme.colorScheme.onSurfaceVariant
                                }
                            )
                            Spacer(modifier = Modifier.height(3.dp))
                            Box(
                                modifier = Modifier
                                    .size(4.dp)
                                    .clip(CircleShape)
                                    .background(
                                        if (day.hasTasks) MaterialTheme.colorScheme.primary
                                        else Color.Transparent
                                    )
                            )
                        }
                    }
                }
            }

            if (filter != FilterType.Past7Days) {
                IconButton(
                    onClick = { weekOffset += 1 },
                    modifier = Modifier.size(32.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.ChevronRight,
                        contentDescription = "Semana siguiente",
                        modifier = Modifier.size(18.dp),
                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }
    }
}

private fun buildWeekDayCells(
    filter: FilterType,
    selectedDate: String?,
    weekOffset: Int,
    todayStr: String,
    activeTaskDates: Set<String>
): List<WeekDayCell> {
    val isoFormat = java.text.SimpleDateFormat("yyyy-MM-dd", java.util.Locale.US)
    val dayNumberFormat = java.text.SimpleDateFormat("d", java.util.Locale.US)
    val spanishShortDays = mapOf(
        java.util.Calendar.MONDAY to "Lun",
        java.util.Calendar.TUESDAY to "Mar",
        java.util.Calendar.WEDNESDAY to "Mié",
        java.util.Calendar.THURSDAY to "Jue",
        java.util.Calendar.FRIDAY to "Vie",
        java.util.Calendar.SATURDAY to "Sáb",
        java.util.Calendar.SUNDAY to "Dom"
    )

    val cal = java.util.Calendar.getInstance()
    if (filter == FilterType.Past7Days) {
        val parsedToday = runCatching { isoFormat.parse(todayStr) }.getOrNull()
        if (parsedToday != null) cal.time = parsedToday
        cal.add(java.util.Calendar.DAY_OF_YEAR, -6)
    } else {
        val anchorStr = selectedDate ?: todayStr
        val parsedAnchor = runCatching { isoFormat.parse(anchorStr) }.getOrNull()
        if (parsedAnchor != null) cal.time = parsedAnchor
        cal.firstDayOfWeek = java.util.Calendar.MONDAY
        val dayOfWeek = cal.get(java.util.Calendar.DAY_OF_WEEK)
        val daysFromMonday = when (dayOfWeek) {
            java.util.Calendar.MONDAY -> 0
            java.util.Calendar.TUESDAY -> 1
            java.util.Calendar.WEDNESDAY -> 2
            java.util.Calendar.THURSDAY -> 3
            java.util.Calendar.FRIDAY -> 4
            java.util.Calendar.SATURDAY -> 5
            java.util.Calendar.SUNDAY -> 6
            else -> 0
        }
        cal.add(java.util.Calendar.DAY_OF_YEAR, -daysFromMonday + (weekOffset * 7))
    }

    return (0 until 7).map {
        val iso = isoFormat.format(cal.time)
        val num = dayNumberFormat.format(cal.time)
        val shortName = spanishShortDays[cal.get(java.util.Calendar.DAY_OF_WEEK)] ?: ""
        cal.add(java.util.Calendar.DAY_OF_YEAR, 1)
        WeekDayCell(
            isoDate = iso,
            dayShort = shortName,
            dayNumber = num,
            hasTasks = activeTaskDates.contains(iso)
        )
    }
}

private fun resolveHeaderTitle(filter: FilterType, selectedWeekDate: String?): String {
    val todayStr = TodoTxtParser.getTodayString()
    val cal = java.util.Calendar.getInstance()
    cal.add(java.util.Calendar.DAY_OF_YEAR, -1)
    val yesterdayStr = java.text.SimpleDateFormat("yyyy-MM-dd", java.util.Locale.US).format(cal.time)

    return when (filter) {
        FilterType.Today, FilterType.Yesterday, FilterType.Past7Days -> {
            when {
                selectedWeekDate == null && filter == FilterType.Past7Days -> "Hace una semana"
                selectedWeekDate == todayStr -> "Hoy"
                selectedWeekDate == yesterdayStr -> "Ayer"
                selectedWeekDate != null -> formatSpanishDayTitle(selectedWeekDate)
                else -> filter.title
            }
        }
        else -> filter.title
    }
}

private fun formatSpanishDayTitle(isoDate: String): String {
    val isoFormat = java.text.SimpleDateFormat("yyyy-MM-dd", java.util.Locale.US)
    val date = runCatching { isoFormat.parse(isoDate) }.getOrNull() ?: return isoDate
    val spanishFmt = java.text.SimpleDateFormat("EEE d MMM", java.util.Locale("es", "ES"))
    val raw = spanishFmt.format(date).replace(".", "")
    return raw.replaceFirstChar { if (it.isLowerCase()) it.titlecase(java.util.Locale("es", "ES")) else it.toString() }
}

private fun copyPlainTextToClipboard(context: Context, text: String) {
    val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
    clipboard.setPrimaryClip(ClipData.newPlainText("wdtask", text))
    Toast.makeText(
        context,
        if (text.isBlank()) "No hay tareas para copiar" else "Copiado al portapapeles",
        Toast.LENGTH_SHORT
    ).show()
}

private fun getFilteredTasks(state: TaskUiState): List<TaskItem> {
    if (state.activeSubtaskParent != null) {
        val parent = state.activeSubtaskParent
        val parentProjects = parent.projects
        val parentContexts = parent.contexts
        val allSubtasks = state.tasks.filter { sub ->
            if (!sub.isSubtask || sub.parentKey == null) return@filter false
            val pKey = sub.parentKey
            if (pKey.startsWith("+")) parentProjects.contains(pKey.substring(1))
            else if (pKey.startsWith("@")) parentContexts.contains(pKey.substring(1))
            else false
        }.sortedByPriorityAndManualOrder()
        return TaskSearchAndSort.filterTasksByQuery(
            tasks = allSubtasks,
            allTasks = state.tasks,
            query = state.subtaskSearchQuery,
            includeSubtasks = false
        )
    }

    val todayStr = TodoTxtParser.getTodayString()
    val cal = java.util.Calendar.getInstance()
    cal.add(java.util.Calendar.DAY_OF_YEAR, -1)
    val yesterdayStr = java.text.SimpleDateFormat("yyyy-MM-dd", java.util.Locale.US).format(cal.time)
    cal.add(java.util.Calendar.DAY_OF_YEAR, -6)
    val weekAgoStr = java.text.SimpleDateFormat("yyyy-MM-dd", java.util.Locale.US).format(cal.time)
    val calNext = java.util.Calendar.getInstance()
    calNext.add(java.util.Calendar.DAY_OF_YEAR, 7)
    val next7Str = java.text.SimpleDateFormat("yyyy-MM-dd", java.util.Locale.US).format(calNext.time)

    val list = state.tasks.filter { !it.isSubtask }

    val filtered = when (val f = state.currentFilter) {
        FilterType.Done -> state.tasks.filter { it.isCompleted }
        FilterType.Audios -> state.tasks.filter { com.example.data.repository.TaskRepositoryImpl.extractAudioRefs(it.text).isNotEmpty() }
        FilterType.All -> list.filter { !it.isCompleted }
        FilterType.Today -> {
            val targetDate = state.selectedWeekDate ?: todayStr
            list.filter { !it.isCompleted && (it.creationDate == targetDate || it.dueDate == targetDate) }
        }
        FilterType.Yesterday -> {
            val targetDate = state.selectedWeekDate ?: yesterdayStr
            list.filter { !it.isCompleted && (it.creationDate == targetDate || it.dueDate == targetDate) }
        }
        FilterType.Past7Days -> {
            val targetDate = state.selectedWeekDate
            if (targetDate != null) {
                list.filter { !it.isCompleted && (it.creationDate == targetDate || it.dueDate == targetDate) }
            } else {
                list.filter {
                    !it.isCompleted && (
                        (it.creationDate != null && it.creationDate >= weekAgoStr && it.creationDate <= todayStr) ||
                            (it.dueDate != null && it.dueDate >= weekAgoStr && it.dueDate <= todayStr)
                        )
                }
            }
        }
        FilterType.Shared -> list.filter { !it.isCompleted && it.projects.any { p -> p.equals("compartido", ignoreCase = true) } }
        FilterType.Week -> list.filter { !it.isCompleted && ((it.dueDate != null && it.dueDate >= todayStr && it.dueDate <= next7Str) || (it.creationDate != null && it.creationDate >= todayStr && it.creationDate <= next7Str)) }
        FilterType.High -> list.filter { !it.isCompleted && it.priority in listOf("A", "B", "C") }
        FilterType.NoProjectTag -> list.filter { !it.isCompleted && it.projects.isEmpty() && it.contexts.isEmpty() }
        is FilterType.Project -> {
            val projectTasks = list.filter { !it.isCompleted && it.projects.contains(f.projectName) }
            TaskSearchAndSort.filterTasksByQuery(
                tasks = projectTasks,
                allTasks = state.tasks,
                query = state.sectionSearchQuery,
                includeSubtasks = true
            )
        }
        is FilterType.Context -> {
            val contextTasks = list.filter { !it.isCompleted && it.contexts.contains(f.contextName) }
            TaskSearchAndSort.filterTasksByQuery(
                tasks = contextTasks,
                allTasks = state.tasks,
                query = state.sectionSearchQuery,
                includeSubtasks = true
            )
        }
    }
    return filtered.sortedByPriorityAndManualOrder()
}

private fun groupTasks(
    tasks: List<TaskItem>,
    filter: FilterType,
    selectedWeekDate: String? = null
): Map<String, List<TaskItem>> {
    if (filter == FilterType.Done) return mapOf("Completadas" to tasks)
    if (filter == FilterType.Audios) return mapOf("Audios" to tasks)

    val todayStr = TodoTxtParser.getTodayString()

    if ((filter == FilterType.Today || filter == FilterType.Yesterday || filter == FilterType.Past7Days) &&
        selectedWeekDate != null
    ) {
        val overdue = mutableListOf<TaskItem>()
        val morning = mutableListOf<TaskItem>()
        val afternoon = mutableListOf<TaskItem>()
        val evening = mutableListOf<TaskItem>()
        val allDay = mutableListOf<TaskItem>()

        tasks.forEach { t ->
            if (t.dueDate != null && t.dueDate < todayStr && t.dueDate < selectedWeekDate && !t.isCompleted) {
                overdue.add(t)
            } else {
                val time = t.startTime
                when {
                    time != null && time < "13:00" -> morning.add(t)
                    time != null && time < "20:00" -> afternoon.add(t)
                    time != null -> evening.add(t)
                    else -> allDay.add(t)
                }
            }
        }

        val hasTimeBuckets = morning.isNotEmpty() || afternoon.isNotEmpty() || evening.isNotEmpty()
        val result = mutableMapOf<String, List<TaskItem>>()
        if (overdue.isNotEmpty()) result["Vencidas"] = overdue
        if (hasTimeBuckets) {
            if (morning.isNotEmpty()) result["Mañana"] = morning
            if (afternoon.isNotEmpty()) result["Tarde"] = afternoon
            if (evening.isNotEmpty()) result["Noche"] = evening
            if (allDay.isNotEmpty()) result["Todo el día"] = allDay
        } else if (allDay.isNotEmpty()) {
            result["Tareas del día"] = allDay
        }
        return result
    }

    val overdue = mutableListOf<TaskItem>()
    val grouped = mutableMapOf<String, MutableList<TaskItem>>()
    val noDate = mutableListOf<TaskItem>()

    tasks.forEach { t ->
        if (t.dueDate != null && t.dueDate < todayStr && !t.isCompleted) {
            overdue.add(t)
        } else if (t.dueDate != null) {
            grouped.getOrPut(t.dueDate) { mutableListOf() }.add(t)
        } else {
            noDate.add(t)
        }
    }

    val result = mutableMapOf<String, List<TaskItem>>()
    if (overdue.isNotEmpty()) {
        result["Vencidas"] = overdue
    }
    grouped.toSortedMap().forEach { (k, v) ->
        result[k] = v
    }
    if (noDate.isNotEmpty()) {
        result["Sin fecha"] = noDate
    }
    if (result.isEmpty() && tasks.isNotEmpty()) {
        result["Tareas"] = tasks
    }
    return result
}
