package com.ineedmypills.zenith.data.repository.hls

import io.ktor.http.HttpStatusCode
import okio.FileSystem
import okio.Path
import okio.buffer

private val VALID_MP4_BOX_TYPES = setOf("styp", "moof", "ftyp", "free", "skip", "sidx")

internal fun resolveSegmentFileName(segment: HlsMediaSegment): String {
    val path = segment.uri.substringBefore('?').substringBefore('#')
    val ext =
        when {
            path.endsWith(".m4s", ignoreCase = true) -> ".m4s"
            path.endsWith(".mp4", ignoreCase = true) -> ".mp4"
            path.endsWith(".aac", ignoreCase = true) -> ".aac"
            else -> ".ts"
        }
    return "seg_${segment.index}$ext"
}

internal fun sliceByteRange(
    rawBytes: ByteArray,
    byteRange: HlsByteRange?,
    status: HttpStatusCode,
): ByteArray {
    if (byteRange == null || status != HttpStatusCode.OK) return rawBytes
    val start = byteRange.offset.toInt()
    val end = (byteRange.offset + byteRange.length).toInt()
    return if (start in 0..rawBytes.size && end in start..rawBytes.size) {
        rawBytes.copyOfRange(start, end)
    } else {
        rawBytes
    }
}

internal fun writeBytesAtomically(
    tempFile: Path,
    destFile: Path,
    bytes: ByteArray,
) {
    FileSystem.SYSTEM
        .sink(tempFile)
        .buffer()
        .use { it.write(bytes) }
    FileSystem.SYSTEM.delete(destFile, mustExist = false)
    FileSystem.SYSTEM.atomicMove(tempFile, destFile)
}

internal fun writeTextAtomically(
    tempFile: Path,
    destFile: Path,
    text: String,
) {
    FileSystem.SYSTEM
        .sink(tempFile)
        .buffer()
        .use { it.writeUtf8(text) }
    FileSystem.SYSTEM.delete(destFile, mustExist = false)
    FileSystem.SYSTEM.atomicMove(tempFile, destFile)
}

internal fun isValidHlsSegment(
    segFile: Path,
    expectedByteRange: HlsByteRange?,
    isEncrypted: Boolean,
): Boolean {
    val size = FileSystem.SYSTEM.metadataOrNull(segFile)?.size ?: 0L
    if (size <= 0L) return false
    if (expectedByteRange != null) return size == expectedByteRange.length
    if (isEncrypted) return size % 16L == 0L

    val fileName = segFile.name.lowercase()
    return when {
        fileName.endsWith(".ts") -> isValidTsSegment(segFile, size)
        fileName.endsWith(".m4s") || fileName.endsWith(".mp4") -> isValidMp4Segment(segFile, size)
        else -> true
    }
}

private fun isValidTsSegment(
    segFile: Path,
    size: Long,
): Boolean {
    if (size < 188L) return false
    return runCatching {
        FileSystem.SYSTEM.source(segFile).buffer().use { source ->
            val firstByte = source.readByte()
            when (firstByte) {
                0x47.toByte() -> true
                'I'.code.toByte() -> source.readByte() == 'D'.code.toByte() && source.readByte() == '3'.code.toByte()
                else -> false
            }
        }
    }.getOrDefault(false)
}

private fun isValidMp4Segment(
    segFile: Path,
    size: Long,
): Boolean {
    if (size < 8L) return false
    return runCatching {
        FileSystem.SYSTEM.source(segFile).buffer().use { source ->
            if (source.exhausted()) return false
            val boxSize = source.readInt()
            if (boxSize < 8) return false
            source.readUtf8(4) in VALID_MP4_BOX_TYPES
        }
    }.getOrDefault(false)
}
