package com.ineedmypills.zenith.data.diagnostics

import com.ineedmypills.zenith.data.network.NetworkErrorExplainer
import com.ineedmypills.zenith.di.AppScope
import com.ineedmypills.zenith.domain.model.DiagnosticCategory
import com.ineedmypills.zenith.domain.model.DiagnosticItemResult
import com.ineedmypills.zenith.domain.model.PlaybackStatus
import com.ineedmypills.zenith.domain.repository.SubtitleRepository
import io.ktor.client.plugins.ResponseException
import kotlinx.coroutines.CancellationException
import kotlinx.serialization.SerializationException
import me.tatarka.inject.annotations.Inject
import okio.IOException
import kotlin.time.Clock

@AppScope
@Inject
public open class DiagnosticSubtitlesProber(private val subtitleRepository: SubtitleRepository? = null,) {
    public suspend fun probeSubtitles(
        titleEn: String,
        titleRu: String?,
        results: MutableList<DiagnosticItemResult>,
    ) {
        val repo = subtitleRepository
        if (repo == null) {
            results.add(missingRepoResult())
            return
        }
        val start = Clock.System.now().toEpochMilliseconds()
        val result =
            try {
                executeSubtitleSearch(repo, titleEn, titleRu, start)
            } catch (e: CancellationException) {
                throw e
            } catch (e: IOException) {
                subtitleErrorResult(start, e)
            } catch (e: ResponseException) {
                subtitleErrorResult(start, e)
            } catch (e: SerializationException) {
                subtitleErrorResult(start, e)
            } catch (e: IllegalStateException) {
                subtitleErrorResult(start, e)
            } catch (e: IllegalArgumentException) {
                subtitleErrorResult(start, e)
            }
        results.add(result)
    }

    private suspend fun executeSubtitleSearch(
        repo: SubtitleRepository,
        titleEn: String,
        titleRu: String?,
        start: Long,
    ): DiagnosticItemResult {
        val query = titleEn.ifBlank { titleRu.orEmpty() }
        val subs = repo.searchSubtitles(query = query, languages = "ru,en", episodeNumber = 1)
        val latency = Clock.System.now().toEpochMilliseconds() - start
        val ruCount = subs.count { it.language.startsWith("ru", ignoreCase = true) }
        val enCount = subs.count { it.language.startsWith("en", ignoreCase = true) }
        val details =
            if (subs.isNotEmpty()) {
                "Найдено субтитров: ${subs.size} (RU: $ruCount, EN: $enCount)"
            } else {
                "Провайдер субтитров не настроен или субтитры не найдены"
            }
        return DiagnosticItemResult(
            id = "subtitles_api",
            name = "External Subtitles",
            category = DiagnosticCategory.SUBTITLES,
            playbackStatus = PlaybackStatus.PLAYING,
            latencyMs = latency,
            endpointOrUrl = "subtitles/provider",
            details = details,
        )
    }

    private fun missingRepoResult(): DiagnosticItemResult =
        DiagnosticItemResult(
            id = "subtitles_api",
            name = "Внешние субтитры",
            category = DiagnosticCategory.SUBTITLES,
            playbackStatus = PlaybackStatus.FAILED_NOT_FOUND,
            latencyMs = 0L,
            endpointOrUrl = "subtitles/provider",
            details = "Репозиторий субтитров не подключен",
        )

    private fun subtitleErrorResult(
        start: Long,
        error: Throwable,
    ): DiagnosticItemResult =
        DiagnosticItemResult(
            id = "subtitles_api",
            name = "External Subtitles",
            category = DiagnosticCategory.SUBTITLES,
            playbackStatus = PlaybackStatus.FAILED_HTTP_ERROR,
            latencyMs = Clock.System.now().toEpochMilliseconds() - start,
            endpointOrUrl = "subtitles/provider",
            details = "Сбой поиска субтитров",
            errorExplanation = NetworkErrorExplainer.explain(error),
        )
}
