package com.ineedmypills.zenith.ui.clipboard

import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.platform.ClipEntry
import java.awt.datatransfer.StringSelection

@OptIn(ExperimentalComposeUiApi::class)
public actual fun createPlainTextClipEntry(text: String): ClipEntry = ClipEntry(StringSelection(text))
