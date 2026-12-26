package com.ineedmypills.zenith.data.repository

import com.ineedmypills.zenith.data.preferences.PreferencesStore
import com.ineedmypills.zenith.data.preferences.mapState
import com.ineedmypills.zenith.domain.model.SourcePreferences
import com.ineedmypills.zenith.domain.repository.SourceSettingsRepository
import kotlinx.coroutines.flow.StateFlow

public class SourceSettingsRepositoryImpl(private val store: PreferencesStore,) : SourceSettingsRepository {
    override val sourcePreferences: StateFlow<SourcePreferences> = store.preferences.mapState { it.sources }
    override val skipProvider: StateFlow<String> = store.preferences.mapState { it.sources.skipProvider }
    override val skipFallbackOrder: StateFlow<List<String>> = store.preferences.mapState {
        it.sources.skipFallbackOrder
    }
    override val activeSkipProviders: StateFlow<Set<String>> = store.preferences.mapState {
        it.sources.activeSkipProviders
    }
    override val posterProvider: StateFlow<String> = store.preferences.mapState { it.sources.posterProvider }
    override val posterFallbackOrder: StateFlow<List<String>> = store.preferences.mapState {
        it.sources.posterFallbackOrder
    }
    override val activePosters: StateFlow<Set<String>> = store.preferences.mapState { it.sources.activePosters }
    override val sourceProvider: StateFlow<String> = store.preferences.mapState { it.sources.sourceProvider }
    override val sourceFallbackOrder: StateFlow<List<String>> = store.preferences.mapState {
        it.sources.sourceFallbackOrder
    }
    override val activeStreamingSources: StateFlow<Set<String>> = store.preferences.mapState {
        it.sources.activeStreamingSources
    }
    override val activeTorrentSources: StateFlow<Set<String>> = store.preferences.mapState {
        it.sources.activeTorrentSources
    }
    override val metadataProvider: StateFlow<String> = store.preferences.mapState { it.sources.metadataProvider }
    override val balancerProvider: StateFlow<String> = store.preferences.mapState { it.sources.balancerProvider }

    override fun updateSources(transform: (SourcePreferences) -> SourcePreferences) {
        store.updatePreferences { it.copy(sources = transform(it.sources)) }
    }

    override fun setSkipProvider(provider: String) {
        updateSources { it.copy(skipProvider = provider) }
    }

    override fun setSkipFallbackOrder(order: List<String>) {
        updateSources { it.copy(skipFallbackOrder = order) }
    }

    override fun toggleSkip(
        provider: String,
        active: Boolean,
    ) {
        updateSources { settings ->
            val current = settings.activeSkipProviders.toMutableSet()
            if (active) current.add(provider) else current.remove(provider)
            settings.copy(activeSkipProviders = current)
        }
    }

    override fun setActiveSkipProviders(providers: Set<String>) {
        updateSources { it.copy(activeSkipProviders = providers) }
    }

    override fun setPosterProvider(provider: String) {
        updateSources { it.copy(posterProvider = provider) }
    }

    override fun setPosterFallbackOrder(order: List<String>) {
        updateSources { it.copy(posterFallbackOrder = order) }
    }

    override fun togglePoster(
        poster: String,
        active: Boolean,
    ) {
        updateSources { settings ->
            val current = settings.activePosters.toMutableSet()
            if (active) current.add(poster) else current.remove(poster)
            val updatedFallbackOrder =
                if (active &&
                    settings.posterFallbackOrder.none { existing -> existing.equals(poster, ignoreCase = true) }
                ) {
                    settings.posterFallbackOrder + poster
                } else {
                    settings.posterFallbackOrder
                }
            settings.copy(
                activePosters = current,
                posterFallbackOrder = updatedFallbackOrder,
            )
        }
    }

    override fun setActivePosters(posters: Set<String>) {
        updateSources { it.copy(activePosters = posters) }
    }

    override fun setSourceProvider(provider: String) {
        updateSources { it.copy(sourceProvider = provider) }
    }

    override fun setSourceFallbackOrder(order: List<String>) {
        updateSources { it.copy(sourceFallbackOrder = order) }
    }

    override fun toggleStreamingSource(
        source: String,
        active: Boolean,
    ) {
        updateSources { settings ->
            val current = settings.activeStreamingSources.toMutableSet()
            if (active) current.add(source) else current.remove(source)
            settings.copy(activeStreamingSources = current)
        }
    }

    override fun toggleTorrentSource(
        tracker: String,
        active: Boolean,
    ) {
        updateSources { settings ->
            val current = settings.activeTorrentSources.toMutableSet()
            if (active) current.add(tracker) else current.remove(tracker)
            settings.copy(activeTorrentSources = current)
        }
    }

    override fun setActiveStreamingSources(sources: Set<String>) {
        updateSources { it.copy(activeStreamingSources = sources) }
    }

    override fun setActiveTorrentSources(sources: Set<String>) {
        updateSources { it.copy(activeTorrentSources = sources) }
    }

    override fun setMetadataProvider(provider: String) {
        updateSources { it.copy(metadataProvider = provider) }
    }

    override fun setBalancerProvider(provider: String) {
        updateSources { it.copy(balancerProvider = provider) }
    }
}
