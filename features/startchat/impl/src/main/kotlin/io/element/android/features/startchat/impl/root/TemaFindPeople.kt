/*
 * Copyright (c) 2026 TEMA.
 *
 * SPDX-License-Identifier: AGPL-3.0-only OR LicenseRef-Element-Commercial.
 * Please see LICENSE files in the repository root for full details.
 */

package io.element.android.features.startchat.impl.root

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.provider.ContactsContract
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.core.content.ContextCompat
import io.element.android.compound.theme.ElementTheme
import io.element.android.compound.tokens.generated.CompoundIcons
import io.element.android.features.startchat.impl.R
import io.element.android.libraries.designsystem.components.avatar.Avatar
import io.element.android.libraries.designsystem.components.avatar.AvatarSize
import io.element.android.libraries.designsystem.components.avatar.AvatarType
import io.element.android.libraries.designsystem.components.button.BackButton
import io.element.android.libraries.designsystem.components.dialogs.ListDialog
import io.element.android.libraries.designsystem.theme.components.Button
import io.element.android.libraries.designsystem.theme.components.Icon
import io.element.android.libraries.designsystem.theme.components.IconButton
import io.element.android.libraries.designsystem.theme.components.ListSectionHeader
import io.element.android.libraries.designsystem.theme.components.Surface
import io.element.android.libraries.designsystem.theme.components.Text
import io.element.android.libraries.designsystem.theme.components.TextButton
import io.element.android.libraries.designsystem.theme.components.TextField
import io.element.android.libraries.designsystem.theme.components.TopAppBar
import io.element.android.libraries.matrix.api.MatrixClient
import io.element.android.libraries.matrix.api.core.RoomId
import io.element.android.libraries.matrix.api.core.UserId
import io.element.android.libraries.matrix.api.tema.TemaProfile
import io.element.android.libraries.matrix.api.user.MatrixUser
import io.element.android.libraries.matrix.ui.model.getAvatarData
import io.element.android.libraries.matrix.ui.model.getBestName
import io.element.android.libraries.matrix.ui.tema.TemaUsernameDialog
import io.element.android.libraries.qrcode.QrCodeCameraView
import io.element.android.libraries.qrcode.QrCodeImage
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private enum class FindScreen { Search, Qr, Scan }

/** Someone found by @username, contacts or QR code; [contactName] is the name in the phone book, if found there. */
private data class Found(val userId: UserId, val username: String?, val contactName: String? = null)

/**
 * TEMA: «Find a person»: by @username or from the phone contacts, and by QR code (icon in the top bar).
 * Anyone found can be written to at once.
 */
@Composable
internal fun TemaFindPeopleDialog(
    client: MatrixClient,
    onOpenRoom: (RoomId) -> Unit,
    onInviteFriends: () -> Unit,
    onDismiss: () -> Unit,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var screen by remember { mutableStateOf(FindScreen.Search) }
    var selected by remember { mutableStateOf<Found?>(null) }
    var people by remember { mutableStateOf<List<TemaProfile.Person>?>(null) }
    LaunchedEffect(Unit) {
        people = runCatching { TemaProfile.listPeople(client) }.getOrElse { emptyList() }
    }

    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Surface(modifier = Modifier.fillMaxSize(), color = ElementTheme.colors.bgCanvasDefault) {
            Column(modifier = Modifier.fillMaxSize()) {
                TopAppBar(
                    titleStr = stringResource(if (screen == FindScreen.Search) R.string.screen_tema_find_title else R.string.screen_tema_qr_title),
                    navigationIcon = {
                        BackButton(onClick = { if (screen == FindScreen.Search) onDismiss() else screen = FindScreen.Search })
                    },
                    actions = {
                        if (screen == FindScreen.Search) {
                            IconButton(onClick = { screen = FindScreen.Qr }) {
                                Icon(imageVector = CompoundIcons.QrCode(), contentDescription = stringResource(R.string.screen_tema_qr_title))
                            }
                        }
                    },
                )
                when (screen) {
                    FindScreen.Search -> SearchContent(
                        client = client,
                        people = people,
                        onSelect = { selected = it },
                        onInviteFriends = onInviteFriends,
                    )
                    FindScreen.Qr -> QrContent(client = client, onScan = { screen = FindScreen.Scan })
                    FindScreen.Scan -> ScanContent(
                        serverName = client.userIdServerName(),
                        onFound = {
                            screen = FindScreen.Qr
                            selected = it
                        },
                    )
                }
            }
        }
        selected?.let { found ->
            PersonDialog(
                client = client,
                found = found,
                onWrite = {
                    selected = null
                    scope.launch {
                        TemaProfile.startChat(client, found.userId)
                            .onSuccess(onOpenRoom)
                            .onFailure { Toast.makeText(context, context.getString(R.string.screen_tema_find_chat_failed), Toast.LENGTH_LONG).show() }
                    }
                },
                onDismiss = { selected = null },
            )
        }
    }
}

@Composable
private fun SearchContent(
    client: MatrixClient,
    people: List<TemaProfile.Person>?,
    onSelect: (Found) -> Unit,
    onInviteFriends: () -> Unit,
) {
    var tab by remember { mutableIntStateOf(0) }
    Column(modifier = Modifier.fillMaxSize()) {
        Row(modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            TabChip(text = stringResource(R.string.screen_tema_find_tab_username), selected = tab == 0, onClick = { tab = 0 })
            TabChip(text = stringResource(R.string.screen_tema_find_tab_contacts), selected = tab == 1, onClick = { tab = 1 })
        }
        if (tab == 0) {
            UsernameTab(client = client, people = people, onSelect = onSelect)
        } else {
            ContactsTab(client = client, people = people, onSelect = onSelect, onInviteFriends = onInviteFriends)
        }
    }
}

@Composable
private fun TabChip(text: String, selected: Boolean, onClick: () -> Unit) {
    Text(
        text = text,
        style = ElementTheme.typography.fontBodyMdMedium,
        color = if (selected) ElementTheme.colors.textPrimary else ElementTheme.colors.textSecondary,
        modifier = Modifier
            .clip(RoundedCornerShape(16.dp))
            .background(if (selected) ElementTheme.colors.bgSubtleSecondary else Color.Transparent)
            .clickable(onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 6.dp),
    )
}

@Composable
private fun UsernameTab(client: MatrixClient, people: List<TemaProfile.Person>?, onSelect: (Found) -> Unit) {
    var query by remember { mutableStateOf("") }
    val q = TemaProfile.normalizeUsername(query)
    Column(modifier = Modifier.fillMaxSize()) {
        TextField(
            value = query,
            onValueChange = { query = it },
            placeholder = stringResource(R.string.screen_tema_find_username_placeholder),
            singleLine = true,
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 8.dp),
        )
        when {
            q.length < 2 -> Hint(stringResource(R.string.screen_tema_find_username_hint))
            people == null -> Hint(stringResource(R.string.screen_tema_find_loading))
            else -> {
                val results = people.filter { it.username?.contains(q) == true }
                if (results.isEmpty()) {
                    Hint(stringResource(R.string.screen_tema_find_nothing, q))
                } else {
                    LazyColumn {
                        items(results, key = { it.userId.value }) { person ->
                            PersonRow(client = client, userId = person.userId, subtitle = person.username?.let { "@$it" }) {
                                onSelect(Found(person.userId, person.username))
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ContactsTab(
    client: MatrixClient,
    people: List<TemaProfile.Person>?,
    onSelect: (Found) -> Unit,
    onInviteFriends: () -> Unit,
) {
    val context = LocalContext.current
    var granted by remember {
        mutableStateOf(ContextCompat.checkSelfPermission(context, Manifest.permission.READ_CONTACTS) == PackageManager.PERMISSION_GRANTED)
    }
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted = it }
    if (!granted) {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text(stringResource(R.string.screen_tema_find_contacts_title), style = ElementTheme.typography.fontHeadingSmMedium)
            Text(
                stringResource(R.string.screen_tema_find_contacts_hint),
                style = ElementTheme.typography.fontBodyMdRegular,
                color = ElementTheme.colors.textSecondary,
            )
            Button(
                text = stringResource(R.string.screen_tema_find_contacts_allow),
                onClick = { launcher.launch(Manifest.permission.READ_CONTACTS) },
                modifier = Modifier.fillMaxWidth(),
            )
        }
        return
    }
    val contacts by produceState<List<Pair<String, String>>?>(null) {
        value = withContext(Dispatchers.IO) { readPhoneContacts(context) }
    }
    val list = contacts
    if (list == null || people == null) {
        Hint(stringResource(R.string.screen_tema_find_loading))
        return
    }
    val byHash = people.filter { it.phoneHash != null }.associateBy { it.phoneHash }
    val inTema = list.mapNotNull { (name, phone) -> byHash[TemaProfile.phoneHash(phone)]?.let { name to it } }.distinctBy { it.second.userId }
    val inTemaHashes = inTema.map { it.second.phoneHash }.toSet()
    val others = list.filter { (_, phone) -> TemaProfile.phoneHash(phone) !in inTemaHashes }.distinctBy { it.first }
    LazyColumn {
        item { ListSectionHeader(title = stringResource(R.string.screen_tema_find_in_tema), hasDivider = false) }
        if (inTema.isEmpty()) {
            item { Hint(stringResource(R.string.screen_tema_find_nobody_yet)) }
        }
        items(inTema, key = { it.second.userId.value }) { (name, person) ->
            PersonRow(client = client, userId = person.userId, title = name, subtitle = person.username?.let { "@$it" }) {
                onSelect(Found(person.userId, person.username, contactName = name))
            }
        }
        item { ListSectionHeader(title = stringResource(R.string.screen_tema_find_invite_section), hasDivider = false) }
        items(others, key = { "c:" + it.first + it.second }) { (name, phone) ->
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(name, style = ElementTheme.typography.fontBodyLgMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(phone, style = ElementTheme.typography.fontBodySmRegular, color = ElementTheme.colors.textSecondary)
                }
                TextButton(text = stringResource(R.string.screen_tema_find_invite), onClick = onInviteFriends)
            }
        }
    }
}

@Composable
private fun QrContent(client: MatrixClient, onScan: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var settings by remember { mutableStateOf<TemaProfile.Settings?>(null) }
    var editUsername by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) { settings = TemaProfile.load(client) }
    val username = settings?.username
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(16.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        val qr = TemaProfile.qrContent(client, username)
        if (qr != null) {
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(20.dp))
                    .background(Color.White)
                    .padding(16.dp),
            ) {
                QrCodeImage(data = qr, modifier = Modifier.size(220.dp))
            }
            Text("@$username", style = ElementTheme.typography.fontHeadingSmMedium)
            Text(
                stringResource(R.string.screen_tema_qr_hint),
                style = ElementTheme.typography.fontBodyMdRegular,
                color = ElementTheme.colors.textSecondary,
                textAlign = TextAlign.Center,
            )
        } else if (settings != null) {
            Text(stringResource(R.string.screen_tema_qr_need_username), style = ElementTheme.typography.fontHeadingSmMedium, textAlign = TextAlign.Center)
            Text(
                stringResource(R.string.screen_tema_qr_need_username_hint),
                style = ElementTheme.typography.fontBodyMdRegular,
                color = ElementTheme.colors.textSecondary,
                textAlign = TextAlign.Center,
            )
            Button(text = stringResource(R.string.screen_tema_qr_set_username), onClick = { editUsername = true }, modifier = Modifier.fillMaxWidth())
        }
        Spacer(modifier = Modifier.height(8.dp))
        Button(text = stringResource(R.string.screen_tema_qr_scan), onClick = onScan, modifier = Modifier.fillMaxWidth())
    }
    if (editUsername) {
        TemaUsernameDialog(
            client = client,
            current = username,
            onSave = { name ->
                editUsername = false
                val current = settings ?: return@TemaUsernameDialog
                scope.launch {
                    TemaProfile.save(client, current.copy(username = name))
                        .onSuccess { settings = it }
                        .onFailure { Toast.makeText(context, context.getString(R.string.screen_tema_find_save_failed), Toast.LENGTH_LONG).show() }
                }
            },
            onDismiss = { editUsername = false },
        )
    }
}

@Composable
private fun ScanContent(serverName: String, onFound: (Found) -> Unit) {
    val context = LocalContext.current
    var granted by remember {
        mutableStateOf(ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED)
    }
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted = it }
    LaunchedEffect(Unit) { if (!granted) launcher.launch(Manifest.permission.CAMERA) }
    var scanning by remember { mutableStateOf(true) }
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(16.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Text(stringResource(R.string.screen_tema_qr_scan_hint), style = ElementTheme.typography.fontBodyLgMedium)
        if (granted) {
            QrCodeCameraView(
                onScanQrCode = { bytes ->
                    if (!scanning) return@QrCodeCameraView
                    val person = TemaProfile.parseQr(String(bytes), serverName)
                    if (person != null) {
                        scanning = false
                        onFound(Found(person.userId, person.username))
                    } else {
                        Toast.makeText(context, context.getString(R.string.screen_tema_qr_not_tema), Toast.LENGTH_SHORT).show()
                    }
                },
                isScanning = scanning,
                modifier = Modifier
                    .size(280.dp)
                    .clip(RoundedCornerShape(24.dp)),
            )
        } else {
            Hint(stringResource(R.string.screen_tema_qr_camera_needed))
        }
    }
}

@Composable
private fun PersonRow(client: MatrixClient, userId: UserId, subtitle: String?, title: String? = null, onClick: () -> Unit) {
    val user by produceState(MatrixUser(userId), userId) {
        client.getProfile(userId).getOrNull()?.let { value = it }
    }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Avatar(avatarData = user.getAvatarData(AvatarSize.RoomListItem), avatarType = AvatarType.User)
        Spacer(modifier = Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(title ?: user.getBestName(), style = ElementTheme.typography.fontBodyLgMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
            if (subtitle != null) {
                Text(subtitle, style = ElementTheme.typography.fontBodySmRegular, color = ElementTheme.colors.textSecondary, maxLines = 1)
            }
        }
    }
}

@Composable
private fun PersonDialog(client: MatrixClient, found: Found, onWrite: () -> Unit, onDismiss: () -> Unit) {
    val user by produceState(MatrixUser(found.userId), found.userId) {
        client.getProfile(found.userId).getOrNull()?.let { value = it }
    }
    ListDialog(
        title = found.contactName ?: user.getBestName(),
        subtitle = found.username?.let { "@$it" },
        submitText = stringResource(R.string.screen_tema_find_write),
        onSubmit = onWrite,
        onDismissRequest = onDismiss,
    ) {
        item {
            Box(modifier = Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                Avatar(avatarData = user.getAvatarData(AvatarSize.UserHeader), avatarType = AvatarType.User)
            }
        }
    }
}

@Composable
private fun Hint(text: String) {
    Text(
        text = text,
        style = ElementTheme.typography.fontBodyMdRegular,
        color = ElementTheme.colors.textSecondary,
        textAlign = TextAlign.Center,
        modifier = Modifier
            .fillMaxWidth()
            .padding(24.dp),
    )
}

/** Name and number of every phone in the phone book. */
private fun readPhoneContacts(context: Context): List<Pair<String, String>> {
    val result = mutableListOf<Pair<String, String>>()
    val projection = arrayOf(
        ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME,
        ContactsContract.CommonDataKinds.Phone.NUMBER,
    )
    runCatching {
        context.contentResolver.query(
            ContactsContract.CommonDataKinds.Phone.CONTENT_URI,
            projection,
            null,
            null,
            ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME + " ASC",
        )?.use { cursor ->
            while (cursor.moveToNext()) {
                val name = cursor.getString(0) ?: continue
                val number = cursor.getString(1) ?: continue
                result += name to number
            }
        }
    }
    return result
}
