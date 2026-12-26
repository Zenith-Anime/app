package com.ineedmypills.zenith.desktop.test

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import coil3.compose.AsyncImage
import com.arkivanov.decompose.router.slot.ChildSlot
import com.arkivanov.decompose.value.MutableValue
import com.arkivanov.decompose.value.Value
import com.ineedmypills.zenith.domain.model.Anime
import com.ineedmypills.zenith.domain.model.BookmarkItem
import com.ineedmypills.zenith.domain.model.CanonicalAnimeFixtures
import com.ineedmypills.zenith.domain.model.DownloadItem
import com.ineedmypills.zenith.domain.model.EpisodeSource
import com.ineedmypills.zenith.domain.model.Genre
import com.ineedmypills.zenith.domain.model.GraphQLPoster
import com.ineedmypills.zenith.domain.model.SourceFetchResult
import com.ineedmypills.zenith.domain.model.Studio
import com.ineedmypills.zenith.domain.repository.DownloadRequest
import com.ineedmypills.zenith.feature.bookmarks.component.BookmarksComponent
import com.ineedmypills.zenith.feature.bookmarks.store.BookmarksStore
import com.ineedmypills.zenith.feature.bookmarks.ui.BookmarksScreen
import com.ineedmypills.zenith.feature.details.component.DetailsComponent
import com.ineedmypills.zenith.feature.details.store.DetailsStore
import com.ineedmypills.zenith.feature.details.ui.DetailsScreen
import com.ineedmypills.zenith.feature.home.component.HomeComponent
import com.ineedmypills.zenith.feature.home.store.HomeStore
import com.ineedmypills.zenith.feature.home.ui.HomeScreen
import com.ineedmypills.zenith.feature.onboarding.component.OnboardingComponent
import com.ineedmypills.zenith.feature.onboarding.store.OnboardingStore
import com.ineedmypills.zenith.feature.onboarding.ui.OnboardingContent
import com.ineedmypills.zenith.feature.player.model.AspectRatioMode
import com.ineedmypills.zenith.feature.player.store.PlayerStore
import com.ineedmypills.zenith.feature.player.ui.PlayerControlsOverlay
import com.ineedmypills.zenith.feature.player.ui.PlayerEpisodeSheet
import com.ineedmypills.zenith.feature.search.component.SearchComponent
import com.ineedmypills.zenith.feature.search.store.SearchStore
import com.ineedmypills.zenith.feature.search.ui.SearchScreen
import com.ineedmypills.zenith.feature.settings.component.SettingsComponent
import com.ineedmypills.zenith.feature.settings.ui.SettingsMainScreen
import kotlinx.collections.immutable.persistentListOf
import kotlinx.collections.immutable.persistentMapOf
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.emptyFlow

internal data class ScreenshotScreenSpec(val id: String, val content: @Composable () -> Unit)

internal object ScreenshotScreenFixtures {
    private const val FRIEREN_POSTER = "https://s4.anilist.co/file/anilistcdn/media/anime/cover/large/bx154587-qQTzQnEJJ3oB.jpg"
    private const val FRIEREN_EP4_FRAME = "https://img1.ak.crunchyroll.com/i/spire2-tmb/be41aa39b17e6af8505008be17704fc21695997457_full.jpg"
    private const val BOCCHI_POSTER = "https://s4.anilist.co/file/anilistcdn/media/anime/cover/large/bx130003-HTDmeL4RGeJ4.png"
    private const val DANDADAN_POSTER = "https://s4.anilist.co/file/anilistcdn/media/anime/cover/large/bx171018-60q1B6GK2Ghb.jpg"
    private const val APOTHECARY_POSTER = "https://s4.anilist.co/file/anilistcdn/media/anime/cover/large/bx161645-QLbzHXiYRgV2.jpg"
    private const val HORIMIYA_POSTER = "https://s4.anilist.co/file/anilistcdn/media/anime/cover/large/bx124080-3i22mRVPBS0T.jpg"
    private const val SOLO_POSTER = "https://s4.anilist.co/file/anilistcdn/media/anime/cover/large/bx151807-it355ZgzquUd.png"
    private const val CHAINSAW_POSTER = "https://s4.anilist.co/file/anilistcdn/media/anime/cover/large/bx127230-DdP4vAdssLoz.png"
    private const val VINLAND_POSTER = "https://s4.anilist.co/file/anilistcdn/media/anime/cover/large/bx101348-2fhDFPCuMNiz.jpg"
    private const val JJK_POSTER = "https://s4.anilist.co/file/anilistcdn/media/anime/cover/large/bx113415-LHBAeoZDIsnF.jpg"
    private const val VIOLET_POSTER = "https://s4.anilist.co/file/anilistcdn/media/anime/cover/large/bx21827-ubzq619ZA2E9.png"

    private fun fixtureAnime(
        id: Int,
        name: String,
        russian: String,
        score: String,
        episodes: Int,
        posterUrl: String,
    ): Anime =
        Anime(
            id = id,
            name = name,
            russian = russian,
            kind = "tv",
            score = score,
            status = "released",
            episodes = episodes,
            episodesAired = episodes,
            poster = GraphQLPoster(originalUrl = posterUrl, previewUrl = posterUrl),
        )

    private val REAL_CATALOG =
        listOf(
            fixtureAnime(52991, "Frieren: Beyond Journey's End", "Провожающая в последний путь Фрирен", "9.0", 28, FRIEREN_POSTER),
            fixtureAnime(47917, "Bocchi the Rock!", "Одинокий рокер!", "8.7", 12, BOCCHI_POSTER),
            fixtureAnime(57334, "DAN DA DAN", "Дандадан", "8.3", 12, DANDADAN_POSTER),
            fixtureAnime(54492, "The Apothecary Diaries", "Монолог фармацевта", "8.7", 24, APOTHECARY_POSTER),
            fixtureAnime(42897, "Horimiya", "Хоримия", "8.1", 13, HORIMIYA_POSTER),
            fixtureAnime(52299, "Solo Leveling", "Поднятие уровня в одиночку", "8.0", 12, SOLO_POSTER),
            fixtureAnime(44511, "Chainsaw Man", "Человек-бензопила", "8.3", 12, CHAINSAW_POSTER),
            fixtureAnime(37521, "Vinland Saga", "Сага о Винланде", "8.7", 24, VINLAND_POSTER),
            fixtureAnime(40748, "Jujutsu Kaisen", "Магическая битва", "8.4", 24, JJK_POSTER),
            fixtureAnime(33352, "Violet Evergarden", "Вайолет Эвергарден", "8.5", 13, VIOLET_POSTER),
        )

    private val SAMPLE_POSTERS =
        persistentMapOf(
            52991 to FRIEREN_POSTER,
            47917 to BOCCHI_POSTER,
            57334 to DANDADAN_POSTER,
            54492 to APOTHECARY_POSTER,
            42897 to HORIMIYA_POSTER,
            52299 to SOLO_POSTER,
            44511 to CHAINSAW_POSTER,
            37521 to VINLAND_POSTER,
            40748 to JJK_POSTER,
            33352 to VIOLET_POSTER,
        )

    fun preloadUrls(): List<String> =
        listOf(
            FRIEREN_POSTER,
            FRIEREN_EP4_FRAME,
            BOCCHI_POSTER,
            DANDADAN_POSTER,
            APOTHECARY_POSTER,
            HORIMIYA_POSTER,
            SOLO_POSTER,
            CHAINSAW_POSTER,
            VINLAND_POSTER,
            JJK_POSTER,
            VIOLET_POSTER,
        )

    internal fun frierenPosterUrl(): String = FRIEREN_POSTER

    internal fun frierenEp4FrameUrl(): String = FRIEREN_EP4_FRAME

    internal fun bocchiPosterUrl(): String = BOCCHI_POSTER

    fun buildAll(
        settingsComponent: SettingsComponent,
        localeCode: String = "ru",
        minified: Boolean = false,
    ): List<ScreenshotScreenSpec> {
        val isRu = localeCode == "ru"
        return listOf(
            homeSpec(isRu, minified),
            searchSpec(isRu, minified),
            bookmarksSpec(isRu, minified),
            detailsSpec(isRu, minified),
            ScreenshotScreenSpec("settings") {
                SettingsMainScreen(
                    component = settingsComponent,
                    onNavigateToBookmarkImport = {},
                    onNavigateToMemoryManagement = {},
                    onNavigateToProviderSettings = {},
                )
            },
            onboardingSpec(),
            playerControlsSpec(isRu, minified),
            playerEpisodesSpec(),
        )
    }

    private fun localizeAnime(
        anime: Anime,
        isRu: Boolean,
        minified: Boolean = false,
    ): Anime {
        if (!minified) {
            return if (isRu) anime else anime.copy(russian = null)
        }
        val (enTitle, ruTitle) =
            when (anime.id) {
                CanonicalAnimeFixtures.HORIMIYA.id -> "Neon Horizon" to "Неоновый горизонт"
                CanonicalAnimeFixtures.NEVERLAND.id -> "Crimson Signal" to "Алый сигнал"
                else -> "Starlight Echo" to "Звёздное эхо"
            }
        return anime.copy(
            name = enTitle,
            russian = if (isRu) ruTitle else null,
        )
    }

    private fun sampleList(
        isRu: Boolean,
        minified: Boolean = false,
    ) = persistentListOf(
        *REAL_CATALOG.map { localizeAnime(it, isRu, minified) }.toTypedArray(),
    )

    private fun seasonalList(
        isRu: Boolean,
        minified: Boolean = false,
    ) = persistentListOf(
        *REAL_CATALOG.reversed().map { localizeAnime(it, isRu, minified) }.toTypedArray(),
    )

    private fun homeSpec(
        isRu: Boolean,
        minified: Boolean = false,
    ): ScreenshotScreenSpec {
        if (minified) {
            return ScreenshotScreenSpec("home") { MinifiedHomeScreen(isRu = isRu) }
        }
        val heroFrieren = homeHeroAnime(isRu)
        val localizedList = sampleList(isRu, minified = false)
        val localizedSeasonal = seasonalList(isRu, minified = false)
        val state =
            HomeStore.State(
                heroAnime = heroFrieren,
                trendingAnime = localizedList,
                seasonalAnime = localizedSeasonal,
                resolvedPosters = SAMPLE_POSTERS,
                canLoadMore = false,
            )
        val component =
            object : HomeComponent {
                override val models: Value<HomeStore.State> = MutableValue(state)
                override val labels: Flow<HomeStore.Label> = emptyFlow()

                override fun onIntent(intent: HomeStore.Intent) = Unit

                override fun onSearchClick() = Unit

                override fun onOpenSettings() = Unit

                override fun onOpenDirectMedia(
                    urlOrPath: String,
                    title: String,
                ) = Unit

                override fun onAnimeClick(
                    anime: Anime,
                    transitionKey: String,
                ) = Unit
            }
        return ScreenshotScreenSpec("home") {
            HomeScreen(component = component, state = state, isLowPerf = true)
        }
    }

    private fun searchSpec(
        isRu: Boolean,
        minified: Boolean = false,
    ): ScreenshotScreenSpec {
        val state =
            SearchStore.State(
                searchResults = sampleList(isRu, minified),
                resolvedPosters = SAMPLE_POSTERS,
                query =
                    when {
                        minified -> "Echo"
                        isRu -> "Фрирен"
                        else -> "Frieren"
                    },
                hasSearched = true,
            )
        val component =
            object : SearchComponent {
                override val models: Value<SearchStore.State> = MutableValue(state)
                override val filtersSlot: Value<ChildSlot<*, SearchComponent.FiltersChild>> =
                    MutableValue(ChildSlot<Any, SearchComponent.FiltersChild>(null))

                override fun onIntent(intent: SearchStore.Intent) = Unit

                override fun onOpenFilters() = Unit

                override fun onDismissFilters() = Unit

                override fun onOpenSettings() = Unit

                override fun onAnimeClick(
                    anime: Anime,
                    transitionKey: String,
                ) = Unit
            }
        return ScreenshotScreenSpec("search") {
            SearchScreen(component = component, state = state, isLowPerf = true)
        }
    }

    private fun bookmarksSpec(
        isRu: Boolean,
        minified: Boolean = false,
    ): ScreenshotScreenSpec {
        val statuses =
            listOf(
                "watching",
                "watching",
                "completed",
                "completed",
                "planned",
                "planned",
                "watching",
                "completed",
                "watching",
                "completed",
            )
        val bookmarks =
            persistentListOf(
                *REAL_CATALOG
                    .take(statuses.size)
                    .mapIndexed { idx, anime ->
                        BookmarkItem(anime = localizeAnime(anime, isRu, minified), status = statuses[idx])
                    }.toTypedArray(),
            )
        val state =
            BookmarksStore.State(
                bookmarks = bookmarks,
                selectedStatus = "all",
                resolvedPosters = SAMPLE_POSTERS,
            )
        val component =
            object : BookmarksComponent {
                override val models: Value<BookmarksStore.State> = MutableValue(state)
                override val labels: Flow<BookmarksStore.Label> = emptyFlow()

                override fun onIntent(intent: BookmarksStore.Intent) = Unit

                override fun onNavigateToSettings() = Unit

                override fun onNavigateToSearch() = Unit

                override fun onAnimeClick(
                    anime: Anime,
                    transitionKey: String,
                ) = Unit
            }
        return ScreenshotScreenSpec("bookmarks") {
            BookmarksScreen(
                component = component,
                state = state,
                isLowPerf = true,
            )
        }
    }
}

private fun detailsSpec(
    isRu: Boolean,
    minified: Boolean = false,
): ScreenshotScreenSpec {
    if (minified) {
        return ScreenshotScreenSpec("details") { MinifiedDetailsScreen(isRu = isRu) }
    }
    val anime = sampleDetailsAnime(isRu, minified)
    val component = fakeDetailsComponent(anime)
    return ScreenshotScreenSpec("details") {
        DetailsScreen(
            animeId = anime.id,
            component = component,
            onBack = {},
            onWatchClick = { _, _, _, _ -> },
            onAnimeTagClick = {},
            previewAnime = anime,
        )
    }
}

private fun sampleDetailsAnime(
    isRu: Boolean,
    minified: Boolean = false,
): Anime =
    Anime(
        id = 52991,
        name = if (minified) "Silver Drift" else "Frieren: Beyond Journey's End",
        russian =
            when {
                !isRu -> null
                minified -> "Серебряный дрейф"
                else -> "Провожающая в последний путь Фрирен"
            },
        kind = "tv",
        score = "9.3",
        status = "released",
        episodes = 28,
        episodesAired = 28,
        description =
            when {
                minified && isRu ->
                    "Пример карточки тайтла со списком эпизодов, метаданными и быстрым переходом к просмотру."

                minified ->
                    "Sample title details screen showing episode list, metadata tags, and playback actions."

                isRu ->
                    "После победы над Королём демонов эльфийка-маг Фрирен отправляется в путешествие."

                else ->
                    "After the defeat of the Demon King, the elven mage Frieren sets out on a quiet journey to understand humanity."
            },
        poster =
            GraphQLPoster(
                originalUrl = ScreenshotScreenFixtures.frierenPosterUrl(),
                previewUrl = ScreenshotScreenFixtures.frierenPosterUrl(),
            ),
        genres =
            if (isRu) {
                listOf(Genre(1, "Adventure", "Приключения"), Genre(2, "Drama", "Драма"), Genre(3, "Fantasy", "Фэнтези"))
            } else {
                listOf(Genre(1, "Adventure", null), Genre(2, "Drama", null), Genre(3, "Fantasy", null))
            },
        studios = listOf(Studio(1, if (minified) "Studio Nova" else "Madhouse")),
    )

private fun fakeDetailsComponent(anime: Anime): DetailsComponent =
    object : DetailsComponent {
        override val models: Value<DetailsStore.State> =
            MutableValue(
                DetailsStore.State(
                    anime = anime,
                    resolvedPosterUrl = anime.displayPoster,
                    isLoading = false,
                    hasVideoProvider = true,
                ),
            )
        override val downloadManagerSlot: Value<ChildSlot<*, DetailsComponent.DownloadManagerChild>> =
            MutableValue(ChildSlot<Any, DetailsComponent.DownloadManagerChild>(null))
        override val feedbackSlot: Value<ChildSlot<*, DetailsComponent.FeedbackChild>> =
            MutableValue(ChildSlot<Any, DetailsComponent.FeedbackChild>(null))
        override val labels: Flow<DetailsStore.Label> = emptyFlow()
        override val downloads: Flow<List<DownloadItem>> = emptyFlow()

        override suspend fun getSources(
            animeId: Int,
            animeName: String,
            russianName: String?,
        ): SourceFetchResult = SourceFetchResult(emptyList(), hasFailures = false)

        override fun addDownload(request: DownloadRequest) = Unit

        override fun deleteDownload(
            seasonId: Int,
            episodeNumber: Int,
        ) = Unit

        override fun onOpenDownloadManager() = Unit

        override fun onDismissDownloadManager() = Unit

        override fun onOpenFeedback() = Unit

        override fun onDismissFeedback() = Unit

        override fun onIntent(intent: DetailsStore.Intent) = Unit
    }

private fun onboardingSpec(): ScreenshotScreenSpec {
    val component =
        object : OnboardingComponent {
            override val models: Value<OnboardingStore.State> = MutableValue(OnboardingStore.State())
            override val labels: Flow<OnboardingStore.Label> = emptyFlow()

            override fun onIntent(intent: OnboardingStore.Intent) = Unit

            override fun getGoogleAuthUrl(): String? = null
        }
    return ScreenshotScreenSpec("onboarding") {
        OnboardingContent(component = component, onNavigateToHome = {})
    }
}

private fun homeHeroAnime(isRu: Boolean): Anime =
    sampleDetailsAnime(isRu = isRu, minified = false).copy(
        poster =
            GraphQLPoster(
                originalUrl = ScreenshotScreenFixtures.frierenPosterUrl(),
                previewUrl = ScreenshotScreenFixtures.frierenPosterUrl(),
            ),
    )

private fun playerControlsSpec(
    isRu: Boolean,
    minified: Boolean = false,
): ScreenshotScreenSpec {
    if (minified) {
        return ScreenshotScreenSpec("player_controls") { MinifiedPlayerControlsScreen(isRu = isRu) }
    }
    return ScreenshotScreenSpec("player_controls") {
        Box(modifier = Modifier.fillMaxSize().background(Color.Black)) {
            AsyncImage(
                model = ScreenshotScreenFixtures.frierenEp4FrameUrl(),
                contentDescription = null,
                contentScale = ContentScale.Fit,
                modifier = Modifier.fillMaxSize(),
            )
            PlayerControlsOverlay(
                state = PlayerStore.State(animeId = 1, currentEpisodeNumber = 4, totalEpisodes = 12),
                isPlaying = true,
                currentPosition = 325_000L,
                duration = 1_420_000L,
                playbackSpeed = 1.0f,
                russianName = if (isRu) "Провожающая в последний путь Фрирен" else null,
                animeName = "Frieren: Beyond Journey's End",
                aspectRatioMode = AspectRatioMode.FIT,
                isLocked = false,
                showLockHint = false,
                seekSession = null,
                onBack = {},
                onTogglePlay = {},
                onSeekTo = {},
                onRewind10 = {},
                onForward10 = {},
                onPreviousEpisode = {},
                onNextEpisode = {},
                onToggleAspectRatio = {},
                onToggleLock = {},
                onSelectMode = {},
            )
        }
    }
}

private fun playerEpisodesSpec(): ScreenshotScreenSpec =
    ScreenshotScreenSpec("player_episodes") {
        PlayerEpisodeSheet(
            currentEpisode = 4,
            episodes =
                persistentListOf(
                    EpisodeSource(number = 1, url = ""),
                    EpisodeSource(number = 2, url = ""),
                    EpisodeSource(number = 3, url = ""),
                    EpisodeSource(number = 4, url = ""),
                    EpisodeSource(number = 5, url = ""),
                    EpisodeSource(number = 6, url = ""),
                ),
            totalEpisodes = 12,
            watchedPositions = persistentMapOf(1 to 1_380_000L, 2 to 1_390_000L),
            episodeDurations = persistentMapOf(1 to 1_400_000L, 2 to 1_400_000L),
            onEpisodeSelect = {},
            onDismissRequest = {},
        )
    }
