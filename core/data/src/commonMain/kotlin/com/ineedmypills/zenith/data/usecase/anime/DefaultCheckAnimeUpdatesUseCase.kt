package com.ineedmypills.zenith.data.usecase.anime

import co.touchlab.kermit.Logger
import com.ineedmypills.zenith.data.local.BookmarkEntity
import com.ineedmypills.zenith.data.local.dao.ZenithBookmarkDao
import com.ineedmypills.zenith.data.local.dao.ZenithSettingsDao
import com.ineedmypills.zenith.data.notification.AppNotificationManager
import com.ineedmypills.zenith.di.AppScope
import com.ineedmypills.zenith.domain.model.Anime
import com.ineedmypills.zenith.domain.model.AnimeUpdateEvent
import com.ineedmypills.zenith.domain.model.BookmarkStatus
import com.ineedmypills.zenith.domain.model.VideoSource
import com.ineedmypills.zenith.domain.repository.AnimeRepository
import com.ineedmypills.zenith.domain.repository.AppDispatchers
import com.ineedmypills.zenith.domain.repository.AuthRepository
import com.ineedmypills.zenith.domain.repository.NotificationSettingsRepository
import com.ineedmypills.zenith.domain.repository.PlayerSettingsRepository
import com.ineedmypills.zenith.domain.usecase.anime.CheckAnimeUpdatesUseCase
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import me.tatarka.inject.annotations.Inject
import kotlin.time.Duration.Companion.milliseconds

@Inject
public data class UpdateCheckRepositories(
    val authRepository: AuthRepository,
    val playerSettingsRepository: PlayerSettingsRepository,
    val animeRepository: AnimeRepository,
    val notificationSettingsRepository: NotificationSettingsRepository,
)

@AppScope
public class DefaultCheckAnimeUpdatesUseCase
    @Inject
    constructor(
        private val bookmarkDao: ZenithBookmarkDao,
        private val settingsDao: ZenithSettingsDao,
        private val repositories: UpdateCheckRepositories,
        private val updateNotificationManager: AppNotificationManager,
        private val appDispatchers: AppDispatchers,
        private val json: Json,
    ) : CheckAnimeUpdatesUseCase {
        private val logger = Logger.withTag("CheckAnimeUpdates")

        override suspend operator fun invoke(): List<AnimeUpdateEvent> =
            withContext(appDispatchers.io) {
                if (!repositories.notificationSettingsRepository.notificationsEnabled.value) {
                    logger.d { "Notifications are globally disabled in settings. Skipping check." }
                    return@withContext emptyList()
                }

                val bookmarkEntities =
                    try {
                        bookmarkDao.getAllBookmarks().first()
                    } catch (ce: CancellationException) {
                        throw ce
                    } catch (_: Exception) {
                        emptyList()
                    }
                if (bookmarkEntities.isEmpty()) {
                    logger.d { "No bookmarks found to check." }
                    return@withContext emptyList()
                }

                val events = mutableListOf<AnimeUpdateEvent>()

                if (repositories.notificationSettingsRepository.notifyNewEpisodes.value) {
                    val episodeEvents = checkNewEpisodes(bookmarkEntities)
                    events.addAll(episodeEvents)
                }

                if (repositories.notificationSettingsRepository.notifyNewSeasons.value) {
                    val seasonEvents = checkNewSeasons(bookmarkEntities)
                    events.addAll(seasonEvents)
                }

                logger.i { "Update check completed. Generated ${events.size} events." }
                events
            }

        private suspend fun checkNewEpisodes(
            bookmarkEntities: List<BookmarkEntity>,
        ): List<AnimeUpdateEvent.NewEpisode> {
            val candidates =
                bookmarkEntities.filter { entity ->
                    val status = entity.status.lowercase()
                    status == BookmarkStatus.WATCHING.key || status == BookmarkStatus.PLANNED.key
                }
            return candidates.mapNotNull { checkAnimeNewEpisode(it) }
        }

        private suspend fun checkAnimeNewEpisode(entity: BookmarkEntity): AnimeUpdateEvent.NewEpisode? {
            val animeId = entity.mediaId.toIntOrNull() ?: return null
            val cachedAnime = runCatching { json.decodeFromString<Anime>(entity.animeJson) }.getOrNull() ?: return null
            delay(200.milliseconds)

            val details =
                try {
                    repositories.animeRepository.getAnimeDetails(animeId)
                } catch (ce: CancellationException) {
                    throw ce
                } catch (_: Exception) {
                    null
                } ?: cachedAnime
            if (!details.status.equals("ongoing", ignoreCase = true)) return null
            val currentAired = details.episodesAired ?: details.episodes
            if (currentAired <= 0 || currentAired <= settingsDao.getInt(KEY_NOTIF_EPISODE_PREFIX + animeId, 0)) {
                return null
            }
            return notifyNewEpisodeIfAvailable(animeId, details, currentAired)
        }

        private suspend fun notifyNewEpisodeIfAvailable(
            animeId: Int,
            details: Anime,
            currentAired: Int,
        ): AnimeUpdateEvent.NewEpisode? {
            val preferredVo = repositories.authRepository.getLastVoiceover(animeId)
            val sources =
                try {
                    repositories.animeRepository.getSources(animeId, details.name, details.russian)
                } catch (ce: CancellationException) {
                    throw ce
                } catch (_: Exception) {
                    null
                }?.sources
                    .orEmpty()
            val matchingPlayer = findMatchingPlayer(sources, preferredVo, currentAired)
            if (matchingPlayer == null && sources.isNotEmpty()) return null

            val resolvedVoiceover =
                preferredVo?.ifBlank { null }
                    ?: matchingPlayer?.translationName?.ifBlank { null }
                    ?: matchingPlayer?.name?.ifBlank { null }
                    ?: "Оригинал / Озвучка"
            val lastWatched = repositories.playerSettingsRepository.getLastWatchedEpisode(animeId) ?: 0
            val event =
                AnimeUpdateEvent.NewEpisode(
                    anime = details,
                    episodeNumber = currentAired,
                    voiceover = resolvedVoiceover,
                    resumeEpisode = if (lastWatched > 0) lastWatched + 1 else 1,
                )
            updateNotificationManager.showNewEpisodeNotification(event)
            settingsDao.putInt(KEY_NOTIF_EPISODE_PREFIX + animeId, currentAired)
            return event
        }

        private fun findMatchingPlayer(
            sources: List<VideoSource>,
            preferredVo: String?,
            currentAired: Int,
        ): VideoSource? =
            if (!preferredVo.isNullOrBlank()) {
                sources.firstOrNull { src ->
                    val matchesVo =
                        src.translationName.contains(preferredVo, ignoreCase = true) ||
                            src.name.contains(preferredVo, ignoreCase = true)
                    matchesVo && src.episodes.any { it.number == currentAired }
                }
            } else {
                sources.firstOrNull { src -> src.episodes.any { it.number == currentAired } }
            }

        private suspend fun checkNewSeasons(
            bookmarkEntities: List<BookmarkEntity>,
        ): List<AnimeUpdateEvent.NewSeason> {
            val candidates = bookmarkEntities.filter {
                !it.status.equals(BookmarkStatus.DROPPED.key, ignoreCase = true)
            }
            val existingIds = bookmarkEntities.mapNotNull { it.mediaId.toIntOrNull() }.toSet()
            return candidates.flatMap { checkAnimeNewSeasons(it, existingIds) }
        }

        private suspend fun checkAnimeNewSeasons(
            entity: BookmarkEntity,
            existingIds: Set<Int>,
        ): List<AnimeUpdateEvent.NewSeason> {
            val animeId = entity.mediaId.toIntOrNull() ?: return emptyList()
            val parentAnime =
                runCatching { json.decodeFromString<Anime>(entity.animeJson) }.getOrNull() ?: return emptyList()
            delay(200.milliseconds)

            val sequels =
                try {
                    repositories.animeRepository.getRelatedAnimes(animeId)
                } catch (ce: CancellationException) {
                    throw ce
                } catch (_: Exception) {
                    emptyList()
                }.filter { rel ->
                        rel.relation.equals("sequel", ignoreCase = true) ||
                            rel.relationRussian.contains("Продолжение", ignoreCase = true)
                    }.mapNotNull { it.anime }
                    .filter { it.id > 0 && it.id !in existingIds }

            return sequels.mapNotNull { sequel -> notifySequelIfNew(parentAnime, sequel) }
        }

        private fun notifySequelIfNew(
            parentAnime: Anime,
            sequel: Anime,
        ): AnimeUpdateEvent.NewSeason? {
            val isAiring =
                sequel.status.equals("ongoing", ignoreCase = true) ||
                    sequel.status.equals("released", ignoreCase = true)
            val key = "${KEY_NOTIF_SEASON_PREFIX}${sequel.id}_${if (isAiring) "airing" else "anons"}"
            if (settingsDao.getBoolean(key, false)) return null
            val event = AnimeUpdateEvent.NewSeason(parentAnime, sequel, isAiring = isAiring)
            updateNotificationManager.showNewSeasonNotification(event)
            settingsDao.putBoolean(key, true)
            return event
        }

        public companion object {
            public const val KEY_NOTIF_EPISODE_PREFIX: String = "notif_last_ep_"
            public const val KEY_NOTIF_SEASON_PREFIX: String = "notif_seq_"
        }
    }
