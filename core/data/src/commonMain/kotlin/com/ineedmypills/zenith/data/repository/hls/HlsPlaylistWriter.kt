package com.ineedmypills.zenith.data.repository.hls

internal object HlsPlaylistWriter {
    fun generateLocalMediaPlaylist(
        mediaPlaylist: HlsMediaPlaylist,
        keyFileMap: Map<String, String> = emptyMap(),
        initFileMap: Map<String, String> = emptyMap(),
        segmentFileNames: List<String> = emptyList(),
    ): String {
        val lines = mutableListOf<String>()
        appendHeader(lines, mediaPlaylist)

        var currentActiveKey: HlsKey? = null
        var currentActiveMap: HlsInitSegment? = null

        for (seg in mediaPlaylist.segments) {
            if (seg.key != currentActiveKey) {
                formatKeyLine(seg.key, currentActiveKey, keyFileMap)?.let(lines::add)
                currentActiveKey = seg.key
            }
            if (seg.initSegment != currentActiveMap) {
                seg.initSegment?.let { lines.add(formatMapLine(it, initFileMap)) }
                currentActiveMap = seg.initSegment
            }
            appendSegmentLines(lines, seg, segmentFileNames)
        }

        // Offline downloaded playback must always terminate with ENDLIST to prevent live-stream stalling
        lines.add("#EXT-X-ENDLIST")
        return lines.joinToString("\n")
    }

    private fun appendHeader(
        lines: MutableList<String>,
        mediaPlaylist: HlsMediaPlaylist,
    ) {
        lines.add("#EXTM3U")
        val version = if (mediaPlaylist.segments.any { it.byteRange != null || it.initSegment != null }) 4 else 3
        lines.add("#EXT-X-VERSION:$version")
        if (mediaPlaylist.targetDuration > 0) {
            lines.add("#EXT-X-TARGETDURATION:${mediaPlaylist.targetDuration}")
        }
        lines.add("#EXT-X-MEDIA-SEQUENCE:${mediaPlaylist.mediaSequence}")
    }

    private fun formatKeyLine(
        segKey: HlsKey?,
        currentActiveKey: HlsKey?,
        keyFileMap: Map<String, String>,
    ): String? {
        if (segKey?.uri != null) {
            val localKeyName = keyFileMap[segKey.uri] ?: segKey.uri
            val ivPart = segKey.iv
                ?.takeIf { it.isNotBlank() }
                ?.let { ",IV=$it" }
                .orEmpty()
            val formatPart = segKey.keyFormat
                ?.takeIf { it.isNotBlank() }
                ?.let { ",KEYFORMAT=\"$it\"" }
                .orEmpty()
            val versionsPart = segKey.keyFormatVersions
                ?.takeIf { it.isNotBlank() }
                ?.let { ",KEYFORMATVERSIONS=\"$it\"" }
                .orEmpty()
            return "#EXT-X-KEY:METHOD=${segKey.method},URI=\"$localKeyName\"$ivPart$formatPart$versionsPart"
        }
        return currentActiveKey?.let { "#EXT-X-KEY:METHOD=NONE" }
    }

    private fun formatMapLine(
        segMap: HlsInitSegment,
        initFileMap: Map<String, String>,
    ): String {
        val mapKey = "${segMap.uri}|${segMap.byteRange?.offset?.toString().orEmpty()}|${segMap.byteRange?.length?.toString().orEmpty()}"
        val localMapName = initFileMap[mapKey] ?: initFileMap[segMap.uri] ?: segMap.uri
        return "#EXT-X-MAP:URI=\"$localMapName\""
    }

    private fun appendSegmentLines(
        lines: MutableList<String>,
        seg: HlsMediaSegment,
        segmentFileNames: List<String>,
    ) {
        if (seg.discontinuity) {
            lines.add("#EXT-X-DISCONTINUITY")
        }
        val titleSuffix = if (!seg.title.isNullOrBlank()) ",${seg.title}" else ","
        lines.add("#EXTINF:${seg.duration}$titleSuffix")
        lines.add(segmentFileNames.getOrNull(seg.index) ?: "seg_${seg.index}.ts")
    }
}
