package com.ineedmypills.zenith.ui.file

import android.content.Intent
import android.net.Uri
import android.provider.OpenableColumns
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.LocalContext

@Composable
public actual fun rememberFilePicker(
    mimeType: String,
    title: String?,
    onFilePick: (FilePickerResult) -> Unit,
): () -> Unit {
    val context = LocalContext.current
    val launcher =
        rememberLauncherForActivityResult(
            contract = ActivityResultContracts.GetContent(),
        ) { uri: Uri? ->
            uri?.let { pickedUri ->
                val bytes =
                    context.contentResolver
                        .openInputStream(pickedUri)
                        ?.use { stream -> stream.readBytes() }
                val fileName =
                    context.contentResolver
                        .query(pickedUri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)
                        ?.use { cursor ->
                            if (cursor.moveToFirst()) {
                                cursor.getString(cursor.getColumnIndexOrThrow(OpenableColumns.DISPLAY_NAME))
                            } else {
                                null
                            }
                        } ?: pickedUri.lastPathSegment ?: "file"
                val extension = fileName.substringAfterLast('.', "").lowercase()
                if (bytes != null) {
                    onFilePick(FilePickerResult(bytes, fileName, extension))
                }
            }
        }
    return { launcher.launch(mimeType) }
}

@Composable
public actual fun rememberMediaFilePicker(
    title: String?,
    onMediaPick: (MediaFileResult) -> Unit,
): () -> Unit {
    val context = LocalContext.current
    val launcher =
        rememberLauncherForActivityResult(
            contract = ActivityResultContracts.OpenDocument(),
        ) { uri: Uri? ->
            uri?.let { pickedUri ->
                runCatching {
                    context.contentResolver.takePersistableUriPermission(
                        pickedUri,
                        Intent.FLAG_GRANT_READ_URI_PERMISSION,
                    )
                }.let { }
                val fileName =
                    context.contentResolver
                        .query(pickedUri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)
                        ?.use { cursor ->
                            if (cursor.moveToFirst()) {
                                cursor.getString(cursor.getColumnIndexOrThrow(OpenableColumns.DISPLAY_NAME))
                            } else {
                                null
                            }
                        } ?: pickedUri.lastPathSegment ?: "Media"
                onMediaPick(MediaFileResult(uriOrPath = pickedUri.toString(), fileName = fileName))
            }
        }
    return { launcher.launch(arrayOf("video/*", "audio/*")) }
}
