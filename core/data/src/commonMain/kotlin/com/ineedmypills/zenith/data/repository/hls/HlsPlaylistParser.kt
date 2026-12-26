package com.ineedmypills.zenith.data.repository.hls

import io.ktor.http.Url

internal object HlsPlaylistParser {
    fun parse(
        manifestContent: String,
        baseUri: String,
    ): HlsPlaylist {
        val lines = manifestContent
            .lineSequence()
            .map { it.trim().removePrefix("\uFEFF") }
            .filter { it.isNotEmpty() }
            .toList()

        require(lines.isNotEmpty() && lines.any { it.startsWith("#EXTM3U") }) {
            "Invalid HLS manifest: missing #EXTM3U header in $baseUri"
        }

        val isMaster = lines.any { it.startsWith("#EXT-X-STREAM-INF:") }
        return if (isMaster) {
            parseMasterPlaylist(lines, baseUri)
        } else {
            parseMediaPlaylistLines(lines, baseUri)
        }
    }

    fun parseAttributes(raw: String): Map<String, String> {
        val result = mutableMapOf<String, String>()
        var i = 0
        val len = raw.length
        while (i < len) {
            i = skipSeparators(raw, i)
            if (i >= len) break
            val eq = raw.indexOf('=', i)
            if (eq == -1) break
            val key = raw.substring(i, eq).trim()
            i = skipWhitespace(raw, eq + 1)
            val (value, nextIndex) = readAttributeValue(raw, i)
            result[key] = value
            i = nextIndex
        }
        return result
    }

    private fun skipSeparators(
        raw: String,
        start: Int,
    ): Int {
        var i = start
        while (i < raw.length && (raw[i].isWhitespace() || raw[i] == ',')) {
            i++
        }
        return i
    }

    private fun skipWhitespace(
        raw: String,
        start: Int,
    ): Int {
        var i = start
        while (i < raw.length && raw[i].isWhitespace()) {
            i++
        }
        return i
    }

    private fun readAttributeValue(
        raw: String,
        start: Int,
    ): Pair<String, Int> {
        if (start >= raw.length) return "" to raw.length
        if (raw[start] == '"') return readQuotedValue(raw, start + 1)
        val comma = raw.indexOf(',', start)
        return if (comma != -1) {
            raw.substring(start, comma).trim() to (comma + 1)
        } else {
            raw.substring(start).trim() to raw.length
        }
    }

    private fun readQuotedValue(
        raw: String,
        start: Int,
    ): Pair<String, Int> {
        var i = start
        val sb = StringBuilder()
        while (i < raw.length) {
            val c = raw[i]
            if (c == '\\' && i + 1 < raw.length) {
                sb.append(raw[i + 1])
                i += 2
            } else if (c == '"') {
                return sb.toString() to (i + 1)
            } else {
                sb.append(c)
                i++
            }
        }
        return sb.toString() to i
    }

    fun selectBestVariant(
        master: HlsMasterPlaylist,
        preferredQuality: String? = null,
    ): HlsVariantStream? {
        if (master.variants.isEmpty()) return null
        if (!preferredQuality.isNullOrBlank()) {
            val cleanPref = preferredQuality.trim().lowercase()
            val prefHeight = cleanPref.removeSuffix("p").toIntOrNull()
            if (prefHeight != null) {
                val matching = master.variants.filter { it.resolution?.height == prefHeight }
                if (matching.isNotEmpty()) {
                    return matching.maxByOrNull { it.bandwidth }
                }
            }
            val exactResMatch = master.variants.filter { it.resolution?.toString()?.lowercase() == cleanPref }
            if (exactResMatch.isNotEmpty()) {
                return exactResMatch.maxByOrNull { it.bandwidth }
            }
        }
        return master.variants.maxByOrNull { it.bandwidth } ?: master.variants.firstOrNull()
    }

    fun resolveUri(
        baseUri: String,
        uri: String,
    ): String {
        val trimmed = uri.trim()
        if (trimmed.startsWith("http://") || trimmed.startsWith("https://")) {
            return trimmed
        }
        if (trimmed.startsWith("//")) {
            val scheme = if (baseUri.startsWith("http://")) "http:" else "https:"
            return "$scheme$trimmed"
        }
        return try {
            val base = Url(baseUri)
            if (trimmed.startsWith("/")) {
                val portPart = if (base.port != base.protocol.defaultPort) ":${base.port}" else ""
                "${base.protocol.name}://${base.host}$portPart$trimmed"
            } else {
                val parentPath = extractParentPath(baseUri.substringBefore('?'))
                val combined = if (parentPath.isNotEmpty()) "$parentPath/$trimmed" else "$baseUri/$trimmed"
                normalizeUrlPath(combined)
            }
        } catch (_: Exception) {
            trimmed
        }
    }

    private fun extractParentPath(baseWithoutQuery: String): String {
        val schemeSep = baseWithoutQuery.indexOf("://")
        if (schemeSep == -1) return baseWithoutQuery.substringBeforeLast('/', "")
        val hostEnd = baseWithoutQuery.indexOf('/', schemeSep + 3)
        if (hostEnd == -1) return baseWithoutQuery
        val lastSlash = baseWithoutQuery.lastIndexOf('/')
        return if (lastSlash > hostEnd) {
            baseWithoutQuery.substring(0, lastSlash)
        } else {
            baseWithoutQuery.substring(0, hostEnd)
        }
    }

    private fun parseMasterPlaylist(
        lines: List<String>,
        baseUri: String,
    ): HlsMasterPlaylist {
        val variants = mutableListOf<HlsVariantStream>()
        var pendingAttributes: Map<String, String>? = null

        for (line in lines) {
            if (line.startsWith("#EXT-X-STREAM-INF:")) {
                pendingAttributes = parseAttributes(line.removePrefix("#EXT-X-STREAM-INF:"))
            } else if (!line.startsWith("#")) {
                val attrs = pendingAttributes
                if (attrs != null) {
                    variants.add(buildVariantStream(attrs, resolveUri(baseUri, line)))
                    pendingAttributes = null
                }
            }
        }
        return HlsMasterPlaylist(variants)
    }

    private fun buildVariantStream(
        attrs: Map<String, String>,
        resolvedUri: String,
    ): HlsVariantStream =
        HlsVariantStream(
            uri = resolvedUri,
            bandwidth = attrs["BANDWIDTH"]?.toLongOrNull() ?: 0L,
            averageBandwidth = attrs["AVERAGE-BANDWIDTH"]?.toLongOrNull(),
            resolution = attrs["RESOLUTION"]?.let(::parseResolution),
            frameRate = attrs["FRAME-RATE"]?.toDoubleOrNull(),
            codecs = attrs["CODECS"],
            audio = attrs["AUDIO"],
            subtitles = attrs["SUBTITLES"],
            name = attrs["NAME"],
        )

    private fun parseResolution(raw: String): HlsResolution? {
        val parts = raw.split('x', 'X')
        if (parts.size != 2) return null
        val width = parts[0].trim().toIntOrNull() ?: return null
        val height = parts[1].trim().toIntOrNull() ?: return null
        return HlsResolution(width, height)
    }

    private fun normalizeUrlPath(url: String): String {
        val queryIndex = url.indexOf('?')
        val base = if (queryIndex != -1) url.substring(0, queryIndex) else url
        val query = if (queryIndex != -1) url.substring(queryIndex) else ""

        val schemeSep = base.indexOf("://")
        if (schemeSep == -1) return url
        val schemeAndHostEnd = base.indexOf('/', schemeSep + 3)
        if (schemeAndHostEnd == -1) return url

        val prefix = base.substring(0, schemeAndHostEnd)
        val normalizedPath = resolvePathSegments(base.substring(schemeAndHostEnd))
        return "$prefix$normalizedPath$query"
    }

    private fun resolvePathSegments(path: String): String {
        val resolvedSegments = mutableListOf<String>()
        for (seg in path.split('/')) {
            when (seg) {
                "", "." -> if (resolvedSegments.isEmpty() && seg.isEmpty()) resolvedSegments.add("")
                ".." -> if (resolvedSegments.size > 1) resolvedSegments.removeAt(resolvedSegments.lastIndex)
                else -> resolvedSegments.add(seg)
            }
        }
        return resolvedSegments.joinToString("/")
    }
}
