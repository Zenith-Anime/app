package com.ineedmypills.zenith.di

import com.ineedmypills.zenith.domain.model.ThemeSettingsDelegate
import com.ineedmypills.zenith.domain.repository.AnimeRepository
import com.ineedmypills.zenith.domain.repository.AnimeSkipManager
import com.ineedmypills.zenith.domain.repository.AntiBotChallengeCoordinator
import com.ineedmypills.zenith.domain.repository.AppDispatchers
import com.ineedmypills.zenith.domain.repository.AuthRepository
import com.ineedmypills.zenith.domain.repository.BookmarkImportManager
import com.ineedmypills.zenith.domain.repository.BookmarkRepository
import com.ineedmypills.zenith.domain.repository.CharacterRepository
import com.ineedmypills.zenith.domain.repository.CoverColorRepository
import com.ineedmypills.zenith.domain.repository.DownloadRepository
import com.ineedmypills.zenith.domain.repository.DriveSyncRepository
import com.ineedmypills.zenith.domain.repository.ExtensionRepoRepository
import com.ineedmypills.zenith.domain.repository.MangaRepository
import com.ineedmypills.zenith.domain.repository.MirrorRepository
import com.ineedmypills.zenith.domain.repository.NetworkDiagnosticsRepository
import com.ineedmypills.zenith.domain.repository.NotificationSettingsRepository
import com.ineedmypills.zenith.domain.repository.PersonRepository
import com.ineedmypills.zenith.domain.repository.PlayerSettingsRepository
import com.ineedmypills.zenith.domain.repository.ProviderCatalogRepository
import com.ineedmypills.zenith.domain.repository.ProviderLoader
import com.ineedmypills.zenith.domain.repository.ProviderRegistry
import com.ineedmypills.zenith.domain.repository.ProviderSettingsRepository
import com.ineedmypills.zenith.domain.repository.ReportExportRepository
import com.ineedmypills.zenith.domain.repository.StorageManager
import com.ineedmypills.zenith.domain.repository.SubtitleRepository
import com.ineedmypills.zenith.domain.repository.TorrentClient
import com.ineedmypills.zenith.domain.usecase.anime.CheckAnimeUpdatesUseCase
import com.ineedmypills.zenith.domain.usecase.player.ResolveEpisodeUrlUseCase

public interface DataComponent {
    public val animeRepository: AnimeRepository
    public val bookmarkRepository: BookmarkRepository
    public val characterRepository: CharacterRepository
    public val personRepository: PersonRepository
    public val mangaRepository: MangaRepository
    public val downloadRepository: DownloadRepository
    public val playerSettingsRepository: PlayerSettingsRepository
    public val authRepository: AuthRepository
    public val driveSyncRepository: DriveSyncRepository
    public val animeSkipManager: AnimeSkipManager
    public val appDispatchers: AppDispatchers
    public val networkDiagnosticsRepository: NetworkDiagnosticsRepository
    public val reportExportRepository: ReportExportRepository
    public val notificationSettingsRepository: NotificationSettingsRepository
    public val checkAnimeUpdatesUseCase: CheckAnimeUpdatesUseCase
    public val resolveEpisodeUrlUseCase: ResolveEpisodeUrlUseCase
    public val providerRegistry: ProviderRegistry
    public val providerSettingsRepository: ProviderSettingsRepository
    public val antiBotChallengeCoordinator: AntiBotChallengeCoordinator
    public val providerLoader: ProviderLoader
    public val extensionRepoRepository: ExtensionRepoRepository
    public val providerCatalogRepository: ProviderCatalogRepository
    public val torrentClient: TorrentClient
    public val storageManager: StorageManager
    public val subtitleRepository: SubtitleRepository
    public val mirrorRepository: MirrorRepository
    public val bookmarkImportManager: BookmarkImportManager
    public val coverColorRepository: CoverColorRepository
    public val themeSettingsDelegate: ThemeSettingsDelegate
}
