/*
 * Copyright (c) 2026 TEMA.
 *
 * SPDX-License-Identifier: AGPL-3.0-only OR LicenseRef-Element-Commercial.
 * Please see LICENSE files in the repository root for full details.
 */

package io.element.android.libraries.matrix.ui.tema

import android.widget.Toast
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.foundation.text.KeyboardOptions
import io.element.android.compound.theme.ElementTheme
import io.element.android.compound.tokens.generated.CompoundIcons
import io.element.android.libraries.designsystem.components.dialogs.ListDialog
import io.element.android.libraries.designsystem.components.list.ListItemContent
import io.element.android.libraries.designsystem.theme.components.IconSource
import io.element.android.libraries.designsystem.theme.components.ListItem
import io.element.android.libraries.designsystem.theme.components.Text
import io.element.android.libraries.designsystem.theme.components.TextButton
import io.element.android.libraries.designsystem.theme.components.TextField
import io.element.android.libraries.matrix.api.MatrixClient
import io.element.android.libraries.matrix.api.tema.TemaProfile
import io.element.android.libraries.matrix.ui.R
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/** TEMA: «@username», «Phone number» and «Can be found in search» rows of the settings screen. */
@Composable
fun TemaSearchSettings(client: MatrixClient) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var settings by remember { mutableStateOf<TemaProfile.Settings?>(null) }
    var dialog by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(Unit) { settings = TemaProfile.load(client) }
    val current = settings ?: TemaProfile.Settings()

    fun save(wanted: TemaProfile.Settings, done: String) {
        scope.launch {
            TemaProfile.save(client, wanted)
                .onSuccess {
                    settings = it
                    Toast.makeText(context, done, Toast.LENGTH_SHORT).show()
                }
                .onFailure { Toast.makeText(context, context.getString(R.string.screen_tema_search_save_failed), Toast.LENGTH_LONG).show() }
        }
    }

    ListItem(
        content = { Text(stringResource(R.string.screen_tema_username_title)) },
        supportingContent = { Text(current.username?.let { "@$it" } ?: stringResource(R.string.screen_tema_username_none)) },
        leadingContent = io.element.android.libraries.designsystem.theme.temaSettingIcon(CompoundIcons.Mention(), io.element.android.libraries.designsystem.theme.TemaSettingColor.Profile),
        onClick = { dialog = "username" },
    )
    ListItem(
        content = { Text(stringResource(R.string.screen_tema_phone_title)) },
        supportingContent = { Text(current.phone ?: stringResource(R.string.screen_tema_phone_none)) },
        leadingContent = io.element.android.libraries.designsystem.theme.temaSettingIcon(CompoundIcons.Mobile(), io.element.android.libraries.designsystem.theme.TemaSettingColor.Profile),
        onClick = { dialog = "phone" },
    )
    ListItem(
        content = { Text(stringResource(R.string.screen_tema_discoverable_title)) },
        leadingContent = io.element.android.libraries.designsystem.theme.temaSettingIcon(CompoundIcons.Search(), io.element.android.libraries.designsystem.theme.TemaSettingColor.Profile),
        trailingContent = ListItemContent.Switch(checked = current.discoverable, enabled = settings != null),
        onClick = {
            val on = !current.discoverable
            save(
                current.copy(discoverable = on),
                context.getString(if (on) R.string.screen_tema_discoverable_on else R.string.screen_tema_discoverable_off),
            )
        },
    )
    when (dialog) {
        "username" -> TemaUsernameDialog(
            client = client,
            current = current.username,
            onSave = { name ->
                dialog = null
                save(current.copy(username = name), context.getString(R.string.screen_tema_username_saved))
            },
            onDismiss = { dialog = null },
        )
        "phone" -> TemaPhoneDialog(
            current = current.phone,
            onSave = { phone ->
                dialog = null
                save(current.copy(phone = phone), context.getString(R.string.screen_tema_phone_saved))
            },
            onDismiss = { dialog = null },
        )
    }
}

/** Lets the user pick a @username; says at once whether it is valid and free. [onSave] gets null to remove it. */
@Composable
fun TemaUsernameDialog(
    client: MatrixClient,
    current: String?,
    onSave: (String?) -> Unit,
    onDismiss: () -> Unit,
) {
    var text by remember { mutableStateOf(current.orEmpty()) }
    var check by remember { mutableStateOf<TemaProfile.UsernameCheck?>(null) }
    val name = TemaProfile.normalizeUsername(text)
    LaunchedEffect(name) {
        check = null
        if (name.isEmpty() || name == current) return@LaunchedEffect
        if (!TemaProfile.isValidUsername(name)) {
            check = TemaProfile.UsernameCheck.Invalid
            return@LaunchedEffect
        }
        delay(400)
        check = TemaProfile.checkUsername(client, name)
    }
    ListDialog(
        title = stringResource(R.string.screen_tema_username_title),
        subtitle = stringResource(R.string.screen_tema_username_hint),
        submitText = stringResource(R.string.screen_tema_search_save),
        enabled = name != current && check == TemaProfile.UsernameCheck.Ok,
        onSubmit = { onSave(name) },
        onDismissRequest = onDismiss,
    ) {
        item {
            TextField(
                value = text,
                onValueChange = { text = it.take(33) },
                placeholder = "sultan_kg",
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
            )
        }
        item {
            val (message, ok) = when (check) {
                TemaProfile.UsernameCheck.Ok -> stringResource(R.string.screen_tema_username_free) to true
                TemaProfile.UsernameCheck.Taken -> stringResource(R.string.screen_tema_username_taken) to false
                TemaProfile.UsernameCheck.Invalid -> stringResource(R.string.screen_tema_username_invalid) to false
                null -> "" to true
            }
            if (message.isNotEmpty()) {
                Text(
                    text = message,
                    style = ElementTheme.typography.fontBodySmRegular,
                    color = if (ok) ElementTheme.colors.textSuccessPrimary else ElementTheme.colors.textCriticalPrimary,
                )
            }
        }
        if (current != null) {
            item {
                TextButton(
                    text = stringResource(R.string.screen_tema_username_remove),
                    destructive = true,
                    onClick = { onSave(null) },
                )
            }
        }
    }
}

/** Optional phone number, only so that friends can find the user from their contacts. [onSave] gets null to remove it. */
@Composable
fun TemaPhoneDialog(
    current: String?,
    onSave: (String?) -> Unit,
    onDismiss: () -> Unit,
) {
    var text by remember { mutableStateOf(current.orEmpty()) }
    val valid = TemaProfile.normalizePhone(text) != null
    ListDialog(
        title = stringResource(R.string.screen_tema_phone_title),
        subtitle = stringResource(R.string.screen_tema_phone_hint),
        submitText = stringResource(R.string.screen_tema_search_save),
        enabled = valid && text.trim() != current,
        onSubmit = { onSave(text.trim()) },
        onDismissRequest = onDismiss,
    ) {
        item {
            TextField(
                value = text,
                onValueChange = { text = it.take(20) },
                placeholder = "+996 555 123 456",
                singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                modifier = Modifier.fillMaxWidth(),
            )
        }
        if (current != null) {
            item {
                TextButton(
                    text = stringResource(R.string.screen_tema_phone_remove),
                    destructive = true,
                    onClick = { onSave(null) },
                )
            }
        }
    }
}
