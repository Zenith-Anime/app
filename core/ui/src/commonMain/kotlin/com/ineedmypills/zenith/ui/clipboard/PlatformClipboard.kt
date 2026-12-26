package com.ineedmypills.zenith.ui.clipboard

import androidx.compose.ui.platform.ClipEntry

public expect fun createPlainTextClipEntry(text: String): ClipEntry
