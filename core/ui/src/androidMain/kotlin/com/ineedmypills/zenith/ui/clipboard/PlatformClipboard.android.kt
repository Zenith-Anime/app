package com.ineedmypills.zenith.ui.clipboard

import android.content.ClipData
import androidx.compose.ui.platform.ClipEntry

public actual fun createPlainTextClipEntry(text: String): ClipEntry = ClipEntry(ClipData.newPlainText("", text))
