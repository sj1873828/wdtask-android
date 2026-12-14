package com.example.ui.tasks.components

import android.Manifest
import android.content.pm.PackageManager
import android.view.Gravity
import android.view.WindowManager
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.content.contentReceiver
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Notes
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Flag
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.outlined.CleaningServices
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.Description
import androidx.compose.material.icons.outlined.Flag
import androidx.compose.material.icons.outlined.Image
import androidx.compose.material.icons.outlined.Mic
import androidx.compose.material.icons.outlined.Schedule
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.window.DialogWindowProvider
import androidx.core.content.ContextCompat
import coil.compose.AsyncImage
import com.example.data.model.TaskItem
import com.example.data.model.TodoTxtParser
import com.example.data.repository.TaskRepositoryImpl
import com.example.image.TaskImageStorage
import com.example.ui.markdown.LocalMarkdownWorkspaceHost
import com.example.ui.markdown.MarkdownViewerScreen
import com.example.ui.markdown.OrphanMarkdownCleanupDialog
import com.example.ui.theme.PriorityA
import com.example.ui.theme.PriorityB
import com.example.ui.theme.PriorityC
import com.example.ui.theme.getTagColor
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import java.util.TimeZone

class TaskComposerOverlayHost {
    var content by mutableStateOf<(@Composable () -> Unit)?>(null)
}

val LocalTaskComposerOverlayHost = staticCompositionLocalOf<TaskComposerOverlayHost?> { null }

enum class ComposerPanel {
    NONE,
    PRIORITY,
    TAGS,
    SCHEDULE,
    MARKDOWN
}

internal data class TokenQuery(
    val prefixChar: Char,
    val query: String,
    val startIndex: Int,
    val cursorIndex: Int
)

internal object TaskComposerLogic {

    fun detectTokenQuery(value: TextFieldValue): TokenQuery? {
        val cursor = value.selection.start.coerceIn(0, value.text.length)
        val beforeCursor = value.text.take(cursor)
        val lastBreak = beforeCursor.lastIndexOfAny(charArrayOf(' ', '\n', '\t'))
        val tokenStart = if (lastBreak == -1) 0 else lastBreak + 1
        val currentWord = beforeCursor.substring(tokenStart)
        if (currentWord.startsWith("+") || currentWord.startsWith("@")) {
            return TokenQuery(
                prefixChar = currentWord.first(),
                query = currentWord.substring(1),
                startIndex = tokenStart,
                cursorIndex = cursor
            )
        }
        return null
    }

    fun applyTokenSuggestion(value: TextFieldValue, tokenQuery: TokenQuery, selectedTag: String): TextFieldValue {
        val prefix = value.text.substring(0, tokenQuery.startIndex)
        val suffix = value.text.substring(tokenQuery.cursorIndex)
        val inserted = "${tokenQuery.prefixChar}$selectedTag "
        val updated = "$prefix$inserted$suffix"
        return TextFieldValue(
            text = updated,
            selection = TextRange(prefix.length + inserted.length)
        )
    }

    fun mergeMainAndDetails(mainText: String, detailsText: String): String {
        val cleanMain = mainText.replace(Regex("""\s*\r?\n+\s*"""), " ").trim()
        val cleanDetails = detailsText.replace(Regex("""\s*\r?\n+\s*"""), " ").trim()
        return when {
            cleanMain.isNotEmpty() && cleanDetails.isNotEmpty() -> "$cleanMain $cleanDetails"
            cleanMain.isNotEmpty() -> cleanMain
            else -> cleanDetails
        }
    }

    fun appendToken(current: String, token: String): String {
        val trimmedToken = token.trim()
        if (trimmedToken.isEmpty()) return current
        if (current.contains(trimmedToken)) return current
        return if (current.isBlank()) trimmedToken else "${current.trimEnd()} $trimmedToken"
    }

    fun buildUpdatedTask(
        original: TaskItem,
        mainText: String,
        detailsText: String,
        selectedPriority: String?,
        dueDateInput: String,
        creationDateInput: String,
        startTimeInput: String,
        endTimeInput: String
    ): TaskItem {
        val trimmedDue = dueDateInput.trim().ifBlank { null }
        var syncedText = mergeMainAndDetails(mainText, detailsText)

        if (original.isSubtask && !original.parentKey.isNullOrBlank()) {
            val prefix = "${original.parentKey}/"
            if (syncedText.startsWith(prefix)) {
                syncedText = syncedText.substring(prefix.length).trimStart()
            }
        }

        var resolvedCreationDate = creationDateInput.trim().ifBlank { null }
        val leadingDateMatch = Regex("""^(\d{4}-\d{2}-\d{2})\s+(.+)$""").find(syncedText)
        if (leadingDateMatch != null) {
            if (resolvedCreationDate == null) {
                resolvedCreationDate = leadingDateMatch.groupValues[1]
            }
            syncedText = leadingDateMatch.groupValues[2].trimStart()
        }

        syncedText = syncedText
            .replace(Regex("""due:\d{4}-\d{2}-\d{2}"""), "")
            .replace(Regex("""\s{2,}"""), " ")
            .trim()
        syncedText = syncedText
            .replace(Regex("""\+id_[^\s]+"""), "")
            .replace(Regex("""due:\d{4}-\d{2}-\d{2}"""), "")
            .replace(Regex("""\s{2,}"""), " ")
            .trim()
        if (trimmedDue != null) {
            syncedText = "$syncedText due:$trimmedDue".trim()
        }

        return original.copy(
            text = syncedText,
            priority = selectedPriority,
            dueDate = trimmedDue,
            creationDate = resolvedCreationDate,
            startTime = startTimeInput.trim().ifBlank { null },
            endTime = endTimeInput.trim().ifBlank { null }
        )
    }
}

@Composable
fun TaskBottomComposerSheet(
    taskToEdit: TaskItem? = null,
    initialDueDate: String? = null,
    initialPriority: String? = null,
    headerLabel: String? = null,
    subtaskParentLabel: String? = null,
    isSubtaskMode: Boolean = false,
    initialPanel: ComposerPanel = ComposerPanel.NONE,
    initialDetailsExpanded: Boolean = false,
    initialTriggerVoice: Boolean = false,
    initialTriggerImage: Boolean = false,
    availableProjects: List<String> = emptyList(),
    availableContexts: List<String> = emptyList(),
    availableMarkdownFiles: List<String> = emptyList(),
    onCreateMarkdownFile: (rawName: String, onCreated: (String) -> Unit) -> Unit = { _, _ -> },
    onDismiss: () -> Unit,
    onCreateTask: ((text: String, priority: String?, dueDate: String?, startTime: String?, endTime: String?) -> Unit)? = null,
    onSaveEditedTask: ((TaskItem) -> Unit)? = null,
    onDeleteEditedTask: (() -> Unit)? = null
) {
    val overlayHost = LocalTaskComposerOverlayHost.current
    if (overlayHost != null) {
        val latestOverlay by rememberUpdatedState<@Composable () -> Unit> {
            TaskBottomComposerSheetBody(
                taskToEdit = taskToEdit,
                initialDueDate = initialDueDate,
                initialPriority = initialPriority,
                headerLabel = headerLabel,
                subtaskParentLabel = subtaskParentLabel,
                isSubtaskMode = isSubtaskMode,
                initialPanel = initialPanel,
                initialDetailsExpanded = initialDetailsExpanded,
                initialTriggerVoice = initialTriggerVoice,
                initialTriggerImage = initialTriggerImage,
                availableProjects = availableProjects,
                availableContexts = availableContexts,
                availableMarkdownFiles = availableMarkdownFiles,
                onCreateMarkdownFile = onCreateMarkdownFile,
                onDismiss = onDismiss,
                onCreateTask = onCreateTask,
                onSaveEditedTask = onSaveEditedTask,
                onDeleteEditedTask = onDeleteEditedTask
            )
        }
        DisposableEffect(overlayHost) {
            val slotContent: @Composable () -> Unit = { latestOverlay() }
            overlayHost.content = slotContent
            onDispose {
                if (overlayHost.content === slotContent) {
                    overlayHost.content = null
                }
            }
        }
    } else {
        Dialog(
            onDismissRequest = onDismiss,
            properties = DialogProperties(
                usePlatformDefaultWidth = false,
                decorFitsSystemWindows = true
            )
        ) {
            val dialogWindow = (LocalView.current.parent as? DialogWindowProvider)?.window
            SideEffect {
                dialogWindow?.setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE)
                dialogWindow?.setGravity(Gravity.BOTTOM)
            }
            TaskBottomComposerSheetBody(
                taskToEdit = taskToEdit,
                initialDueDate = initialDueDate,
                initialPriority = initialPriority,
                headerLabel = headerLabel,
                subtaskParentLabel = subtaskParentLabel,
                isSubtaskMode = isSubtaskMode,
                initialPanel = initialPanel,
                initialDetailsExpanded = initialDetailsExpanded,
                initialTriggerVoice = initialTriggerVoice,
                initialTriggerImage = initialTriggerImage,
                availableProjects = availableProjects,
                availableContexts = availableContexts,
                availableMarkdownFiles = availableMarkdownFiles,
                onCreateMarkdownFile = onCreateMarkdownFile,
                onDismiss = onDismiss,
                onCreateTask = onCreateTask,
                onSaveEditedTask = onSaveEditedTask,
                onDeleteEditedTask = onDeleteEditedTask
            )
        }
    }
}

@OptIn(
    ExperimentalFoundationApi::class,
    ExperimentalLayoutApi::class,
    ExperimentalMaterial3Api::class
)
@Composable
private fun TaskBottomComposerSheetBody(
    taskToEdit: TaskItem?,
    initialDueDate: String?,
    initialPriority: String?,
    headerLabel: String?,
    subtaskParentLabel: String?,
    isSubtaskMode: Boolean,
    initialPanel: ComposerPanel,
    initialDetailsExpanded: Boolean,
    initialTriggerVoice: Boolean,
    initialTriggerImage: Boolean,
    availableProjects: List<String>,
    availableContexts: List<String>,
    availableMarkdownFiles: List<String>,
    onCreateMarkdownFile: (rawName: String, onCreated: (String) -> Unit) -> Unit,
    onDismiss: () -> Unit,
    onCreateTask: ((text: String, priority: String?, dueDate: String?, startTime: String?, endTime: String?) -> Unit)?,
    onSaveEditedTask: ((TaskItem) -> Unit)?,
    onDeleteEditedTask: (() -> Unit)?
) {
    val context = LocalContext.current
    val isEditMode = taskToEdit != null
    val isDarkTheme = MaterialTheme.colorScheme.background.luminance() < 0.5f

    // Adaptive Light & Dark palette matching the Google Tasks reference image
    val sheetBg = if (isDarkTheme) Color(0xFF1F2229) else Color(0xFFFFFFFF)
    val panelBg = if (isDarkTheme) Color(0xFF282C35) else Color(0xFFF3F5F8)
    val chipBg = if (isDarkTheme) Color(0xFF2C313C) else Color(0xFFEDF1F7)
    val primaryTextColor = if (isDarkTheme) Color(0xFFE8EAED) else Color(0xFF1F2229)
    val secondaryTextColor = if (isDarkTheme) Color(0xFF9AA0A6) else Color(0xFF5F6368)
    val accentBlue = if (isDarkTheme) Color(0xFF8AB4F8) else Color(0xFF1A73E8)
    val dividerColor = if (isDarkTheme) Color(0xFF333844) else Color(0xFFE2E6EE)

    val todayStr = remember { TodoTxtParser.getTodayString() }
    val tomorrowStr = remember {
        val cal = Calendar.getInstance()
        cal.add(Calendar.DAY_OF_YEAR, 1)
        SimpleDateFormat("yyyy-MM-dd", Locale.US).format(cal.time)
    }

    var textState by remember(taskToEdit?.id) {
        val initText = taskToEdit?.text ?: ""
        val cleanInitText = initText
            .replace(Regex("""\+id_[^\s]+"""), "")
            .replace(Regex("""\s{2,}"""), " ")
            .trim()
        mutableStateOf(TextFieldValue(text = cleanInitText, selection = TextRange(cleanInitText.length)))
    }
    var detailsText by remember(taskToEdit?.id) { mutableStateOf("") }
    var detailsExpanded by remember(taskToEdit?.id, initialDetailsExpanded) {
        mutableStateOf(initialDetailsExpanded)
    }
    var activePanel by remember(taskToEdit?.id, initialPanel) {
        mutableStateOf(initialPanel)
    }

    var selectedPriority by remember(taskToEdit?.id) {
        mutableStateOf(taskToEdit?.priority ?: initialPriority)
    }
    var dueDate by remember(taskToEdit?.id) {
        mutableStateOf(taskToEdit?.dueDate ?: initialDueDate ?: "")
    }
    var creationDate by remember(taskToEdit?.id) {
        mutableStateOf(taskToEdit?.creationDate ?: "")
    }
    var startTime by remember(taskToEdit?.id) {
        mutableStateOf(taskToEdit?.startTime ?: "")
    }
    var endTime by remember(taskToEdit?.id) {
        mutableStateOf(taskToEdit?.endTime ?: "")
    }

    val scope = rememberCoroutineScope()
    val workspaceController = LocalMarkdownWorkspaceHost.current?.controller

    var showMaterialDatePicker by remember { mutableStateOf(false) }
    var showVoiceRecorderDialog by remember { mutableStateOf(false) }
    var showImageAttachDialog by remember { mutableStateOf(false) }
    var showNewMarkdownDialog by remember { mutableStateOf(false) }
    var markdownFileToDelete by remember { mutableStateOf<String?>(null) }
    var showOrphanCleanupDialog by remember { mutableStateOf(false) }
    var markdownFileToEditInComposer by remember { mutableStateOf<String?>(null) }

    val focusRequester = remember { FocusRequester() }
    val detailsFocusRequester = remember { FocusRequester() }
    val keyboardController = LocalSoftwareKeyboardController.current

    BackHandler(
        enabled = !showMaterialDatePicker &&
            !showVoiceRecorderDialog &&
            !showImageAttachDialog &&
            !showNewMarkdownDialog &&
            markdownFileToDelete == null &&
            !showOrphanCleanupDialog &&
            markdownFileToEditInComposer == null
    ) {
        onDismiss()
    }

    LaunchedEffect(initialPanel) {
        if (initialPanel == ComposerPanel.MARKDOWN) {
            workspaceController?.onRefreshMarkdownFiles?.invoke()
        }
    }

    val audioPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            showVoiceRecorderDialog = true
        } else {
            Toast.makeText(
                context,
                "Se necesita permiso de micrófono para grabar notas de voz",
                Toast.LENGTH_SHORT
            ).show()
        }
    }

    LaunchedEffect(initialTriggerVoice, initialTriggerImage) {
        if (initialTriggerVoice) {
            val hasPermission = ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.RECORD_AUDIO
            ) == PackageManager.PERMISSION_GRANTED
            if (hasPermission) {
                showVoiceRecorderDialog = true
            } else {
                audioPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
            }
        } else if (initialTriggerImage) {
            showImageAttachDialog = true
        } else {
            delay(60L)
            runCatching { focusRequester.requestFocus() }
            keyboardController?.show()
        }
    }

    LaunchedEffect(detailsExpanded) {
        if (detailsExpanded && detailsText.isEmpty() && isEditMode.not()) {
            delay(60L)
            runCatching { detailsFocusRequester.requestFocus() }
        }
    }

    val receiveImageListener = rememberImageContentReceiveListener { storedPath ->
        val updated = TaskComposerLogic.appendToken(textState.text, "image:[$storedPath]")
        textState = TextFieldValue(text = updated, selection = TextRange(updated.length))
    }

    val tokenQuery = remember(textState) { TaskComposerLogic.detectTokenQuery(textState) }
    val suggestions = remember(tokenQuery, availableProjects, availableContexts) {
        when (tokenQuery?.prefixChar) {
            '+' -> availableProjects.filter { !it.startsWith("id_") && it.startsWith(tokenQuery.query, ignoreCase = true) }
            '@' -> availableContexts.filter { it.startsWith(tokenQuery.query, ignoreCase = true) }
            else -> emptyList()
        }
    }

    val attachedImageRefs = remember(textState.text) {
        TaskRepositoryImpl.extractLocalImageRefs(textState.text)
    }
    val attachedAudioRef = remember(textState.text) {
        Regex("""audio:\[(.*?)\]""").find(textState.text)?.groupValues?.getOrNull(1)
            ?.trim()?.takeIf { it.isNotBlank() && it != "undefined" }
    }
    val attachedMdFiles = remember(textState.text) {
        Regex("""\[([a-zA-Z0-9_\-.]+\.md)\]""")
            .findAll(textState.text)
            .map { it.groupValues[1] }
            .distinct()
            .toList()
    }

    val canSave = textState.text.isNotBlank() || detailsText.isNotBlank()

    val saveTaskAndClose = {
        if (canSave) {
            if (taskToEdit != null && onSaveEditedTask != null) {
                val updated = TaskComposerLogic.buildUpdatedTask(
                    original = taskToEdit,
                    mainText = textState.text,
                    detailsText = detailsText,
                    selectedPriority = selectedPriority,
                    dueDateInput = dueDate,
                    creationDateInput = creationDate,
                    startTimeInput = startTime,
                    endTimeInput = endTime
                )
                onSaveEditedTask(updated)
            } else if (onCreateTask != null) {
                val finalText = TaskComposerLogic.mergeMainAndDetails(textState.text, detailsText)
                if (finalText.isNotEmpty()) {
                    onCreateTask(
                        finalText,
                        selectedPriority,
                        dueDate.trim().ifBlank { null },
                        startTime.trim().ifBlank { null },
                        endTime.trim().ifBlank { null }
                    )
                }
            }
            onDismiss()
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black.copy(alpha = if (isDarkTheme) 0.52f else 0.36f))
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = onDismiss
            )
            .statusBarsPadding()
            .windowInsetsPadding(WindowInsets.ime.union(WindowInsets.navigationBars)),
        contentAlignment = Alignment.BottomCenter
    ) {
        Surface(
            shape = RoundedCornerShape(topStart = 20.dp, topEnd = 20.dp),
            color = sheetBg,
            tonalElevation = if (isDarkTheme) 4.dp else 2.dp,
            shadowElevation = 14.dp,
            modifier = Modifier
                .fillMaxWidth()
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClick = {}
                )
                .testTag("task_bottom_composer_sheet")
        ) {
            Column(modifier = Modifier.fillMaxWidth()) {
                    // Optional compact top indicator/delete header when editing or adding a subtask
                    if (isEditMode || !headerLabel.isNullOrBlank()) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(start = 18.dp, end = 8.dp, top = 8.dp, bottom = 0.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                text = headerLabel ?: "Editar tarea",
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.SemiBold,
                                color = accentBlue,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f)
                            )
                            if (isEditMode && onDeleteEditedTask != null) {
                                IconButton(
                                    onClick = {
                                        onDeleteEditedTask()
                                        onDismiss()
                                    },
                                    modifier = Modifier
                                        .size(36.dp)
                                        .testTag("composer_delete_button")
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.Delete,
                                        contentDescription = "Eliminar tarea",
                                        tint = MaterialTheme.colorScheme.error,
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                            }
                        }
                    } else {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(top = 8.dp, bottom = 2.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Box(
                                modifier = Modifier
                                    .width(34.dp)
                                    .height(3.dp)
                                    .clip(CircleShape)
                                    .background(dividerColor)
                            )
                        }
                    }

                    // Scrollable top content so bottom toolbar never gets pushed off screen
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(1f, fill = false)
                            .verticalScroll(rememberScrollState())
                            .padding(horizontal = 18.dp, vertical = 10.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        // Multiline borderless main task input (Google Tasks style)
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 52.dp)
                        ) {
                            if (textState.text.isEmpty()) {
                                Text(
                                    text = when {
                                        isEditMode -> "Escribe o edita la tarea…"
                                        isSubtaskMode && !subtaskParentLabel.isNullOrBlank() -> "Subtarea de $subtaskParentLabel"
                                        isSubtaskMode -> "Nueva subtarea"
                                        else -> "Nueva tarea"
                                    },
                                    color = secondaryTextColor,
                                    fontSize = 17.sp,
                                    lineHeight = 24.sp
                                )
                            }
                            BasicTextField(
                                value = textState,
                                onValueChange = { textState = it },
                                textStyle = MaterialTheme.typography.bodyLarge.copy(
                                    color = primaryTextColor,
                                    fontSize = 17.sp,
                                    lineHeight = 24.sp
                                ),
                                cursorBrush = SolidColor(accentBlue),
                                singleLine = false,
                                maxLines = 10,
                                keyboardOptions = KeyboardOptions(
                                    capitalization = KeyboardCapitalization.Sentences,
                                    imeAction = ImeAction.Default
                                ),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .focusRequester(focusRequester)
                                    .contentReceiver(receiveImageListener)
                                    .testTag("composer_multiline_input")
                            )
                        }

                        // "Añadir detalles" section appears when clicking the first toolbar icon (≡) or when detailsText is non-empty
                        if (!detailsExpanded) {
                            if (detailsText.isNotBlank()) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(6.dp))
                                        .clickable { detailsExpanded = true }
                                        .padding(vertical = 4.dp)
                                        .testTag("composer_add_details_row"),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = detailsText,
                                        color = primaryTextColor,
                                        fontSize = 14.5.sp,
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                        } else {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(panelBg)
                                    .padding(12.dp),
                                verticalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = "Añadir detalles",
                                        style = MaterialTheme.typography.labelMedium,
                                        fontWeight = FontWeight.SemiBold,
                                        color = secondaryTextColor
                                    )
                                    Text(
                                        text = "Ocultar",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = accentBlue,
                                        modifier = Modifier
                                            .clip(RoundedCornerShape(6.dp))
                                            .clickable { detailsExpanded = false }
                                            .padding(horizontal = 6.dp, vertical = 2.dp)
                                    )
                                }

                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .heightIn(min = 32.dp)
                                ) {
                                    if (detailsText.isEmpty()) {
                                        Text(
                                            text = "Añadir detalles o notas adicionales…",
                                            color = secondaryTextColor,
                                            fontSize = 14.5.sp,
                                            lineHeight = 20.sp
                                        )
                                    }
                                    BasicTextField(
                                        value = detailsText,
                                        onValueChange = { detailsText = it },
                                        textStyle = MaterialTheme.typography.bodyMedium.copy(
                                            color = primaryTextColor,
                                            fontSize = 14.5.sp,
                                            lineHeight = 20.sp
                                        ),
                                        cursorBrush = SolidColor(accentBlue),
                                        singleLine = false,
                                        maxLines = 5,
                                        keyboardOptions = KeyboardOptions(
                                            capitalization = KeyboardCapitalization.Sentences,
                                            imeAction = ImeAction.Default
                                        ),
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .focusRequester(detailsFocusRequester)
                                            .testTag("composer_details_input")
                                    )
                                }

                                if (isEditMode) {
                                    OutlinedTextField(
                                        value = creationDate,
                                        onValueChange = { creationDate = it },
                                        label = { Text("Fecha creación / inicio (AAAA-MM-DD)") },
                                        placeholder = { Text(todayStr) },
                                        singleLine = true,
                                        modifier = Modifier.fillMaxWidth()
                                    )
                                }
                            }
                        }

                        // Compact chips preview for active priority, schedule, images, audio, and md
                        val hasAnyChips = selectedPriority != null ||
                            dueDate.isNotBlank() ||
                            startTime.isNotBlank() ||
                            endTime.isNotBlank() ||
                            attachedImageRefs.isNotEmpty() ||
                            attachedAudioRef != null ||
                            attachedMdFiles.isNotEmpty()

                        if (hasAnyChips) {
                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                selectedPriority?.let { prio ->
                                    val prioColor = when (prio) {
                                        "A" -> PriorityA
                                        "B" -> PriorityB
                                        "C" -> PriorityC
                                        else -> accentBlue
                                    }
                                    val prioLabel = when (prio) {
                                        "A" -> "Alta (A)"
                                        "B" -> "Media (B)"
                                        "C" -> "Baja (C)"
                                        else -> "($prio)"
                                    }
                                    ComposerMetadataChip(
                                        label = prioLabel,
                                        bgColor = prioColor.copy(alpha = 0.16f),
                                        textColor = prioColor,
                                        onClick = {
                                            activePanel = if (activePanel == ComposerPanel.PRIORITY) ComposerPanel.NONE else ComposerPanel.PRIORITY
                                        },
                                        onClear = { selectedPriority = null }
                                    )
                                }

                                if (dueDate.isNotBlank() || startTime.isNotBlank() || endTime.isNotBlank()) {
                                    val scheduleLabel = buildString {
                                        if (dueDate.isNotBlank()) append(dueDate)
                                        if (startTime.isNotBlank()) {
                                            if (isNotEmpty()) append(" · ")
                                            append(startTime)
                                            if (endTime.isNotBlank()) append("-$endTime")
                                        }
                                    }
                                    ComposerMetadataChip(
                                        label = scheduleLabel,
                                        bgColor = chipBg,
                                        textColor = accentBlue,
                                        onClick = {
                                            activePanel = if (activePanel == ComposerPanel.SCHEDULE) ComposerPanel.NONE else ComposerPanel.SCHEDULE
                                        },
                                        onClear = {
                                            dueDate = ""
                                            startTime = ""
                                            endTime = ""
                                        }
                                    )
                                }

                                attachedMdFiles.forEach { md ->
                                    ComposerMetadataChip(
                                        label = "📄 $md",
                                        bgColor = chipBg,
                                        textColor = accentBlue,
                                        onClick = { markdownFileToEditInComposer = md },
                                        onClear = {
                                            val updated = textState.text
                                                .replace("[$md]", "")
                                                .replace(Regex("""\s{2,}"""), " ")
                                                .trim()
                                            textState = TextFieldValue(updated, TextRange(updated.length))
                                        }
                                    )
                                }

                                if (attachedAudioRef != null) {
                                    ComposerMetadataChip(
                                        label = "🎙 ${attachedAudioRef.substringAfterLast('/')}",
                                        bgColor = chipBg,
                                        textColor = primaryTextColor,
                                        onClick = {},
                                        onClear = {
                                            val updated = textState.text
                                                .replace("audio:[$attachedAudioRef]", "")
                                                .replace(Regex("""\s{2,}"""), " ")
                                                .trim()
                                            textState = TextFieldValue(updated, TextRange(updated.length))
                                        }
                                    )
                                }

                                attachedImageRefs.forEach { imgRef ->
                                    val file = remember(imgRef) { TaskImageStorage.resolveImageFile(context, imgRef) }
                                    Surface(
                                        shape = RoundedCornerShape(10.dp),
                                        color = chipBg,
                                        modifier = Modifier.border(1.dp, dividerColor, RoundedCornerShape(10.dp))
                                    ) {
                                        Row(
                                            modifier = Modifier.padding(start = 5.dp, end = 6.dp, top = 4.dp, bottom = 4.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                                        ) {
                                            AsyncImage(
                                                model = file,
                                                contentDescription = "Imagen adjunta",
                                                contentScale = ContentScale.Crop,
                                                modifier = Modifier
                                                    .size(22.dp)
                                                    .clip(RoundedCornerShape(4.dp))
                                            )
                                            Text(
                                                text = imgRef.substringAfterLast('/'),
                                                color = primaryTextColor,
                                                style = MaterialTheme.typography.labelSmall,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                            Icon(
                                                imageVector = Icons.Default.Close,
                                                contentDescription = "Quitar imagen",
                                                tint = secondaryTextColor,
                                                modifier = Modifier
                                                    .size(16.dp)
                                                    .clickable {
                                                        val updated = textState.text
                                                            .replace("image:[$imgRef]", "")
                                                            .replace(Regex("""\s{2,}"""), " ")
                                                            .trim()
                                                        textState = TextFieldValue(updated, TextRange(updated.length))
                                                    }
                                            )
                                        }
                                    }
                                }
                            }
                        }

                        // Expandable inline picker panels (Priority, +/@ Tags, Calendar/Schedule)
                        AnimatedVisibility(visible = activePanel != ComposerPanel.NONE) {
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = panelBg,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .border(1.dp, dividerColor, RoundedCornerShape(12.dp))
                            ) {
                                when (activePanel) {
                                    ComposerPanel.PRIORITY -> {
                                        Column(
                                            modifier = Modifier.padding(12.dp),
                                            verticalArrangement = Arrangement.spacedBy(8.dp)
                                        ) {
                                            Text(
                                                text = "Prioridad",
                                                style = MaterialTheme.typography.labelMedium,
                                                fontWeight = FontWeight.SemiBold,
                                                color = secondaryTextColor
                                            )
                                            Row(
                                                modifier = Modifier.fillMaxWidth(),
                                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                                            ) {
                                                listOf(
                                                    "A" to ("Alta" to PriorityA),
                                                    "B" to ("Media" to PriorityB),
                                                    "C" to ("Baja" to PriorityC),
                                                    null to ("Ninguna" to secondaryTextColor)
                                                ).forEach { (code, meta) ->
                                                    val (label, color) = meta
                                                    val isSel = selectedPriority == code
                                                    Box(
                                                        modifier = Modifier
                                                            .weight(1f)
                                                            .clip(RoundedCornerShape(8.dp))
                                                            .background(if (isSel) color.copy(alpha = 0.2f) else chipBg)
                                                            .border(
                                                                width = if (isSel) 1.5.dp else 1.dp,
                                                                color = if (isSel) color else dividerColor,
                                                                shape = RoundedCornerShape(8.dp)
                                                            )
                                                            .clickable {
                                                                selectedPriority = code
                                                                activePanel = ComposerPanel.NONE
                                                            }
                                                            .padding(vertical = 9.dp),
                                                        contentAlignment = Alignment.Center
                                                    ) {
                                                        Text(
                                                            text = code?.let { "($it) $label" } ?: label,
                                                            color = color,
                                                            fontSize = 12.sp,
                                                            fontWeight = FontWeight.SemiBold,
                                                            maxLines = 1
                                                        )
                                                    }
                                                }
                                            }
                                        }
                                    }

                                    ComposerPanel.TAGS -> {
                                        Column(
                                            modifier = Modifier.padding(12.dp),
                                            verticalArrangement = Arrangement.spacedBy(8.dp)
                                        ) {
                                            Row(
                                                modifier = Modifier.fillMaxWidth(),
                                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                                verticalAlignment = Alignment.CenterVertically
                                            ) {
                                                Text(
                                                    text = "Proyectos y contextos",
                                                    style = MaterialTheme.typography.labelMedium,
                                                    fontWeight = FontWeight.SemiBold,
                                                    color = secondaryTextColor,
                                                    modifier = Modifier.weight(1f)
                                                )
                                                OutlinedButton(
                                                    onClick = {
                                                        val sep = if (textState.text.isEmpty() || textState.text.endsWith(" ") || textState.text.endsWith("\n")) "" else " "
                                                        val updated = "${textState.text}$sep+"
                                                        textState = TextFieldValue(updated, TextRange(updated.length))
                                                        focusRequester.requestFocus()
                                                    },
                                                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 2.dp),
                                                    modifier = Modifier.height(32.dp)
                                                ) {
                                                    Text("Escribir +", fontSize = 12.sp, color = accentBlue)
                                                }
                                                OutlinedButton(
                                                    onClick = {
                                                        val sep = if (textState.text.isEmpty() || textState.text.endsWith(" ") || textState.text.endsWith("\n")) "" else " "
                                                        val updated = "${textState.text}$sep@"
                                                        textState = TextFieldValue(updated, TextRange(updated.length))
                                                        focusRequester.requestFocus()
                                                    },
                                                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 2.dp),
                                                    modifier = Modifier.height(32.dp)
                                                ) {
                                                    Text("Escribir @", fontSize = 12.sp, color = accentBlue)
                                                }
                                            }

                                            val cleanProjects = remember(availableProjects) {
                                                availableProjects.filter { !it.startsWith("id_") }.take(12)
                                            }
                                            if (cleanProjects.isNotEmpty() || availableContexts.isNotEmpty()) {
                                                FlowRow(
                                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                                    verticalArrangement = Arrangement.spacedBy(6.dp)
                                                ) {
                                                    cleanProjects.forEach { proj ->
                                                        val token = "+$proj"
                                                        val active = textState.text.contains(token)
                                                        FilterChip(
                                                            selected = active,
                                                            onClick = {
                                                                val updated = if (active) {
                                                                    textState.text.replace(token, "").replace(Regex("""\s{2,}"""), " ").trim()
                                                                } else {
                                                                    TaskComposerLogic.appendToken(textState.text, token)
                                                                }
                                                                textState = TextFieldValue(updated, TextRange(updated.length))
                                                            },
                                                            label = { Text(token, color = getTagColor(proj), fontWeight = FontWeight.SemiBold) }
                                                        )
                                                    }
                                                    availableContexts.take(12).forEach { ctx ->
                                                        val token = "@$ctx"
                                                        val active = textState.text.contains(token)
                                                        FilterChip(
                                                            selected = active,
                                                            onClick = {
                                                                val updated = if (active) {
                                                                    textState.text.replace(token, "").replace(Regex("""\s{2,}"""), " ").trim()
                                                                } else {
                                                                    TaskComposerLogic.appendToken(textState.text, token)
                                                                }
                                                                textState = TextFieldValue(updated, TextRange(updated.length))
                                                            },
                                                            label = { Text(token, color = getTagColor(ctx), fontWeight = FontWeight.SemiBold) }
                                                        )
                                                    }
                                                }
                                            } else {
                                                Text(
                                                    text = "Usa +proyecto o @contexto en la tarea para clasificarla.",
                                                    style = MaterialTheme.typography.bodySmall,
                                                    color = secondaryTextColor
                                                )
                                            }
                                        }
                                    }

                                    ComposerPanel.SCHEDULE -> {
                                        Column(
                                            modifier = Modifier.padding(12.dp),
                                            verticalArrangement = Arrangement.spacedBy(8.dp)
                                        ) {
                                            Row(
                                                modifier = Modifier.fillMaxWidth(),
                                                horizontalArrangement = Arrangement.SpaceBetween,
                                                verticalAlignment = Alignment.CenterVertically
                                            ) {
                                                Text(
                                                    text = "Fecha y horario",
                                                    style = MaterialTheme.typography.labelMedium,
                                                    fontWeight = FontWeight.SemiBold,
                                                    color = secondaryTextColor
                                                )
                                                OutlinedButton(
                                                    onClick = { showMaterialDatePicker = true },
                                                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 2.dp),
                                                    modifier = Modifier.height(32.dp)
                                                ) {
                                                    Icon(
                                                        imageVector = Icons.Default.CalendarMonth,
                                                        contentDescription = null,
                                                        tint = accentBlue,
                                                        modifier = Modifier.size(15.dp)
                                                    )
                                                    Spacer(modifier = Modifier.width(4.dp))
                                                    Text("Calendario", fontSize = 12.sp, color = accentBlue)
                                                }
                                            }

                                            Row(
                                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                                modifier = Modifier.horizontalScroll(rememberScrollState())
                                            ) {
                                                FilterChip(
                                                    selected = dueDate == todayStr,
                                                    onClick = { dueDate = todayStr },
                                                    label = { Text("Hoy") }
                                                )
                                                FilterChip(
                                                    selected = dueDate == tomorrowStr,
                                                    onClick = { dueDate = tomorrowStr },
                                                    label = { Text("Mañana") }
                                                )
                                                FilterChip(
                                                    selected = dueDate.isBlank(),
                                                    onClick = { dueDate = "" },
                                                    label = { Text("Sin fecha") }
                                                )
                                            }

                                            OutlinedTextField(
                                                value = dueDate,
                                                onValueChange = { dueDate = it },
                                                label = { Text("Fecha (AAAA-MM-DD)") },
                                                placeholder = { Text(todayStr) },
                                                singleLine = true,
                                                modifier = Modifier.fillMaxWidth()
                                            )

                                            Row(
                                                modifier = Modifier.fillMaxWidth(),
                                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                                            ) {
                                                OutlinedTextField(
                                                    value = startTime,
                                                    onValueChange = { startTime = it },
                                                    label = { Text("Inicio (HH:MM)") },
                                                    placeholder = { Text("09:00") },
                                                    singleLine = true,
                                                    modifier = Modifier.weight(1f)
                                                )
                                                OutlinedTextField(
                                                    value = endTime,
                                                    onValueChange = { endTime = it },
                                                    label = { Text("Fin (HH:MM)") },
                                                    placeholder = { Text("10:00") },
                                                    singleLine = true,
                                                    modifier = Modifier.weight(1f)
                                                )
                                            }
                                        }
                                    }

                                    ComposerPanel.MARKDOWN -> {
                                        val mergedMarkdownFiles = remember(availableMarkdownFiles, attachedMdFiles) {
                                            (availableMarkdownFiles + attachedMdFiles).distinct().sorted()
                                        }
                                        Column(
                                            modifier = Modifier.padding(12.dp),
                                            verticalArrangement = Arrangement.spacedBy(8.dp)
                                        ) {
                                            Row(
                                                modifier = Modifier.fillMaxWidth(),
                                                horizontalArrangement = Arrangement.SpaceBetween,
                                                verticalAlignment = Alignment.CenterVertically
                                            ) {
                                                Text(
                                                    text = "Notas Markdown (.md)",
                                                    style = MaterialTheme.typography.labelMedium,
                                                    fontWeight = FontWeight.SemiBold,
                                                    color = secondaryTextColor
                                                )
                                                Row(
                                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                                    verticalAlignment = Alignment.CenterVertically
                                                ) {
                                                    if (workspaceController != null) {
                                                        OutlinedButton(
                                                            onClick = { showOrphanCleanupDialog = true },
                                                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp),
                                                            modifier = Modifier
                                                                .height(32.dp)
                                                                .testTag("composer_cleanup_orphan_md_button")
                                                        ) {
                                                            Icon(
                                                                imageVector = Icons.Outlined.CleaningServices,
                                                                contentDescription = null,
                                                                tint = accentBlue,
                                                                modifier = Modifier.size(14.dp)
                                                            )
                                                            Spacer(modifier = Modifier.width(4.dp))
                                                            Text("Limpiar huérfanos", fontSize = 11.sp, color = accentBlue)
                                                        }
                                                    }
                                                    OutlinedButton(
                                                        onClick = { showNewMarkdownDialog = true },
                                                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp),
                                                        modifier = Modifier
                                                            .height(32.dp)
                                                            .testTag("composer_new_md_button")
                                                    ) {
                                                        Text("+ Nuevo .md", fontSize = 11.sp, color = accentBlue)
                                                    }
                                                }
                                            }

                                            if (mergedMarkdownFiles.isEmpty()) {
                                                Text(
                                                    text = "No hay archivos .md todavía. Pulsa '+ Nuevo .md' para crear uno y adjuntarlo.",
                                                    style = MaterialTheme.typography.bodySmall,
                                                    color = secondaryTextColor
                                                )
                                            } else {
                                                Column(
                                                    modifier = Modifier
                                                        .fillMaxWidth()
                                                        .heightIn(max = 190.dp)
                                                        .verticalScroll(rememberScrollState()),
                                                    verticalArrangement = Arrangement.spacedBy(6.dp)
                                                ) {
                                                    mergedMarkdownFiles.forEach { md ->
                                                        val token = "[$md]"
                                                        val isAttached = textState.text.contains(token, ignoreCase = true)
                                                        Surface(
                                                            shape = RoundedCornerShape(10.dp),
                                                            color = if (isAttached) accentBlue.copy(alpha = 0.12f) else chipBg,
                                                            modifier = Modifier
                                                                .fillMaxWidth()
                                                                .border(
                                                                    width = if (isAttached) 1.dp else 0.5.dp,
                                                                    color = if (isAttached) accentBlue.copy(alpha = 0.55f) else dividerColor,
                                                                    shape = RoundedCornerShape(10.dp)
                                                                )
                                                        ) {
                                                            Row(
                                                                modifier = Modifier
                                                                    .fillMaxWidth()
                                                                    .padding(start = 4.dp, end = 4.dp, top = 2.dp, bottom = 2.dp),
                                                                verticalAlignment = Alignment.CenterVertically
                                                            ) {
                                                                Checkbox(
                                                                    checked = isAttached,
                                                                    onCheckedChange = { checked ->
                                                                        val updated = if (checked) {
                                                                            TaskComposerLogic.appendToken(textState.text, token)
                                                                        } else {
                                                                            textState.text
                                                                                .replace(Regex("""\[${Regex.escape(md)}\]""", RegexOption.IGNORE_CASE), "")
                                                                                .replace(Regex("""\s{2,}"""), " ")
                                                                                .trim()
                                                                        }
                                                                        textState = TextFieldValue(updated, TextRange(updated.length))
                                                                    }
                                                                )
                                                                Row(
                                                                    modifier = Modifier
                                                                        .weight(1f)
                                                                        .clip(RoundedCornerShape(6.dp))
                                                                        .clickable { markdownFileToEditInComposer = md }
                                                                        .padding(horizontal = 4.dp, vertical = 8.dp),
                                                                    verticalAlignment = Alignment.CenterVertically,
                                                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                                                ) {
                                                                    Icon(
                                                                        imageVector = Icons.Outlined.Description,
                                                                        contentDescription = null,
                                                                        tint = accentBlue,
                                                                        modifier = Modifier.size(16.dp)
                                                                    )
                                                                    Text(
                                                                        text = md,
                                                                        style = MaterialTheme.typography.bodySmall.copy(
                                                                            fontWeight = if (isAttached) FontWeight.SemiBold else FontWeight.Medium
                                                                        ),
                                                                        color = primaryTextColor,
                                                                        maxLines = 1,
                                                                        overflow = TextOverflow.Ellipsis
                                                                    )
                                                                }
                                                                IconButton(
                                                                    onClick = { markdownFileToEditInComposer = md },
                                                                    modifier = Modifier.size(36.dp)
                                                                ) {
                                                                    Icon(
                                                                        imageVector = Icons.AutoMirrored.Filled.OpenInNew,
                                                                        contentDescription = "Abrir editor de $md",
                                                                        tint = accentBlue,
                                                                        modifier = Modifier.size(17.dp)
                                                                    )
                                                                }
                                                                if (workspaceController != null) {
                                                                    IconButton(
                                                                        onClick = { markdownFileToDelete = md },
                                                                        modifier = Modifier.size(36.dp)
                                                                    ) {
                                                                        Icon(
                                                                            imageVector = Icons.Outlined.Delete,
                                                                            contentDescription = "Eliminar $md",
                                                                            tint = MaterialTheme.colorScheme.error,
                                                                            modifier = Modifier.size(17.dp)
                                                                        )
                                                                    }
                                                                }
                                                            }
                                                        }
                                                    }
                                                }
                                            }
                                        }
                                    }

                                    ComposerPanel.NONE -> Unit
                                }
                            }
                        }
                    }

                    // Live inline + / @ autocomplete suggestions bar right above the toolbar
                    if (tokenQuery != null && suggestions.isNotEmpty()) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState())
                                .padding(horizontal = 16.dp, vertical = 4.dp),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            suggestions.take(8).forEach { tag ->
                                Surface(
                                    shape = RoundedCornerShape(14.dp),
                                    color = chipBg,
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(14.dp))
                                        .clickable {
                                            textState = TaskComposerLogic.applyTokenSuggestion(textState, tokenQuery, tag)
                                        }
                                ) {
                                    Text(
                                        text = "${tokenQuery.prefixChar}$tag",
                                        color = getTagColor(tag),
                                        fontWeight = FontWeight.SemiBold,
                                        style = MaterialTheme.typography.labelMedium,
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                                    )
                                }
                            }
                        }
                    }

                    HorizontalDivider(color = dividerColor.copy(alpha = 0.65f))

                    // Bottom action bar docked directly above the Android keyboard:
                    // [≡ Detalles] [⚑ Prioridad] [+/@ Etiquetas] [🕒 Calendario] [📄 Markdown] [🎙 Micro] [🖼 Imagen] ... [Guardar]
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(start = 4.dp, end = 6.dp, top = 2.dp, bottom = 4.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        // 1. Details icon (≡)
                        IconButton(
                            onClick = { detailsExpanded = !detailsExpanded },
                            modifier = Modifier
                                .defaultMinSize(minWidth = 38.dp, minHeight = 48.dp)
                                .size(width = 38.dp, height = 48.dp)
                                .testTag("composer_details_button")
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.Notes,
                                contentDescription = "Añadir detalles",
                                tint = if (detailsExpanded || detailsText.isNotBlank()) accentBlue else secondaryTextColor,
                                modifier = Modifier.size(21.dp)
                            )
                        }

                        // 2. Priority icon (⚑) - explicitly to the left of +/@ and calendar/clock
                        val priorityIconTint = when (selectedPriority) {
                            "A" -> PriorityA
                            "B" -> PriorityB
                            "C" -> PriorityC
                            else -> if (activePanel == ComposerPanel.PRIORITY) accentBlue else secondaryTextColor
                        }
                        IconButton(
                            onClick = {
                                activePanel = if (activePanel == ComposerPanel.PRIORITY) ComposerPanel.NONE else ComposerPanel.PRIORITY
                            },
                            modifier = Modifier
                                .defaultMinSize(minWidth = 38.dp, minHeight = 48.dp)
                                .size(width = 38.dp, height = 48.dp)
                                .testTag("composer_priority_button")
                        ) {
                            Icon(
                                imageVector = if (selectedPriority != null) Icons.Filled.Flag else Icons.Outlined.Flag,
                                contentDescription = "Prioridad",
                                tint = priorityIconTint,
                                modifier = Modifier.size(20.dp)
                            )
                        }

                        // 3. "+" or "@" icon in the star's position, between Priority and Calendar/Clock
                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier
                                .defaultMinSize(minWidth = 38.dp, minHeight = 48.dp)
                                .size(width = 38.dp, height = 48.dp)
                                .clip(CircleShape)
                                .clickable {
                                    activePanel = if (activePanel == ComposerPanel.TAGS) ComposerPanel.NONE else ComposerPanel.TAGS
                                }
                                .semantics { contentDescription = "Proyectos y etiquetas (+ o @)" }
                                .testTag("composer_tags_button")
                        ) {
                            Text(
                                text = "+/@",
                                color = if (activePanel == ComposerPanel.TAGS) accentBlue else secondaryTextColor,
                                fontSize = 13.5.sp,
                                fontWeight = FontWeight.Bold,
                                fontFamily = FontFamily.Monospace,
                                maxLines = 1
                            )
                        }

                        // 4. Calendar / Clock icon (🕒) - explicitly to the right of +/@
                        val hasSchedule = dueDate.isNotBlank() || startTime.isNotBlank() || endTime.isNotBlank()
                        IconButton(
                            onClick = {
                                activePanel = if (activePanel == ComposerPanel.SCHEDULE) ComposerPanel.NONE else ComposerPanel.SCHEDULE
                            },
                            modifier = Modifier
                                .defaultMinSize(minWidth = 38.dp, minHeight = 48.dp)
                                .size(width = 38.dp, height = 48.dp)
                                .testTag("composer_schedule_button")
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.Schedule,
                                contentDescription = "Calendario y horario",
                                tint = if (activePanel == ComposerPanel.SCHEDULE || hasSchedule) accentBlue else secondaryTextColor,
                                modifier = Modifier.size(20.dp)
                            )
                        }

                        // 5. Markdown icon (📄) - explicitly to the right of Date icon
                        IconButton(
                            onClick = {
                                val next = if (activePanel == ComposerPanel.MARKDOWN) ComposerPanel.NONE else ComposerPanel.MARKDOWN
                                activePanel = next
                                if (next == ComposerPanel.MARKDOWN) {
                                    workspaceController?.onRefreshMarkdownFiles?.invoke()
                                }
                            },
                            modifier = Modifier
                                .defaultMinSize(minWidth = 38.dp, minHeight = 48.dp)
                                .size(width = 38.dp, height = 48.dp)
                                .testTag("composer_markdown_button")
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.Description,
                                contentDescription = "Adjuntar nota Markdown (.md)",
                                tint = if (activePanel == ComposerPanel.MARKDOWN || attachedMdFiles.isNotEmpty()) accentBlue else secondaryTextColor,
                                modifier = Modifier.size(20.dp)
                            )
                        }

                        // 6. Microphone icon (🎙) - further to the right
                        IconButton(
                            onClick = {
                                val hasPermission = ContextCompat.checkSelfPermission(
                                    context,
                                    Manifest.permission.RECORD_AUDIO
                                ) == PackageManager.PERMISSION_GRANTED
                                if (hasPermission) {
                                    showVoiceRecorderDialog = true
                                } else {
                                    audioPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
                                }
                            },
                            modifier = Modifier
                                .defaultMinSize(minWidth = 38.dp, minHeight = 48.dp)
                                .size(width = 38.dp, height = 48.dp)
                                .testTag("composer_mic_button")
                        ) {
                            Icon(
                                imageVector = if (attachedAudioRef != null) Icons.Filled.Mic else Icons.Outlined.Mic,
                                contentDescription = "Grabar nota de voz",
                                tint = if (attachedAudioRef != null) accentBlue else secondaryTextColor,
                                modifier = Modifier.size(20.dp)
                            )
                        }

                        // 7. Image icon (🖼) - furthest right of the icon group
                        IconButton(
                            onClick = { showImageAttachDialog = true },
                            modifier = Modifier
                                .defaultMinSize(minWidth = 38.dp, minHeight = 48.dp)
                                .size(width = 38.dp, height = 48.dp)
                                .testTag("composer_image_button")
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.Image,
                                contentDescription = "Adjuntar o pegar imagen",
                                tint = if (attachedImageRefs.isNotEmpty()) accentBlue else secondaryTextColor,
                                modifier = Modifier.size(20.dp)
                            )
                        }

                        Spacer(modifier = Modifier.weight(1f))

                        // 8. Guardar button on far right
                        TextButton(
                            enabled = canSave,
                            onClick = saveTaskAndClose,
                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 6.dp),
                            modifier = Modifier
                                .defaultMinSize(minHeight = 48.dp)
                                .testTag("composer_save_button")
                        ) {
                            Text(
                                text = "Guardar",
                                color = if (canSave) accentBlue else secondaryTextColor.copy(alpha = 0.45f),
                                fontSize = 15.sp,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1
                            )
                        }
                    }
                }
            }
        }

    if (showMaterialDatePicker) {
        val initialMillis = remember(dueDate) {
            if (dueDate.isNotBlank()) {
                runCatching {
                    SimpleDateFormat("yyyy-MM-dd", Locale.US).apply {
                        timeZone = TimeZone.getTimeZone("UTC")
                    }.parse(dueDate)?.time
                }.getOrNull()
            } else {
                System.currentTimeMillis()
            }
        }
        val datePickerState = rememberDatePickerState(initialSelectedDateMillis = initialMillis)
        DatePickerDialog(
            onDismissRequest = { showMaterialDatePicker = false },
            confirmButton = {
                TextButton(
                    onClick = {
                        val selectedMillis = datePickerState.selectedDateMillis
                        if (selectedMillis != null) {
                            val utcFormatter = SimpleDateFormat("yyyy-MM-dd", Locale.US).apply {
                                timeZone = TimeZone.getTimeZone("UTC")
                            }
                            dueDate = utcFormatter.format(Date(selectedMillis))
                        }
                        showMaterialDatePicker = false
                    }
                ) {
                    Text("Aceptar")
                }
            },
            dismissButton = {
                TextButton(onClick = { showMaterialDatePicker = false }) {
                    Text("Cancelar")
                }
            }
        ) {
            DatePicker(state = datePickerState)
        }
    }

    if (showVoiceRecorderDialog) {
        VoiceTaskRecorderDialog(
            isSubtaskMode = isSubtaskMode || taskToEdit?.isSubtask == true,
            initialNote = textState.text.trim(),
            onDismiss = { showVoiceRecorderDialog = false },
            onSaveAudioTask = { recordedTitle, audioPath ->
                showVoiceRecorderDialog = false
                val baseText = textState.text.trim()
                val nextText = if (baseText.isBlank()) {
                    "$recordedTitle audio:[$audioPath]"
                } else {
                    TaskComposerLogic.appendToken(baseText, "audio:[$audioPath]")
                }
                textState = TextFieldValue(nextText, TextRange(nextText.length))
            }
        )
    }

    if (showImageAttachDialog) {
        TaskImageAttachmentDialog(
            isSubtaskMode = isSubtaskMode || taskToEdit?.isSubtask == true,
            initialNote = textState.text.trim(),
            onDismiss = { showImageAttachDialog = false },
            onSaveImageTask = { imageTitle, imagePath ->
                showImageAttachDialog = false
                val baseText = textState.text.trim()
                val nextText = if (baseText.isBlank()) {
                    "$imageTitle image:[$imagePath]"
                } else {
                    TaskComposerLogic.appendToken(baseText, "image:[$imagePath]")
                }
                textState = TextFieldValue(nextText, TextRange(nextText.length))
            }
        )
    }

    if (showNewMarkdownDialog) {
        var newMdNameInput by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { showNewMarkdownDialog = false },
            title = { Text("Nuevo archivo Markdown") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = "Se creará el archivo .md en tu servidor WebDAV y se adjuntará a esta tarea.",
                        style = MaterialTheme.typography.bodySmall,
                        color = secondaryTextColor
                    )
                    OutlinedTextField(
                        value = newMdNameInput,
                        onValueChange = { newMdNameInput = it },
                        label = { Text("Nombre (ej. notas_proyecto)") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    OutlinedButton(
                        enabled = newMdNameInput.isNotBlank(),
                        onClick = {
                            val raw = newMdNameInput.trim()
                            showNewMarkdownDialog = false
                            onCreateMarkdownFile(raw) { created ->
                                val next = TaskComposerLogic.appendToken(textState.text, "[$created]")
                                textState = TextFieldValue(next, TextRange(next.length))
                            }
                        }
                    ) {
                        Text("Crear y adjuntar")
                    }
                    Button(
                        enabled = newMdNameInput.isNotBlank(),
                        onClick = {
                            val raw = newMdNameInput.trim()
                            showNewMarkdownDialog = false
                            onCreateMarkdownFile(raw) { created ->
                                val next = TaskComposerLogic.appendToken(textState.text, "[$created]")
                                textState = TextFieldValue(next, TextRange(next.length))
                                if (workspaceController != null) {
                                    markdownFileToEditInComposer = created
                                }
                            }
                        }
                    ) {
                        Text("Crear y abrir")
                    }
                }
            },
            dismissButton = {
                TextButton(onClick = { showNewMarkdownDialog = false }) {
                    Text("Cancelar")
                }
            }
        )
    }

    markdownFileToDelete?.let { targetMd ->
        AlertDialog(
            onDismissRequest = { markdownFileToDelete = null },
            title = { Text("Eliminar archivo Markdown") },
            text = {
                Text("¿Seguro que deseas eliminar \"$targetMd\" del servidor WebDAV y desvincularlo de las tareas?")
            },
            confirmButton = {
                Button(
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error),
                    onClick = {
                        markdownFileToDelete = null
                        val controller = workspaceController
                        if (controller != null) {
                            scope.launch {
                                val res = controller.onDeleteMarkdownFile(targetMd)
                                if (res.isSuccess) {
                                    val updated = textState.text
                                        .replace(Regex("""\[${Regex.escape(targetMd)}\]""", RegexOption.IGNORE_CASE), "")
                                        .replace(Regex("""\s{2,}"""), " ")
                                        .trim()
                                    textState = TextFieldValue(updated, TextRange(updated.length))
                                    Toast.makeText(context, "Archivo $targetMd eliminado", Toast.LENGTH_SHORT).show()
                                } else {
                                    Toast.makeText(
                                        context,
                                        res.exceptionOrNull()?.message ?: "Error al eliminar $targetMd",
                                        Toast.LENGTH_SHORT
                                    ).show()
                                }
                            }
                        }
                    }
                ) {
                    Text("Eliminar")
                }
            },
            dismissButton = {
                TextButton(onClick = { markdownFileToDelete = null }) {
                    Text("Cancelar")
                }
            }
        )
    }

    if (showOrphanCleanupDialog && workspaceController != null) {
        OrphanMarkdownCleanupDialog(
            onFindOrphans = { workspaceController.onFindOrphanMarkdownFiles() },
            onDeleteOrphans = { orphans -> workspaceController.onDeleteOrphanMarkdownFiles(orphans) },
            onDismiss = { showOrphanCleanupDialog = false }
        )
    }

    markdownFileToEditInComposer?.let { targetMd ->
        val controller = workspaceController
        if (controller != null) {
            Dialog(
                onDismissRequest = { markdownFileToEditInComposer = null },
                properties = DialogProperties(
                    usePlatformDefaultWidth = false,
                    decorFitsSystemWindows = false
                )
            ) {
                MarkdownViewerScreen(
                    filename = targetMd,
                    taskRepository = controller.taskRepository,
                    onNavigateBack = { markdownFileToEditInComposer = null },
                    onFileDeleted = { deleted ->
                        val updated = textState.text
                            .replace(Regex("""\[${Regex.escape(deleted)}\]""", RegexOption.IGNORE_CASE), "")
                            .replace(Regex("""\s{2,}"""), " ")
                            .trim()
                        textState = TextFieldValue(updated, TextRange(updated.length))
                        markdownFileToEditInComposer = null
                    },
                    onOpenLinkedTask = { linkedTask ->
                        markdownFileToEditInComposer = null
                        onDismiss()
                        controller.onOpenTaskInList(linkedTask)
                    }
                )
            }
        }
    }
}

@Composable
private fun ComposerMetadataChip(
    label: String,
    bgColor: Color,
    textColor: Color,
    onClick: () -> Unit,
    onClear: () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(10.dp),
        color = bgColor
    ) {
        Row(
            modifier = Modifier
                .clickable(onClick = onClick)
                .padding(start = 10.dp, end = 6.dp, top = 5.dp, bottom = 5.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(5.dp)
        ) {
            Text(
                text = label,
                color = textColor,
                style = MaterialTheme.typography.labelSmall,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Icon(
                imageVector = Icons.Default.Close,
                contentDescription = "Quitar $label",
                tint = textColor.copy(alpha = 0.78f),
                modifier = Modifier
                    .size(14.dp)
                    .clickable(onClick = onClear)
            )
        }
    }
}

@Composable
fun BottomSubtaskComposerBar(
    onOpenComposer: (
        panel: ComposerPanel,
        detailsExpanded: Boolean,
        triggerVoice: Boolean,
        triggerImage: Boolean
    ) -> Unit,
    modifier: Modifier = Modifier
) {
    val isDarkTheme = MaterialTheme.colorScheme.background.luminance() < 0.5f
    val sheetBg = if (isDarkTheme) Color(0xFF1F2229) else Color(0xFFFFFFFF)
    val secondaryTextColor = if (isDarkTheme) Color(0xFF9AA0A6) else Color(0xFF5F6368)
    val dividerColor = if (isDarkTheme) Color(0xFF333844) else Color(0xFFE2E6EE)

    Surface(
        shape = RoundedCornerShape(topStart = 20.dp, topEnd = 20.dp),
        color = sheetBg,
        tonalElevation = if (isDarkTheme) 4.dp else 2.dp,
        shadowElevation = 10.dp,
        modifier = modifier
            .fillMaxWidth()
            .testTag("maximized_subtask_composer_bar")
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { onOpenComposer(ComposerPanel.NONE, false, false, false) }
                    .padding(top = 8.dp, bottom = 2.dp),
                contentAlignment = Alignment.Center
            ) {
                Box(
                    modifier = Modifier
                        .width(34.dp)
                        .height(3.dp)
                        .clip(CircleShape)
                        .background(dividerColor)
                )
            }

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { onOpenComposer(ComposerPanel.NONE, false, false, false) }
                    .padding(horizontal = 18.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(
                    text = "Nueva subtarea",
                    color = secondaryTextColor,
                    fontSize = 17.sp,
                    lineHeight = 24.sp
                )
            }

            HorizontalDivider(color = dividerColor.copy(alpha = 0.65f))

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 4.dp, end = 6.dp, top = 2.dp, bottom = 4.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(
                    onClick = { onOpenComposer(ComposerPanel.NONE, true, false, false) },
                    modifier = Modifier
                        .defaultMinSize(minWidth = 38.dp, minHeight = 48.dp)
                        .size(width = 38.dp, height = 48.dp)
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.Notes,
                        contentDescription = "Añadir detalles",
                        tint = secondaryTextColor,
                        modifier = Modifier.size(21.dp)
                    )
                }

                IconButton(
                    onClick = { onOpenComposer(ComposerPanel.PRIORITY, false, false, false) },
                    modifier = Modifier
                        .defaultMinSize(minWidth = 38.dp, minHeight = 48.dp)
                        .size(width = 38.dp, height = 48.dp)
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Flag,
                        contentDescription = "Prioridad",
                        tint = secondaryTextColor,
                        modifier = Modifier.size(20.dp)
                    )
                }

                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .defaultMinSize(minWidth = 38.dp, minHeight = 48.dp)
                        .size(width = 38.dp, height = 48.dp)
                        .clip(CircleShape)
                        .clickable { onOpenComposer(ComposerPanel.TAGS, false, false, false) }
                        .semantics { contentDescription = "Proyectos y etiquetas (+ o @)" }
                ) {
                    Text(
                        text = "+/@",
                        color = secondaryTextColor,
                        fontSize = 13.5.sp,
                        fontWeight = FontWeight.Bold,
                        fontFamily = FontFamily.Monospace,
                        maxLines = 1
                    )
                }

                IconButton(
                    onClick = { onOpenComposer(ComposerPanel.SCHEDULE, false, false, false) },
                    modifier = Modifier
                        .defaultMinSize(minWidth = 38.dp, minHeight = 48.dp)
                        .size(width = 38.dp, height = 48.dp)
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Schedule,
                        contentDescription = "Calendario y horario",
                        tint = secondaryTextColor,
                        modifier = Modifier.size(20.dp)
                    )
                }

                IconButton(
                    onClick = { onOpenComposer(ComposerPanel.MARKDOWN, false, false, false) },
                    modifier = Modifier
                        .defaultMinSize(minWidth = 38.dp, minHeight = 48.dp)
                        .size(width = 38.dp, height = 48.dp)
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Description,
                        contentDescription = "Adjuntar nota Markdown (.md)",
                        tint = secondaryTextColor,
                        modifier = Modifier.size(20.dp)
                    )
                }

                IconButton(
                    onClick = { onOpenComposer(ComposerPanel.NONE, false, true, false) },
                    modifier = Modifier
                        .defaultMinSize(minWidth = 38.dp, minHeight = 48.dp)
                        .size(width = 38.dp, height = 48.dp)
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Mic,
                        contentDescription = "Grabar nota de voz",
                        tint = secondaryTextColor,
                        modifier = Modifier.size(20.dp)
                    )
                }

                IconButton(
                    onClick = { onOpenComposer(ComposerPanel.NONE, false, false, true) },
                    modifier = Modifier
                        .defaultMinSize(minWidth = 38.dp, minHeight = 48.dp)
                        .size(width = 38.dp, height = 48.dp)
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Image,
                        contentDescription = "Adjuntar o pegar imagen",
                        tint = secondaryTextColor,
                        modifier = Modifier.size(20.dp)
                    )
                }

                Spacer(modifier = Modifier.weight(1f))

                TextButton(
                    enabled = false,
                    onClick = { onOpenComposer(ComposerPanel.NONE, false, false, false) },
                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 6.dp),
                    modifier = Modifier.defaultMinSize(minHeight = 48.dp)
                ) {
                    Text(
                        text = "Guardar",
                        color = secondaryTextColor.copy(alpha = 0.45f),
                        fontSize = 15.sp,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1
                    )
                }
            }
        }
    }
}
