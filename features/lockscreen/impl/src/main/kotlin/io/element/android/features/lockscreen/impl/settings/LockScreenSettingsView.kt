/*
 * Copyright (c) 2025 Element Creations Ltd.
 * Copyright 2023-2025 New Vector Ltd.
 *
 * SPDX-License-Identifier: AGPL-3.0-only OR LicenseRef-Element-Commercial.
 * Please see LICENSE files in the repository root for full details.
 */

package io.element.android.features.lockscreen.impl.settings

import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.text.input.KeyboardType
import io.element.android.libraries.designsystem.components.dialogs.TextFieldDialog
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.tooling.preview.PreviewParameter
import io.element.android.features.lockscreen.impl.R
import io.element.android.libraries.designsystem.components.dialogs.ConfirmationDialog
import io.element.android.libraries.designsystem.components.preferences.PreferenceCategory
import io.element.android.libraries.designsystem.components.preferences.PreferenceDivider
import io.element.android.libraries.designsystem.components.preferences.PreferencePage
import io.element.android.libraries.designsystem.components.preferences.PreferenceSwitch
import io.element.android.libraries.designsystem.preview.ElementPreview
import io.element.android.libraries.designsystem.preview.PreviewsDayNight
import io.element.android.libraries.designsystem.theme.components.ListItem
import io.element.android.libraries.designsystem.theme.components.ListItemStyle
import io.element.android.libraries.designsystem.theme.components.Text

@Composable
fun LockScreenSettingsView(
    state: LockScreenSettingsState,
    onChangePinClick: () -> Unit,
    onBackClick: () -> Unit,
    modifier: Modifier = Modifier,
    isDuressPinSet: Boolean = false,
    onSetDuressPin: (String) -> Unit = {},
    onRemoveDuressPin: () -> Unit = {},
    isDecoyPinSet: Boolean = false,
    onSetDecoyPin: (String) -> Unit = {},
    onRemoveDecoyPin: () -> Unit = {},
) {
    var showDuressDialog by remember { mutableStateOf(false) }
    var showDecoyDialog by remember { mutableStateOf(false) }
    PreferencePage(
        title = stringResource(id = io.element.android.libraries.ui.strings.R.string.common_screen_lock),
        onBackClick = onBackClick,
        modifier = modifier
    ) {
        PreferenceCategory(showTopDivider = false) {
            ListItem(
                content = {
                    Text(stringResource(id = R.string.screen_app_lock_settings_change_pin))
                },
                onClick = onChangePinClick,
            )
            PreferenceDivider()
            if (state.showRemovePinOption) {
                ListItem(
                    content = {
                        Text(stringResource(id = R.string.screen_app_lock_settings_remove_pin))
                    },
                    style = ListItemStyle.Destructive,
                    onClick = {
                        state.eventSink(LockScreenSettingsEvent.OnRemovePin)
                    }
                )
            }
            PreferenceDivider()
            ListItem(
                content = { Text(stringResource(id = R.string.screen_tema_duress_pin_title)) },
                supportingContent = {
                    Text(
                        stringResource(
                            id = if (isDuressPinSet) R.string.screen_tema_duress_pin_on else R.string.screen_tema_duress_pin_off
                        )
                    )
                },
                onClick = { showDuressDialog = true },
            )
            if (isDuressPinSet) {
                ListItem(
                    content = { Text(stringResource(id = R.string.screen_tema_duress_pin_remove)) },
                    style = ListItemStyle.Destructive,
                    onClick = onRemoveDuressPin,
                )
            }
            PreferenceDivider()
            ListItem(
                content = { Text(stringResource(id = R.string.screen_tema_decoy_pin_title)) },
                supportingContent = {
                    Text(
                        stringResource(
                            id = if (isDecoyPinSet) R.string.screen_tema_decoy_pin_on else R.string.screen_tema_decoy_pin_off
                        )
                    )
                },
                onClick = { showDecoyDialog = true },
            )
            if (isDecoyPinSet) {
                ListItem(
                    content = { Text(stringResource(id = R.string.screen_tema_decoy_pin_remove)) },
                    style = ListItemStyle.Destructive,
                    onClick = onRemoveDecoyPin,
                )
            }
            if (state.showToggleBiometric) {
                PreferenceDivider()
                PreferenceSwitch(
                    title = stringResource(id = R.string.screen_app_lock_settings_enable_biometric_unlock),
                    isChecked = state.isBiometricEnabled,
                    onCheckedChange = {
                        state.eventSink(LockScreenSettingsEvent.ToggleBiometricAllowed)
                    }
                )
            }
        }
    }
    if (showDuressDialog) {
        TextFieldDialog(
            title = stringResource(id = R.string.screen_tema_duress_pin_title),
            content = stringResource(id = R.string.screen_tema_duress_pin_message),
            value = "",
            placeholder = "0000",
            validation = { it != null && it.length == 4 && it.all(Char::isDigit) },
            onValidationErrorMessage = stringResource(id = R.string.screen_tema_duress_pin_error),
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
            onSubmit = {
                showDuressDialog = false
                onSetDuressPin(it)
            },
            onDismissRequest = { showDuressDialog = false },
        )
    }
    if (showDecoyDialog) {
        TextFieldDialog(
            title = stringResource(id = R.string.screen_tema_decoy_pin_title),
            content = stringResource(id = R.string.screen_tema_decoy_pin_message),
            value = "",
            placeholder = "0000",
            validation = { it != null && it.length == 4 && it.all(Char::isDigit) },
            onValidationErrorMessage = stringResource(id = R.string.screen_tema_duress_pin_error),
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
            onSubmit = {
                showDecoyDialog = false
                onSetDecoyPin(it)
            },
            onDismissRequest = { showDecoyDialog = false },
        )
    }
    if (state.showRemovePinConfirmation) {
        ConfirmationDialog(
            title = stringResource(id = R.string.screen_app_lock_settings_remove_pin_alert_title),
            content = stringResource(id = R.string.screen_app_lock_settings_remove_pin_alert_message),
            onSubmitClick = {
                state.eventSink(LockScreenSettingsEvent.ConfirmRemovePin)
            },
            onDismiss = {
                state.eventSink(LockScreenSettingsEvent.CancelRemovePin)
            }
        )
    }
}

@PreviewsDayNight
@Composable
internal fun LockScreenSettingsViewPreview(
    @PreviewParameter(LockScreenSettingsStatePreviewParam::class) state: LockScreenSettingsState,
) {
    ElementPreview {
        LockScreenSettingsView(
            state = state,
            onChangePinClick = {},
            onBackClick = {},
        )
    }
}
