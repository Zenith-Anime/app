package com.ineedmypills.zenith.data.repository.hls

internal fun parseMediaPlaylistLines(
    lines: List<String>,
    baseUri: String,
): HlsMediaPlaylist {
    val builder = MediaPlaylistBuilder(baseUri)
    lines.forEach(builder::processLine)
    return builder.build()
}

private class MediaPlaylistBuilder(private val baseUri: String,) {
    private var targetDuration = 0
    private var mediaSequence = 0L
    private var hasEndList = false
    private var currentKey: HlsKey? = null
    private var currentMap: HlsInitSegment? = null
    private val keys = mutableListOf<HlsKey>()

    private var pendingDuration: Double? = null
    private var pendingTitle: String? = null
    private var pendingByteRange: HlsByteRange? = null
    private var pendingDiscontinuity = false

    private val segments = mutableListOf<HlsMediaSegment>()
    private val lastByteRangeEndByUri = mutableMapOf<String, Long>()
    private var segIndex = 0

    fun processLine(line: String) {
        when {
            line.startsWith("#EXT-X-TARGETDURATION:") ->
                targetDuration = line.removePrefix("#EXT-X-TARGETDURATION:").trim().toIntOrNull() ?: 0

            line.startsWith("#EXT-X-MEDIA-SEQUENCE:") ->
                mediaSequence = line.removePrefix("#EXT-X-MEDIA-SEQUENCE:").trim().toLongOrNull() ?: 0L

            line.startsWith("#EXT-X-KEY:") -> processKeyTag(line.removePrefix("#EXT-X-KEY:"))

            line.startsWith("#EXT-X-MAP:") -> processMapTag(line.removePrefix("#EXT-X-MAP:"))

            line.startsWith("#EXT-X-BYTERANGE:") -> {
                val rawRange = line.removePrefix("#EXT-X-BYTERANGE:").trim()
                pendingByteRange = parseByteRangeWithOptionalOffset(rawRange, -1L)
            }

            line.startsWith("#EXTINF:") -> processExtInfTag(line.removePrefix("#EXTINF:").trim())

            line == "#EXT-X-DISCONTINUITY" || line.startsWith("#EXT-X-DISCONTINUITY:") ->
                pendingDiscontinuity = true

            line.startsWith("#EXT-X-ENDLIST") -> hasEndList = true

            !line.startsWith("#") -> addSegment(line)
        }
    }

    private fun processKeyTag(rawAttrs: String) {
        val attrs = HlsPlaylistParser.parseAttributes(rawAttrs)
        val method = attrs["METHOD"] ?: "NONE"
        if (method.equals("NONE", ignoreCase = true)) {
            currentKey = null
            return
        }
        val key =
            HlsKey(
                method = method,
                uri = attrs["URI"]?.let { HlsPlaylistParser.resolveUri(baseUri, it) },
                iv = attrs["IV"],
                keyFormat = attrs["KEYFORMAT"],
                keyFormatVersions = attrs["KEYFORMATVERSIONS"],
            )
        currentKey = key
        keys.add(key)
    }

    private fun processMapTag(rawAttrs: String) {
        val attrs = HlsPlaylistParser.parseAttributes(rawAttrs)
        val rawUri = attrs["URI"] ?: return
        val mapUri = HlsPlaylistParser.resolveUri(baseUri, rawUri)
        val byteRange = attrs["BYTERANGE"]?.let { parseByteRangeWithOptionalOffset(it, 0L) }
        currentMap = HlsInitSegment(uri = mapUri, byteRange = byteRange)
    }

    private fun processExtInfTag(info: String) {
        val comma = info.indexOf(',')
        if (comma != -1) {
            pendingDuration = info.substring(0, comma).trim().toDoubleOrNull() ?: 0.0
            pendingTitle = info.substring(comma + 1).trim()
        } else {
            pendingDuration = info.toDoubleOrNull() ?: 0.0
            pendingTitle = null
        }
    }

    private fun addSegment(line: String) {
        val segUri = HlsPlaylistParser.resolveUri(baseUri, line)
        val byteRange = pendingByteRange?.let { br -> resolveSegmentByteRange(segUri, br) }
        segments.add(
            HlsMediaSegment(
                index = segIndex++,
                uri = segUri,
                duration = pendingDuration ?: 0.0,
                title = pendingTitle,
                byteRange = byteRange,
                key = currentKey,
                initSegment = currentMap,
                discontinuity = pendingDiscontinuity,
            ),
        )
        pendingDuration = null
        pendingTitle = null
        pendingByteRange = null
        pendingDiscontinuity = false
    }

    private fun resolveSegmentByteRange(
        segUri: String,
        br: HlsByteRange,
    ): HlsByteRange {
        val offset = if (br.offset >= 0L) br.offset else lastByteRangeEndByUri[segUri] ?: 0L
        lastByteRangeEndByUri[segUri] = offset + br.length
        return HlsByteRange(length = br.length, offset = offset)
    }

    fun build(): HlsMediaPlaylist =
        HlsMediaPlaylist(
            targetDuration = targetDuration,
            mediaSequence = mediaSequence,
            segments = segments,
            keys = keys,
            hasEndList = hasEndList,
        )
}

private fun parseByteRangeWithOptionalOffset(
    raw: String,
    defaultOffset: Long = -1L,
): HlsByteRange? {
    val clean = raw.trim().removeSurrounding("\"")
    val parts = clean.split('@')
    val length = parts[0].trim().toLongOrNull() ?: return null
    val offset = if (parts.size > 1) parts[1].trim().toLongOrNull() ?: defaultOffset else defaultOffset
    return HlsByteRange(length, offset)
}
