package com.example.ui.tasks.components

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.content.contentReceiver
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Image
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.example.image.TaskImageStorage
import com.example.ui.theme.getTagColor
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun QuickAddBar(
    isSubtaskMode: Boolean,
    allProjects: List<String>,
    allContexts: List<String>,
    onSubmit: (String) -> Unit,
    onAudioTaskRecorded: ((title: String, audioPath: String) -> Unit)? = null,
    onImageTaskAdded: ((title: String, imagePath: String) -> Unit)? = null,
    modifier: Modifier = Modifier,
    autoFocus: Boolean = false
) {
    val context = LocalContext.current
    var textState by remember { mutableStateOf(TextFieldValue("")) }
    var attachedImagePath by remember { mutableStateOf<String?>(null) }
    var autocompleteType by remember { mutableStateOf<Char?>(null) }
    var autocompleteFilter by remember { mutableStateOf("") }
    val focusRequester = remember { FocusRequester() }

    LaunchedEffect(autoFocus, isSubtaskMode) {
        if (autoFocus) {
            focusRequester.requestFocus()
        }
    }

    val receiveImageListener = rememberImageContentReceiveListener { newPath ->
        val prev = attachedImagePath
        if (prev != null && prev != newPath) {
            TaskImageStorage.deleteLocalImageFile(context, prev)
        }
        attachedImagePath = newPath
    }

    val submitCurrent = {
        val currentText = textState.text.trim()
        val pendingImg = attachedImagePath
        if (pendingImg != null) {
            val stamp = SimpleDateFormat("HH:mm", Locale.getDefault()).format(Date())
            val finalTitle = currentText.ifBlank { "Imagen ($stamp)" }
            if (onImageTaskAdded != null) {
                onImageTaskAdded(finalTitle, pendingImg)
            } else {
                onSubmit("$finalTitle image:[$pendingImg]")
            }
            textState = TextFieldValue("")
            attachedImagePath = null
        } else if (currentText.isNotEmpty()) {
            onSubmit(textState.text)
            textState = TextFieldValue("")
        }
    }

    val rawText = textState.text
    val cursorPos = textState.selection.start

    val isAutocompleteActive = remember(rawText, cursorPos) {
        val textBefore = rawText.take(cursorPos)
        val lastWord = textBefore.substringAfterLast(' ')
        if (lastWord.startsWith("+") || lastWord.startsWith("@")) {
            autocompleteType = lastWord.first()
            autocompleteFilter = lastWord.substring(1)
            true
        } else {
            autocompleteType = null
            autocompleteFilter = ""
            false
        }
    }

    val suggestions = remember(autocompleteType, autocompleteFilter, allProjects, allContexts) {
        when (autocompleteType) {
            '+' -> allProjects.filter { !it.startsWith("id_") && it.startsWith(autocompleteFilter, ignoreCase = true) }
            '@' -> allContexts.filter { it.startsWith(autocompleteFilter, ignoreCase = true) }
            else -> emptyList()
        }
    }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(8.dp))
            .background(MaterialTheme.colorScheme.surfaceVariant)
            .padding(8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        if (attachedImagePath != null) {
            val file = remember(attachedImagePath) {
                TaskImageStorage.resolveImageFile(context, attachedImagePath!!)
            }
            Surface(
                shape = RoundedCornerShape(8.dp),
                color = MaterialTheme.colorScheme.surface,
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 8.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    AsyncImage(
                        model = file,
                        contentDescription = "Imagen pegada",
                        contentScale = ContentScale.Crop,
                        modifier = Modifier
                            .size(40.dp)
                            .clip(RoundedCornerShape(6.dp))
                            .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(6.dp))
                    )
                    Spacer(modifier = Modifier.width(10.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                imageVector = Icons.Default.Image,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(14.dp)
                            )
                            Spacer(modifier = Modifier.width(4.dp))
                            Text(
                                text = "Imagen pegada lista para subir",
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        Text(
                            text = file.name,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    Box(
                        modifier = Modifier
                            .size(28.dp)
                            .clip(CircleShape)
                            .clickable {
                                attachedImagePath?.let { TaskImageStorage.deleteLocalImageFile(context, it) }
                                attachedImagePath = null
                            },
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Default.Close,
                            contentDescription = "Quitar imagen",
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(16.dp)
                        )
                    }
                }
            }
        }

        OutlinedTextField(
            value = textState,
            onValueChange = { textState = it },
            placeholder = {
                Text(
                    if (isSubtaskMode) "Escribe la subtarea completa o pega una imagen…" else "Escribe la tarea completa o pega una imagen…",
                    style = MaterialTheme.typography.bodyMedium
                )
            },
            singleLine = false,
            minLines = if (isSubtaskMode) 3 else 2,
            maxLines = 6,
            colors = OutlinedTextFieldDefaults.colors(
                focusedBorderColor = MaterialTheme.colorScheme.primary,
                unfocusedBorderColor = Color.Transparent,
                focusedContainerColor = MaterialTheme.colorScheme.surface,
                unfocusedContainerColor = MaterialTheme.colorScheme.surface
            ),
            shape = RoundedCornerShape(8.dp),
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = if (isSubtaskMode) 96.dp else 72.dp)
                .focusRequester(focusRequester)
                .contentReceiver(receiveImageListener)
                .testTag(if (isSubtaskMode) "subtask_quick_add_input" else "task_quick_add_input")
        )

        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Text(
                text = "+proyecto · @contexto · pega imagen",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f)
            )

            if (onImageTaskAdded != null) {
                TaskImageIconButton(
                    isSubtaskMode = isSubtaskMode,
                    initialNote = textState.text.trim(),
                    onImageTaskSaved = { title, imagePath ->
                        attachedImagePath?.let { TaskImageStorage.deleteLocalImageFile(context, it) }
                        attachedImagePath = null
                        onImageTaskAdded(title, imagePath)
                        textState = TextFieldValue("")
                    },
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier
                        .size(48.dp)
                        .clip(RoundedCornerShape(8.dp))
                        .background(MaterialTheme.colorScheme.surface)
                )
            }

            if (onAudioTaskRecorded != null) {
                VoiceMicIconButton(
                    isSubtaskMode = isSubtaskMode,
                    initialNote = textState.text.trim(),
                    onAudioTaskRecorded = { title, audioPath ->
                        onAudioTaskRecorded(title, audioPath)
                        textState = TextFieldValue("")
                    },
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier
                        .size(48.dp)
                        .clip(RoundedCornerShape(8.dp))
                        .background(MaterialTheme.colorScheme.surface)
                )
            }

            Button(
                onClick = submitCurrent,
                enabled = textState.text.isNotBlank() || attachedImagePath != null,
                shape = RoundedCornerShape(8.dp),
                contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 14.dp, vertical = 8.dp),
                modifier = Modifier
                    .heightIn(min = 48.dp)
                    .testTag("quick_add_submit_button")
            ) {
                Text(
                    text = "Añadir",
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.SemiBold
                )
                Spacer(modifier = Modifier.width(4.dp))
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.ArrowForward,
                    contentDescription = "Añadir",
                    modifier = Modifier.size(16.dp)
                )
            }
        }

        // Autocomplete suggestions popup
        DropdownMenu(
            expanded = isAutocompleteActive && suggestions.isNotEmpty(),
            onDismissRequest = { autocompleteType = null }
        ) {
            suggestions.take(6).forEach { item ->
                DropdownMenuItem(
                    text = {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                text = if (autocompleteType == '+') "#" else "@",
                                color = getTagColor(item),
                                fontWeight = FontWeight.Bold
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(text = item)
                        }
                    },
                    onClick = {
                        val textBefore = rawText.take(cursorPos)
                        val lastWordStart = textBefore.lastIndexOf(' ').let { if (it == -1) 0 else it + 1 }
                        val textAfter = rawText.substring(cursorPos)
                        val prefix = rawText.substring(0, lastWordStart)
                        val inserted = "$autocompleteType$item "
                        val newFullText = "$prefix$inserted$textAfter"
                        textState = TextFieldValue(
                            text = newFullText,
                            selection = androidx.compose.ui.text.TextRange(prefix.length + inserted.length)
                        )
                    }
                )
            }
        }
    }
}
