package com.ineedmypills.zenith.navigation

import com.arkivanov.decompose.ComponentContext
import com.ineedmypills.zenith.domain.model.Anime
import com.ineedmypills.zenith.feature.details.component.CharacterComponent
import com.ineedmypills.zenith.feature.details.component.DefaultCharacterComponent
import com.ineedmypills.zenith.feature.details.component.DefaultMangaComponent
import com.ineedmypills.zenith.feature.details.component.DefaultPersonComponent
import com.ineedmypills.zenith.feature.details.component.MangaComponent
import com.ineedmypills.zenith.feature.details.component.PersonComponent
import com.ineedmypills.zenith.feature.search.component.DefaultSearchComponent
import com.ineedmypills.zenith.feature.search.component.SearchComponent
import com.ineedmypills.zenith.feature.settings.component.BookmarkImportComponent
import com.ineedmypills.zenith.feature.settings.component.DefaultBookmarkImportComponent
import com.ineedmypills.zenith.feature.settings.component.DefaultMemoryManagementComponent
import com.ineedmypills.zenith.feature.settings.component.MemoryManagementComponent

public typealias CharacterFactory = (
    ComponentContext,
    characterId: Int,
    onOutput: (CharacterComponent.Output) -> Unit,
) -> DefaultCharacterComponent

public typealias PersonFactory = (
    ComponentContext,
    personId: Int,
    onOutput: (PersonComponent.Output) -> Unit,
) -> DefaultPersonComponent

public typealias MangaFactory = (
    ComponentContext,
    mangaId: Int,
    onOutput: (MangaComponent.Output) -> Unit,
) -> DefaultMangaComponent

public typealias MainFactory = (
    ComponentContext,
    onNavigateToSearch: () -> Unit,
    onNavigateToDetails: (Anime, String) -> Unit,
    onNavigateToProviderSettings: (String) -> Unit,
    onNavigateToWebAuth: (String, String) -> Unit,
    onOpenDirectMedia: (String, String) -> Unit,
    initialTab: MainComponent.Tab,
) -> DefaultMainComponent

public typealias SearchFactory = (
    ComponentContext,
    onOutput: (SearchComponent.Output) -> Unit,
) -> DefaultSearchComponent

public typealias BookmarkImportFactory = (
    ComponentContext,
    onOutput: (BookmarkImportComponent.Output) -> Unit,
) -> DefaultBookmarkImportComponent

public typealias MemoryManagementFactory = (
    ComponentContext,
    onOutput: (MemoryManagementComponent.Output) -> Unit,
) -> DefaultMemoryManagementComponent

public typealias WebAuthFactory = (
    ComponentContext,
    url: String,
    providerId: String,
    onAuthSuccessCallback: () -> Unit,
) -> DefaultWebAuthComponent
