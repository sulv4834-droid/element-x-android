/*
 * Copyright (c) 2026 TEMA.
 *
 * SPDX-License-Identifier: AGPL-3.0-only OR LicenseRef-Element-Commercial.
 * Please see LICENSE files in the repository root for full details.
 */

package io.element.android.features.messages.impl.timeline.components.event

import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.TextToolbar
import androidx.compose.ui.platform.TextToolbarStatus
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntRect
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Popup
import androidx.compose.ui.window.PopupPositionProvider
import androidx.compose.ui.window.PopupProperties
import io.element.android.compound.theme.ElementTheme
import io.element.android.features.messages.impl.tema.TemaHighlightRequests
import io.element.android.features.messages.impl.timeline.model.TimelineItem
import io.element.android.libraries.designsystem.theme.components.Text

/** TEMA: the message whose text is being selected, so «Выделить» can light it up. */
val LocalTemaTextEvent = compositionLocalOf<TimelineItem.Event?> { null }

/**
 * TEMA: the panel above selected text: «Скопировать · Выделить · Отправить», as in the prototype, in place of the
 * phone's «Copy / Select all». «Отправить» then offers «В чат TEMA» or «Другое приложение».
 */
class TemaTextToolbar : TextToolbar {
    class Request(val rect: Rect, val onCopy: (() -> Unit)?)

    var request by mutableStateOf<Request?>(null)
        private set
    var isSendStep by mutableStateOf(false)

    override val status: TextToolbarStatus
        get() = if (request != null) TextToolbarStatus.Shown else TextToolbarStatus.Hidden

    override fun showMenu(
        rect: Rect,
        onCopyRequested: (() -> Unit)?,
        onPasteRequested: (() -> Unit)?,
        onCutRequested: (() -> Unit)?,
        onSelectAllRequested: (() -> Unit)?,
    ) {
        isSendStep = false
        request = Request(rect, onCopyRequested)
    }

    override fun hide() {
        request = null
        isSendStep = false
    }
}

/** Shows the panel of [toolbar] above the selected text, while the phone shows a selection. */
@Composable
fun TemaTextToolbarPopup(toolbar: TemaTextToolbar) {
    val request = toolbar.request ?: return
    val context = LocalContext.current
    val event = LocalTemaTextEvent.current
    val gap = with(LocalDensity.current) { 10.dp.roundToPx() }
    val positionProvider = TemaToolbarPosition(request.rect, gap)

    /** Copies the selection with the phone, then reads it back: Compose gives the toolbar no other way to get the text. */
    fun selectedText(): String? {
        request.onCopy?.invoke() ?: return null
        val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
        return clipboard.primaryClip?.takeIf { it.itemCount > 0 }?.getItemAt(0)?.coerceToText(context)?.toString()
    }

    Popup(popupPositionProvider = positionProvider, properties = PopupProperties(focusable = false)) {
        Row(
            modifier = Modifier
                .shadow(8.dp, RoundedCornerShape(22.dp))
                .clip(RoundedCornerShape(22.dp))
                .background(ElementTheme.colors.bgCanvasDefaultLevel1)
                .padding(3.dp)
        ) {
            if (!toolbar.isSendStep) {
                ToolbarButton("Скопировать") {
                    request.onCopy?.invoke()
                    toolbar.hide()
                }
                if (event != null) {
                    ToolbarButton("Выделить") {
                        TemaHighlightRequests.toggle(event)
                        toolbar.hide()
                    }
                }
                ToolbarButton("Отправить") { toolbar.isSendStep = true }
            } else {
                ToolbarButton("В чат TEMA") {
                    val text = selectedText()
                    toolbar.hide()
                    // The app's own «share» flow: pick a chat, and the selected words are sent there.
                    if (!text.isNullOrEmpty()) context.temaSendText(text, toThisApp = true)
                }
                ToolbarButton("Другое приложение") {
                    val text = selectedText()
                    toolbar.hide()
                    if (!text.isNullOrEmpty()) context.temaSendText(text, toThisApp = false)
                }
            }
        }
    }
}

@Composable
private fun ToolbarButton(label: String, onClick: () -> Unit) {
    Text(
        text = label,
        style = ElementTheme.typography.fontBodyMdRegular,
        color = ElementTheme.colors.textPrimary,
        modifier = Modifier
            .clip(RoundedCornerShape(18.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 10.dp),
    )
}

private fun Context.temaSendText(text: String, toThisApp: Boolean) {
    val send = Intent(Intent.ACTION_SEND).apply {
        type = "text/plain"
        putExtra(Intent.EXTRA_TEXT, text)
        if (toThisApp) setPackage(packageName)
    }
    val intent = if (toThisApp) send else Intent.createChooser(send, null)
    runCatching { startActivity(intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
}

/** Above the selection, centered on it and kept inside the window; below it when there is no room above. */
private class TemaToolbarPosition(private val rect: Rect, private val gap: Int) : PopupPositionProvider {
    override fun calculatePosition(
        anchorBounds: IntRect,
        windowSize: IntSize,
        layoutDirection: LayoutDirection,
        popupContentSize: IntSize,
    ): IntOffset {
        val x = (rect.center.x - popupContentSize.width / 2f).toInt().coerceIn(0, (windowSize.width - popupContentSize.width).coerceAtLeast(0))
        val above = rect.top.toInt() - popupContentSize.height - gap
        val y = if (above >= 0) above else rect.bottom.toInt() + gap * 4
        return IntOffset(x, y)
    }
}
