package com.ineedmypills.zenith.ui.file

import androidx.compose.runtime.Composable

public data class FilePickerResult(val bytes: ByteArray, val fileName: String, val extension: String,)

public data class MediaFileResult(val uriOrPath: String, val fileName: String,)

@Composable
public expect fun rememberFilePicker(
    mimeType: String = "*/*",
    title: String? = null,
    onFilePick: (FilePickerResult) -> Unit,
): () -> Unit

@Composable
public expect fun rememberMediaFilePicker(
    title: String? = null,
    onMediaPick: (MediaFileResult) -> Unit,
): () -> Unit
