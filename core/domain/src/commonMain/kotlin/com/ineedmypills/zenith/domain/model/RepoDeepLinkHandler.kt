package com.ineedmypills.zenith.domain.model

public object RepoDeepLinkHandler {
    public sealed interface DeepLinkResult {
        public data class AddRepository(val url: String) : DeepLinkResult

        public data class OpenAnime(val animeId: Int, val episode: Int? = null,) : DeepLinkResult

        public data object Unknown : DeepLinkResult
    }

    public fun parse(uriString: String): DeepLinkResult {
        val trimmed = uriString.trim()
        if (!trimmed.startsWith("zenith://", ignoreCase = true)) {
            return DeepLinkResult.Unknown
        }

        val pathAndQuery = trimmed.substring("zenith://".length).split('?', limit = 2)
        val path = pathAndQuery.getOrNull(0)?.trim('/') ?: return DeepLinkResult.Unknown
        val queryString = pathAndQuery.getOrNull(1)

        return when {
            path.startsWith("anime/", ignoreCase = true) || path.equals("anime", ignoreCase = true) ->
                parseAnimeDeepLink(path, queryString)

            path.equals("repo/add", ignoreCase = true) ->
                parseAddRepoDeepLink(queryString)

            else -> DeepLinkResult.Unknown
        }
    }

    private fun parseAnimeDeepLink(
        path: String,
        queryString: String?,
    ): DeepLinkResult {
        val idStr = if (path.startsWith("anime/", ignoreCase = true)) {
            path.substring("anime/".length).trim()
        } else {
            findQueryParam(queryString, "id").orEmpty()
        }
        val animeId = idStr.toIntOrNull()?.takeIf { it > 0 } ?: return DeepLinkResult.Unknown
        val episode = findQueryParam(queryString, "episode")?.toIntOrNull()?.takeIf { it > 0 }
        return DeepLinkResult.OpenAnime(animeId, episode)
    }

    private fun parseAddRepoDeepLink(queryString: String?): DeepLinkResult {
        val targetUrl = queryString?.let(::extractRepoUrl) ?: return DeepLinkResult.Unknown
        val isHttp = targetUrl.startsWith("http://", ignoreCase = true) ||
            targetUrl.startsWith("https://", ignoreCase = true)
        return if (isHttp) DeepLinkResult.AddRepository(targetUrl) else DeepLinkResult.Unknown
    }

    private fun extractRepoUrl(queryString: String): String? {
        if (queryString.startsWith("url=", ignoreCase = true)) {
            return decodePercent(queryString.substring(4).trim())
        }
        return findQueryParam(queryString, "url")?.let(::decodePercent)
    }

    private fun findQueryParam(
        queryString: String?,
        key: String,
    ): String? =
        queryString
            ?.split('&')
            ?.firstNotNullOfOrNull { param ->
                val parts = param.split('=', limit = 2)
                if (parts.size == 2 && parts[0].trim().equals(key, ignoreCase = true)) {
                    parts[1].trim()
                } else {
                    null
                }
            }

    private fun decodePercent(input: String): String {
        val result = StringBuilder()
        val byteBuffer = mutableListOf<Byte>()
        var i = 0

        fun flushBytes() {
            if (byteBuffer.isNotEmpty()) {
                val bytes = ByteArray(byteBuffer.size) { byteBuffer[it] }
                result.append(bytes.decodeToString())
                byteBuffer.clear()
            }
        }

        while (i < input.length) {
            val c = input[i]
            if (c == '%' && i + 2 < input.length) {
                val hex = input.substring(i + 1, i + 3)
                val byteVal = hex.toIntOrNull(16)
                if (byteVal != null) {
                    byteBuffer.add(byteVal.toByte())
                    i += 3
                    continue
                }
            }
            flushBytes()
            if (c == '+') {
                result.append(' ')
            } else {
                result.append(c)
            }
            i++
        }
        flushBytes()
        return result.toString()
    }
}
