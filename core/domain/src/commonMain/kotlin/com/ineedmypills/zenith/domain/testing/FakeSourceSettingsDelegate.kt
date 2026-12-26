package com.ineedmypills.zenith.domain.testing

import com.ineedmypills.zenith.domain.model.SettingsDto
import com.ineedmypills.zenith.domain.model.SourcePreferences
import com.ineedmypills.zenith.domain.repository.SourceSettingsRepository
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

internal class FakeSourceSettingsDelegate : SourceSettingsRepository {
    private val _sourcePreferences = MutableStateFlow(SourcePreferences())
    override val sourcePreferences: StateFlow<SourcePreferences> = _sourcePreferences.asStateFlow()
    private val _skipProvider = MutableStateFlow("")
    override val skipProvider: StateFlow<String> = _skipProvider.asStateFlow()
    private val _skipFallbackOrder = MutableStateFlow(emptyList<String>())
    override val skipFallbackOrder: StateFlow<List<String>> = _skipFallbackOrder.asStateFlow()
    private val _activeSkipProviders = MutableStateFlow(emptySet<String>())
    override val activeSkipProviders: StateFlow<Set<String>> = _activeSkipProviders.asStateFlow()
    private val _posterProvider = MutableStateFlow("")
    override val posterProvider: StateFlow<String> = _posterProvider.asStateFlow()
    private val _posterFallbackOrder = MutableStateFlow(emptyList<String>())
    override val posterFallbackOrder: StateFlow<List<String>> = _posterFallbackOrder.asStateFlow()
    private val _activePosters = MutableStateFlow(emptySet<String>())
    override val activePosters: StateFlow<Set<String>> = _activePosters.asStateFlow()
    private val _sourceProvider = MutableStateFlow("")
    override val sourceProvider: StateFlow<String> = _sourceProvider.asStateFlow()
    private val _sourceFallbackOrder = MutableStateFlow(emptyList<String>())
    override val sourceFallbackOrder: StateFlow<List<String>> = _sourceFallbackOrder.asStateFlow()
    private val _activeStreamingSources = MutableStateFlow(emptySet<String>())
    override val activeStreamingSources: StateFlow<Set<String>> = _activeStreamingSources.asStateFlow()
    private val _activeTorrentSources = MutableStateFlow(emptySet<String>())
    override val activeTorrentSources: StateFlow<Set<String>> = _activeTorrentSources.asStateFlow()
    private val _metadataProvider = MutableStateFlow("")
    override val metadataProvider: StateFlow<String> = _metadataProvider.asStateFlow()
    private val _balancerProvider = MutableStateFlow("")
    override val balancerProvider: StateFlow<String> = _balancerProvider.asStateFlow()

    override fun updateSources(transform: (SourcePreferences) -> SourcePreferences) {
        val next = transform(_sourcePreferences.value)
        _sourcePreferences.value = next
        _skipProvider.value = next.skipProvider
        _skipFallbackOrder.value = next.skipFallbackOrder
        _activeSkipProviders.value = next.activeSkipProviders
        _posterProvider.value = next.posterProvider
        _posterFallbackOrder.value = next.posterFallbackOrder
        _activePosters.value = next.activePosters
        _sourceProvider.value = next.sourceProvider
        _sourceFallbackOrder.value = next.sourceFallbackOrder
        _activeStreamingSources.value = next.activeStreamingSources
        _activeTorrentSources.value = next.activeTorrentSources
        _metadataProvider.value = next.metadataProvider
        _balancerProvider.value = next.balancerProvider
    }

    fun applyFromDto(dto: SettingsDto) {
        updateSources { current ->
            current.copy(
                skipProvider = dto.skipProvider,
                posterProvider = dto.posterProvider,
                sourceProvider = dto.sourceProvider,
                activeStreamingSources = dto.activeStreamingSources,
                activePosters = dto.activePosters,
                activeSkipProviders = dto.activeSkipProviders,
                posterFallbackOrder = dto.posterFallbackOrder,
                skipFallbackOrder = dto.skipFallbackOrder,
                sourceFallbackOrder = dto.sourceFallbackOrder,
                activeTorrentSources = dto.activeTorrentSources,
                metadataProvider = dto.metadataProvider,
                balancerProvider = dto.balancerProvider,
            )
        }
    }

    override fun setSkipProvider(provider: String) {
        updateSources { it.copy(skipProvider = provider) }
    }

    override fun setSkipFallbackOrder(order: List<String>) {
        updateSources { it.copy(skipFallbackOrder = order) }
    }

    override fun toggleSkip(
        provider: String,
        active: Boolean
    ) {
        val cur = _activeSkipProviders.value.toMutableSet()
        if (active) cur.add(provider) else cur.remove(provider)
        updateSources { it.copy(activeSkipProviders = cur) }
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
        active: Boolean
    ) {
        val cur = _activePosters.value.toMutableSet()
        if (active) cur.add(poster) else cur.remove(poster)
        updateSources { it.copy(activePosters = cur) }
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
        active: Boolean
    ) {
        val cur = _activeStreamingSources.value.toMutableSet()
        if (active) cur.add(source) else cur.remove(source)
        updateSources { it.copy(activeStreamingSources = cur) }
    }

    override fun toggleTorrentSource(
        tracker: String,
        active: Boolean
    ) {
        val cur = _activeTorrentSources.value.toMutableSet()
        if (active) cur.add(tracker) else cur.remove(tracker)
        updateSources { it.copy(activeTorrentSources = cur) }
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
