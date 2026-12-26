package com.ineedmypills.zenith.domain.usecase.bookmark

import com.ineedmypills.zenith.domain.model.Anime
import com.ineedmypills.zenith.domain.model.BookmarkImportRecord
import com.ineedmypills.zenith.domain.model.BookmarkImportReport
import com.ineedmypills.zenith.domain.model.toBookmarkStatusKey
import com.ineedmypills.zenith.domain.repository.AnimeRepository
import com.ineedmypills.zenith.domain.repository.AppDispatchers
import com.ineedmypills.zenith.domain.repository.BookmarkRepository
import com.ineedmypills.zenith.domain.repository.ProviderRegistry
import com.ineedmypills.zenith.provider.ImportBatch
import com.ineedmypills.zenith.provider.RawImportEntry
import com.ineedmypills.zenith.provider.model.ProviderResult
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import me.tatarka.inject.annotations.Inject

@Inject
public open class ImportBookmarksUseCase(
    private val providerRegistry: ProviderRegistry,
    private val animeRepository: AnimeRepository,
    private val bookmarkRepository: BookmarkRepository,
    private val appDispatchers: AppDispatchers,
) {
    private val ranker: BookmarkCandidateRanker = BookmarkCandidateRanker()

    public companion object {
        private const val MAX_CONCURRENT_SEARCHES = 4
        private const val SAVE_ERROR_MESSAGE = "Ошибка сохранения закладки"
        private val LEADING_PREFIX_REGEX =
            Regex("""^(?:Моя|Мой|Моё|Этот|Эта|Это|О\s+моём|О\s+моей|В\s+поисках|История\s+о)\s+""", RegexOption.IGNORE_CASE)
    }

    private class ImportSession(
        val initialBookmarkIds: Set<Int>,
        val initialOriginalNames: Set<String>,
        val initialRussianNames: Set<String>,
        val sessionImportedIds: MutableSet<Int> = mutableSetOf(),
        val stateMutex: Mutex = Mutex(),
        val searchSemaphore: Semaphore = Semaphore(permits = MAX_CONCURRENT_SEARCHES),
        var completedCounter: Int = 0,
    )

    public open suspend operator fun invoke(
        fileBytes: ByteArray,
        fileExtension: String,
        onProgress: suspend (current: Int, total: Int, name: String) -> Unit,
    ): Result<BookmarkImportReport> =
        withContext(appDispatchers.io) {
            try {
                val batch = parseImportBatch(fileBytes, fileExtension)
                val entries = batch.entries
                val total = entries.size
                if (total == 0) {
                    return@withContext Result.success(buildReport(batch.sourceName, emptyList()))
                }
                val session = loadInitialSession()
                val records =
                    entries
                        .mapIndexed { index, entry ->
                            async {
                                processEntry(
                                    index = index + 1,
                                    entry = entry,
                                    session = session,
                                    onProgressCompleted = { name ->
                                        val current = session.stateMutex.withLock { ++session.completedCounter }
                                        onProgress(current, total, name)
                                    },
                                )
                            }
                        }.awaitAll()
                Result.success(buildReport(batch.sourceName, records))
            } catch (ce: CancellationException) {
                throw ce
            } catch (ignored: Exception) {
                Result.failure(ignored)
            }
        }

    private suspend fun parseImportBatch(
        fileBytes: ByteArray,
        fileExtension: String,
    ): ImportBatch {
        val cleanExt = fileExtension.removePrefix(".").trim()
        val provider = providerRegistry.findImportProvider(cleanExt)
            ?: throw IllegalArgumentException("Не найден плагин импорта для формата .$cleanExt")
        return when (val parseResult = provider.parseBackup(fileBytes)) {
            is ProviderResult.Success -> parseResult.data
            is ProviderResult.Failure -> error(parseResult.message)
        }
    }

    private suspend fun loadInitialSession(): ImportSession {
        val initialBookmarks = bookmarkRepository.getBookmarks()
        return ImportSession(
            initialBookmarkIds = initialBookmarks.map { it.anime.id }.toSet(),
            initialOriginalNames = initialBookmarks.map { ranker.normalize(it.anime.name) }.toSet(),
            initialRussianNames = initialBookmarks.mapNotNull { it.anime.russian?.let(ranker::normalize) }.toSet(),
        )
    }

    private fun buildReport(
        sourceName: String,
        records: List<BookmarkImportRecord>,
    ): BookmarkImportReport =
        BookmarkImportReport(
            sourceName = sourceName,
            records = records,
            totalCount = records.size,
            successCount = records.count { it.resultStatus == BookmarkImportRecord.ImportStatus.SUCCESS },
            unmatchedCount = records.count { it.resultStatus == BookmarkImportRecord.ImportStatus.UNMATCHED },
            existsCount = records.count { it.resultStatus == BookmarkImportRecord.ImportStatus.ALREADY_EXISTS },
            errorCount = records.count { it.resultStatus == BookmarkImportRecord.ImportStatus.ERROR },
        )

    private suspend fun processEntry(
        index: Int,
        entry: RawImportEntry,
        session: ImportSession,
        onProgressCompleted: suspend (name: String) -> Unit,
    ): BookmarkImportRecord {
        val earlyRecord = checkPreconditions(index, entry, session)
        if (earlyRecord != null) {
            onProgressCompleted(entry.title)
            return earlyRecord
        }

        val targetNames =
            buildList {
                if (entry.title.isNotBlank()) add(entry.title)
                entry.originalTitle?.takeIf { it.isNotBlank() }?.let { add(it) }
            }.distinct()
        val targetSeason = targetNames.firstNotNullOfOrNull { ranker.extractSeasonNumber(it) }
        val normTargetNames = targetNames.map { ranker.normalize(it) }.filter { it.isNotEmpty() }
        val candidates =
            searchCandidates(entry.originalTitle.orEmpty(), entry.title, session.searchSemaphore, normTargetNames)

        val resultRecord = commitBestCandidate(index, entry, candidates, targetNames, targetSeason, session)
        onProgressCompleted(entry.title)
        return resultRecord
    }

    private fun checkPreconditions(
        index: Int,
        entry: RawImportEntry,
        session: ImportSession,
    ): BookmarkImportRecord? {
        if (entry.title.isBlank() && entry.originalTitle.isNullOrBlank()) {
            return buildRecord(
                index = index,
                entry = entry,
                status = BookmarkImportRecord.ImportStatus.ERROR,
                errorReason = "Пустое название тайтла",
            )
        }
        val normTitle = ranker.normalize(entry.title)
        val normOrig = entry.originalTitle?.let(ranker::normalize).orEmpty()
        val alreadyExists =
            (normOrig.isNotEmpty() && session.initialOriginalNames.contains(normOrig)) ||
                (normTitle.isNotEmpty() && session.initialRussianNames.contains(normTitle))
        return if (alreadyExists) {
            buildRecord(index, entry, BookmarkImportRecord.ImportStatus.ALREADY_EXISTS)
        } else {
            null
        }
    }

    private suspend fun commitBestCandidate(
        index: Int,
        entry: RawImportEntry,
        candidates: List<Anime>,
        targetNames: List<String>,
        targetSeason: Int?,
        session: ImportSession,
    ): BookmarkImportRecord =
        session.stateMutex.withLock {
            val matchedAnime =
                ranker.pickBestCandidate(candidates, targetNames, targetSeason, session.sessionImportedIds)
            when {
                matchedAnime == null ->
                    buildRecord(index, entry, BookmarkImportRecord.ImportStatus.UNMATCHED)

                session.initialBookmarkIds.contains(matchedAnime.id) ->
                    buildRecord(index, entry, BookmarkImportRecord.ImportStatus.ALREADY_EXISTS, matchedAnime = matchedAnime)

                else -> {
                    session.sessionImportedIds.add(matchedAnime.id)
                    saveMatchedBookmark(index, entry, matchedAnime)
                }
            }
        }

    private suspend fun saveMatchedBookmark(
        index: Int,
        entry: RawImportEntry,
        matchedAnime: Anime,
    ): BookmarkImportRecord =
        try {
            bookmarkRepository.updateBookmark(matchedAnime, entry.targetStatus.toBookmarkStatusKey())
            buildRecord(index, entry, BookmarkImportRecord.ImportStatus.SUCCESS, matchedAnime = matchedAnime)
        } catch (e: CancellationException) {
            throw e
        } catch (e: IllegalStateException) {
            buildRecord(
                index, entry, BookmarkImportRecord.ImportStatus.ERROR,
                errorReason =
                e.message ?: SAVE_ERROR_MESSAGE
            )
        } catch (e: IllegalArgumentException) {
            buildRecord(
                index, entry, BookmarkImportRecord.ImportStatus.ERROR,
                errorReason =
                e.message ?: SAVE_ERROR_MESSAGE
            )
        }

    private fun buildRecord(
        index: Int,
        entry: RawImportEntry,
        status: BookmarkImportRecord.ImportStatus,
        matchedAnime: Anime? = null,
        errorReason: String? = null,
    ): BookmarkImportRecord =
        BookmarkImportRecord(
            index = index,
            title = entry.title,
            originalTitle = entry.originalTitle,
            targetStatus = entry.targetStatus,
            resultStatus = status,
            matchedAnime = matchedAnime,
            errorReason = errorReason,
        )

    private suspend fun searchCandidates(
        originalName: String,
        russianName: String,
        semaphore: Semaphore,
        normTargetNames: List<String>,
    ): List<Anime> {
        val queries = buildSearchQueries(originalName, russianName)
        val allCandidates = mutableListOf<Anime>()
        val seenIds = mutableSetOf<Int>()

        for (query in queries) {
            val results =
                semaphore.withPermit {
                    try {
                        animeRepository.searchAnimes(query, limit = 10)
                    } catch (ce: CancellationException) {
                        throw ce
                    } catch (_: Exception) {
                        emptyList()
                    }
                }
            for (candidate in results) {
                if (seenIds.add(candidate.id)) {
                    allCandidates.add(candidate)
                }
            }
            if (hasExactCandidateMatch(allCandidates, normTargetNames)) {
                break
            }
        }
        return allCandidates
    }

    private fun buildSearchQueries(
        originalName: String,
        russianName: String,
    ): List<String> =
        buildList {
            if (russianName.isNotBlank()) {
                add(russianName)
                val stripped = LEADING_PREFIX_REGEX.replace(russianName, "").trim()
                if (stripped.length >= 4 && stripped != russianName) {
                    add(stripped)
                }
            }
            if (originalName.isNotBlank()) {
                add(originalName)
            }
        }.distinct()

    private fun hasExactCandidateMatch(
        candidates: List<Anime>,
        normTargetNames: List<String>,
    ): Boolean =
        candidates.any { cand ->
            val candOrig = ranker.normalize(cand.name)
            val candRus = cand.russian?.let(ranker::normalize).orEmpty()
            normTargetNames.any { it.isNotEmpty() && (it == candOrig || it == candRus) }
        }
}
