/*
 * Copyright (c) 2026 TEMA.
 *
 * SPDX-License-Identifier: AGPL-3.0-only OR LicenseRef-Element-Commercial.
 * Please see LICENSE files in the repository root for full details.
 */

package io.element.android.features.messages.impl.tema

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import io.element.android.compound.theme.ElementTheme
import io.element.android.compound.tokens.generated.CompoundIcons
import io.element.android.features.messages.impl.R
import io.element.android.libraries.designsystem.theme.components.Icon
import io.element.android.libraries.designsystem.theme.components.ModalBottomSheet
import io.element.android.libraries.designsystem.theme.components.Text
import io.element.android.libraries.preferences.api.store.QuickReply
import io.element.android.libraries.preferences.api.store.QuickReplyFolder
import kotlinx.coroutines.flow.MutableSharedFlow

/** Text to put into the message field (a quick reply was picked). */
object TemaComposerInsert {
    val requests = MutableSharedFlow<String>(extraBufferCapacity = 4)
}

private val FolderColors = listOf(
    Color(0xFF3B82F6), Color(0xFF22A06B), Color(0xFFF59E0B), Color(0xFF8B5CF6),
    Color(0xFFEF4444), Color(0xFF06B6D4), Color(0xFFEC4899), Color(0xFF64748B),
)

/** Folder id of the replies saved before folders existed: shown as their own folder. */
private const val NO_FOLDER = ""

/**
 * TEMA quick replies, like the CRM: «БЫСТРЫЕ ОТВЕТЫ» lists colored folders with the number of replies in each;
 * a folder opens its replies, a reply goes into the message field. The gear turns on editing: rename (pencil),
 * delete (bin) and a field at the bottom to add a folder or a reply.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TemaQuickRepliesSheet(
    folders: List<QuickReplyFolder>,
    replies: List<QuickReply>,
    onPick: (String) -> Unit,
    onSaveFolder: (QuickReplyFolder) -> Unit,
    onDeleteFolder: (String) -> Unit,
    onSaveReply: (reply: QuickReply, previousKey: String?) -> Unit,
    onDeleteReply: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    var openFolderId by remember { mutableStateOf<String?>(null) }
    var editMode by remember { mutableStateOf(false) }
    var editingKey by remember { mutableStateOf<String?>(null) }
    val noFolderName = stringResource(R.string.screen_tema_qr_no_folder)
    val shownFolders = remember(folders, replies, noFolderName) {
        val known = folders.map { it.id }.toSet()
        if (replies.any { it.folderId !in known }) folders + QuickReplyFolder(NO_FOLDER, noFolderName, 7) else folders
    }
    val knownIds = remember(folders) { folders.map { it.id }.toSet() }
    fun repliesOf(id: String) = replies.filter { if (id == NO_FOLDER) it.folderId !in knownIds else it.folderId == id }
    val openFolder = shownFolders.firstOrNull { it.id == openFolderId }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        scrollable = false,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .imePadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp)
                .padding(bottom = 12.dp),
        ) {
            // Header: back (inside a folder), title, gear, close.
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (openFolder != null) {
                    RoundIcon(CompoundIcons.ArrowLeft(), stringResource(R.string.screen_tema_qr_back)) {
                        openFolderId = null
                        editingKey = null
                    }
                }
                Text(
                    text = (openFolder?.name ?: stringResource(R.string.screen_tema_qr_title)).uppercase(),
                    style = ElementTheme.typography.fontBodySmMedium.copy(fontWeight = FontWeight.Bold),
                    color = ElementTheme.colors.textSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier
                        .weight(1f)
                        .padding(start = 4.dp),
                )
                RoundIcon(
                    icon = CompoundIcons.Settings(),
                    description = stringResource(R.string.screen_tema_qr_edit),
                    highlighted = editMode,
                ) {
                    editMode = !editMode
                    editingKey = null
                }
                RoundIcon(CompoundIcons.Close(), stringResource(R.string.screen_tema_qr_close), onClick = onDismiss)
            }

            if (openFolder == null) {
                shownFolders.forEach { folder ->
                    val key = "folder:" + folder.id
                    if (editingKey == key) {
                        InlineField(initial = folder.name, onDone = { name ->
                            if (name.isNotBlank() && folder.id != NO_FOLDER) onSaveFolder(folder.copy(name = name.trim()))
                            editingKey = null
                        })
                    } else {
                        ListRow(
                            editMode = editMode && folder.id != NO_FOLDER,
                            onClick = {
                                openFolderId = folder.id
                                editingKey = null
                            },
                            onEdit = { editingKey = key },
                            onDelete = { onDeleteFolder(folder.id) },
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(38.dp)
                                    .clip(RoundedCornerShape(11.dp))
                                    .background(FolderColors[folder.colorIndex.mod(FolderColors.size)]),
                                contentAlignment = Alignment.Center,
                            ) {
                                Icon(imageVector = CompoundIcons.Folder(), contentDescription = null, tint = Color.White, modifier = Modifier.size(20.dp))
                            }
                            Text(
                                text = folder.name,
                                style = ElementTheme.typography.fontBodyLgMedium,
                                color = ElementTheme.colors.textPrimary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier
                                    .weight(1f)
                                    .padding(start = 14.dp),
                            )
                            if (!editMode) {
                                Box(
                                    modifier = Modifier
                                        .heightIn(min = 24.dp)
                                        .clip(RoundedCornerShape(50))
                                        .background(ElementTheme.colors.bgSubtleSecondary)
                                        .padding(horizontal = 8.dp, vertical = 2.dp),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Text(
                                        text = repliesOf(folder.id).size.toString(),
                                        style = ElementTheme.typography.fontBodySmMedium.copy(fontWeight = FontWeight.Bold),
                                        color = ElementTheme.colors.textSecondary,
                                    )
                                }
                                Icon(
                                    imageVector = CompoundIcons.ChevronRight(),
                                    contentDescription = null,
                                    tint = ElementTheme.colors.iconSecondary,
                                    modifier = Modifier
                                        .padding(start = 6.dp)
                                        .size(18.dp),
                                )
                            }
                        }
                    }
                }
                if (editMode) {
                    AddField(placeholder = stringResource(R.string.screen_tema_qr_new_folder)) { name ->
                        val used = folders.map { it.colorIndex }.toSet()
                        val color = FolderColors.indices.firstOrNull { it !in used } ?: folders.size
                        onSaveFolder(QuickReplyFolder("f_" + System.currentTimeMillis(), name, color))
                    }
                }
            } else {
                val items = repliesOf(openFolder.id)
                if (items.isEmpty() && !editMode) {
                    Text(
                        text = stringResource(R.string.screen_tema_qr_empty),
                        style = ElementTheme.typography.fontBodyMdRegular,
                        color = ElementTheme.colors.textSecondary,
                        modifier = Modifier.padding(vertical = 14.dp, horizontal = 4.dp),
                    )
                }
                items.forEach { reply ->
                    val key = "reply:" + reply.key
                    if (editingKey == key) {
                        InlineField(initial = reply.text, onDone = { text ->
                            if (text.isNotBlank()) onSaveReply(reply.copy(text = text.trim()), reply.key)
                            editingKey = null
                        })
                    } else {
                        ListRow(
                            editMode = editMode,
                            onClick = { onPick(reply.text) },
                            onEdit = { editingKey = key },
                            onDelete = { onDeleteReply(reply.key) },
                        ) {
                            Text(
                                text = reply.text,
                                style = ElementTheme.typography.fontBodyLgRegular,
                                color = ElementTheme.colors.textPrimary,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f),
                            )
                        }
                    }
                }
                if (editMode) {
                    AddField(placeholder = stringResource(R.string.screen_tema_qr_new_reply)) { text ->
                        val base = text.trim().split(' ').first().lowercase().filter { it.isLetterOrDigit() }.ifEmpty { "ответ" }.take(16)
                        var keyName = base
                        var n = 2
                        while (replies.any { it.key == keyName }) keyName = base + n++
                        onSaveReply(QuickReply(keyName, text.trim(), openFolder.id), null)
                    }
                }
            }
        }
    }
}

@Composable
private fun RoundIcon(icon: ImageVector, description: String, highlighted: Boolean = false, onClick: () -> Unit) {
    Box(
        modifier = Modifier
            .size(36.dp)
            .clip(CircleShape)
            .background(if (highlighted) ElementTheme.colors.bgSubtleSecondary else Color.Transparent)
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            imageVector = icon,
            contentDescription = description,
            tint = if (highlighted) ElementTheme.colors.iconAccentPrimary else ElementTheme.colors.iconSecondary,
            modifier = Modifier.size(20.dp),
        )
    }
}

@Composable
private fun ListRow(
    editMode: Boolean,
    onClick: () -> Unit,
    onEdit: () -> Unit,
    onDelete: () -> Unit,
    content: @Composable androidx.compose.foundation.layout.RowScope.() -> Unit,
) {
    Column {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 52.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Row(
                modifier = Modifier
                    .weight(1f)
                    .clip(RoundedCornerShape(10.dp))
                    .clickable(onClick = onClick)
                    .padding(vertical = 10.dp, horizontal = 2.dp),
                verticalAlignment = Alignment.CenterVertically,
                content = content,
            )
            if (editMode) {
                RoundIcon(CompoundIcons.Edit(), stringResource(R.string.screen_tema_qr_rename), onClick = onEdit)
                Box(
                    modifier = Modifier
                        .size(36.dp)
                        .clip(CircleShape)
                        .clickable(onClick = onDelete),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = CompoundIcons.Delete(),
                        contentDescription = stringResource(R.string.screen_tema_qr_delete),
                        tint = ElementTheme.colors.iconCriticalPrimary,
                        modifier = Modifier.size(20.dp),
                    )
                }
            }
        }
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(1.dp)
                .background(ElementTheme.colors.bgSubtleSecondary)
        )
    }
}

@Composable
private fun InlineField(initial: String, onDone: (String) -> Unit) {
    var text by remember { mutableStateOf(initial) }
    FieldRow(value = text, onValueChange = { text = it }, placeholder = "", actionIcon = CompoundIcons.Check()) { onDone(text) }
}

@Composable
private fun AddField(placeholder: String, onAdd: (String) -> Unit) {
    var text by remember { mutableStateOf("") }
    FieldRow(value = text, onValueChange = { text = it }, placeholder = placeholder, actionIcon = CompoundIcons.Plus()) {
        if (text.isNotBlank()) {
            onAdd(text.trim())
            text = ""
        }
    }
}

@Composable
private fun FieldRow(value: String, onValueChange: (String) -> Unit, placeholder: String, actionIcon: ImageVector, onAction: () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Box(
            modifier = Modifier
                .weight(1f)
                .heightIn(min = 42.dp)
                .clip(RoundedCornerShape(12.dp))
                .background(ElementTheme.colors.bgSubtleSecondary)
                .padding(horizontal = 12.dp, vertical = 10.dp),
            contentAlignment = Alignment.CenterStart,
        ) {
            if (value.isEmpty() && placeholder.isNotEmpty()) {
                Text(text = placeholder, style = ElementTheme.typography.fontBodyLgRegular, color = ElementTheme.colors.textSecondary)
            }
            BasicTextField(
                value = value,
                onValueChange = onValueChange,
                textStyle = ElementTheme.typography.fontBodyLgRegular.copy(color = ElementTheme.colors.textPrimary),
                cursorBrush = SolidColor(ElementTheme.colors.textPrimary),
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                keyboardActions = KeyboardActions(onDone = { onAction() }),
                modifier = Modifier.fillMaxWidth(),
            )
        }
        Box(
            modifier = Modifier
                .size(42.dp)
                .clip(RoundedCornerShape(12.dp))
                .background(ElementTheme.colors.bgAccentRest)
                .clickable(onClick = onAction),
            contentAlignment = Alignment.Center,
        ) {
            Icon(imageVector = actionIcon, contentDescription = null, tint = Color.White, modifier = Modifier.size(20.dp))
        }
    }
}
