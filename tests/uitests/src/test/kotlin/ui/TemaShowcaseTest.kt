/*
 * Copyright (c) 2026 TEMA.
 *
 * SPDX-License-Identifier: AGPL-3.0-only OR LicenseRef-Element-Commercial.
 * Please see LICENSE files in the repository root for full details.
 */

@file:Suppress("DEPRECATION")

package ui

import android.content.res.Configuration
import com.google.testing.junit.testparameterinjector.TestParameter
import com.google.testing.junit.testparameterinjector.TestParameterInjector
import com.google.testing.junit.testparameterinjector.TestParameterValuesProvider
import io.element.android.tests.screenshotutils.PaparazziPreviewRule
import io.element.android.tests.screenshotutils.PreviewScanner
import io.element.android.tests.screenshotutils.ScreenshotTest
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import sergio.sastre.composable.preview.scanner.android.AndroidPreviewInfo
import sergio.sastre.composable.preview.scanner.core.preview.ComposablePreview

/**
 * A small set of dark-theme screenshots of the main screens, in Russian, used to show the TEMA look.
 */
private val showcaseScanner = PreviewScanner(
    "io.element.android.features.home",
    "io.element.android.features.messages",
    "io.element.android.features.preferences",
    "io.element.android.features.roomdetails",
    "io.element.android.features.lockscreen",
)

private val showcaseMethods = mapOf(
    "HomeViewPreview" to 4,
    "MessagesViewPreview" to 3,
    "PreferencesRootViewDarkPreview" to 1,
    "RoomDetailsDarkPreview" to 1,
    "LockScreenSettingsViewPreview" to 1,
    "RoomPinGateViewPreview" to 1,
    "CallHistoryViewPreview" to 1,
    "TemaHighlightedRowsPreview" to 1,
    "TemaAttachmentMenuPreview" to 1,
    "ActionListViewContentPreview" to 3,
)

object TemaShowcasePreviewProvider : TestParameterValuesProvider() {
    override fun provideValues(context: Context): List<ComposablePreview<AndroidPreviewInfo>> =
        showcaseScanner.previews
            .map { it.value }
            .filter { it.methodName in showcaseMethods.keys }
            .filter { it.methodName.endsWith("DarkPreview") || it.previewInfo.uiMode and Configuration.UI_MODE_NIGHT_MASK == Configuration.UI_MODE_NIGHT_YES }
            .groupBy { it.methodName }
            .flatMap { (name, previews) -> previews.take(showcaseMethods.getValue(name)) }
}

@RunWith(TestParameterInjector::class)
class TemaShowcaseTest(
    @TestParameter(valuesProvider = TemaShowcasePreviewProvider::class)
    val preview: ComposablePreview<AndroidPreviewInfo>,
) {
    @get:Rule
    val paparazziRule = PaparazziPreviewRule.createFor(preview, locale = "ru")

    @Test
    fun snapshot() {
        ScreenshotTest.runTest(paparazzi = paparazziRule, preview = preview, localeStr = "ru")
    }
}
