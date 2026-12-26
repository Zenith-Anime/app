package com.ineedmypills.zenith.data.torrent

import com.ineedmypills.zenith.domain.model.TorrentTitleParser
import com.ineedmypills.zenith.domain.model.TranslationType
import com.ineedmypills.zenith.domain.model.toDomainTag
import com.ineedmypills.zenith.domain.model.toSdkTag
import com.ineedmypills.zenith.provider.TorrentSourceProvider
import com.ineedmypills.zenith.provider.model.MediaRef
import com.ineedmypills.zenith.provider.model.ProviderResult
import com.ineedmypills.zenith.provider.model.ProviderTorrentSource
import com.ineedmypills.zenith.provider.model.ProviderTranslationType
import io.ktor.client.plugins.HttpRequestTimeoutException
import io.ktor.client.plugins.ResponseException
import kotlinx.coroutines.CancellationException
import kotlinx.serialization.Serializable
import kotlinx.serialization.SerializationException
import okio.IOException

@Serializable
public data class TorrentResult(
    val title: String,
    val infoHash: String? = null,
    val magnetUri: String? = null,
    val size: Long = 0,
    val seeders: Int = 0,
    val leechers: Int = 0,
    val quality: String = "1080p",
    val trackerName: String,
    val translationName: String = "",
    val translationType: TranslationType = TranslationType.VO,
    val tags: List<TorrentTitleParser.Tag> = emptyList(),
    val torrentBase64: String? = null,
)

public fun ProviderTorrentSource.toTorrentResult(): TorrentResult =
    TorrentResult(
        title = title,
        infoHash = infoHash,
        magnetUri = magnetUri,
        size = size,
        seeders = seeders,
        leechers = leechers,
        quality = quality,
        trackerName = trackerName,
        translationName = translationName,
        translationType = when (translationType) {
            ProviderTranslationType.DUB -> TranslationType.DUB
            ProviderTranslationType.VO -> TranslationType.VO
            ProviderTranslationType.SUB -> TranslationType.SUB
            ProviderTranslationType.ORIGINAL -> TranslationType.ORIGINAL
            ProviderTranslationType.UNKNOWN -> TranslationType.UNKNOWN
        },
        tags = tags.map { it.toDomainTag() },
        torrentBase64 = torrentBase64,
    )

public fun TorrentResult.toProviderTorrentSource(): ProviderTorrentSource =
    ProviderTorrentSource(
        title = title,
        infoHash = infoHash,
        magnetUri = magnetUri,
        size = size,
        seeders = seeders,
        leechers = leechers,
        quality = quality,
        trackerName = trackerName,
        translationName = translationName,
        translationType = when (translationType) {
            TranslationType.DUB -> ProviderTranslationType.DUB
            TranslationType.VO -> ProviderTranslationType.VO
            TranslationType.SUB -> ProviderTranslationType.SUB
            TranslationType.ORIGINAL -> ProviderTranslationType.ORIGINAL
            TranslationType.UNKNOWN -> ProviderTranslationType.UNKNOWN
        },
        tags = tags.map { it.toSdkTag() },
        torrentBase64 = torrentBase64,
    )

public interface TorrentTracker : TorrentSourceProvider {
    public val name: String

    public suspend fun search(
        query: String,
        russianName: String? = null,
    ): List<TorrentResult>

    override suspend fun search(mediaRef: MediaRef): ProviderResult<List<ProviderTorrentSource>> =
        try {
            ProviderResult.Success(
                search(mediaRef.title, mediaRef.alternateTitles.firstOrNull()).map {
                it.toProviderTorrentSource()
            }
            )
        } catch (e: CancellationException) {
            throw e
        } catch (e: HttpRequestTimeoutException) {
            ProviderResult.Failure(e.message ?: "Search failed", e)
        } catch (e: IOException) {
            ProviderResult.Failure(e.message ?: "Search failed", e)
        } catch (e: ResponseException) {
            ProviderResult.Failure(e.message ?: "Search failed", e)
        } catch (e: SerializationException) {
            ProviderResult.Failure(e.message ?: "Search failed", e)
        } catch (e: IllegalStateException) {
            ProviderResult.Failure(e.message ?: "Search failed", e)
        } catch (e: AuthExpiredException) {
            ProviderResult.Failure(e.message ?: "Search failed", e)
        }
}

public class AuthExpiredException(trackerName: String,) : Exception("Authentication expired for $trackerName")
