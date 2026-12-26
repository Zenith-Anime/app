package com.ineedmypills.zenith.domain.usecase.player

import com.ineedmypills.zenith.domain.model.DubbingStudio
import com.ineedmypills.zenith.domain.model.TranslationGroup
import com.ineedmypills.zenith.domain.model.TranslationType
import com.ineedmypills.zenith.domain.model.VideoSource
import com.ineedmypills.zenith.domain.model.toDomainTranslationType
import com.ineedmypills.zenith.domain.repository.PlayerSettingsRepository
import com.ineedmypills.zenith.domain.repository.ProviderRegistry
import com.ineedmypills.zenith.provider.BalancerProvider
import com.ineedmypills.zenith.provider.model.BalancedTranslation
import com.ineedmypills.zenith.provider.model.ProviderId
import com.ineedmypills.zenith.provider.model.ProviderResult
import me.tatarka.inject.annotations.Inject

private val PAREN_REGEX = Regex("\\s*\\(.*?\\)")
private val TYPE_TAG_REGEX = Regex("(?i)\\s*\\b(озвучка|дубляж|субтитры|vo|sub|dub)\\b")

@Inject
public open class GroupSourcesUseCase(
    private val playerSettingsManager: PlayerSettingsRepository,
    private val appDispatchers: com.ineedmypills.zenith.domain.repository.AppDispatchers,
    private val providerRegistry: ProviderRegistry? = null,
) {
    public open suspend fun resolveBalancedStudios(rawNames: List<String>): Map<String, List<DubbingStudio>> {
        val distinctNames = rawNames.distinct().filter { it.isNotBlank() }
        if (distinctNames.isEmpty()) return emptyMap()
        val (balancer, balancedMap) = resolveBalancedMap(distinctNames)
        if (balancer == null || balancedMap.isEmpty()) return emptyMap()
        return balancedMap
            .mapValues { (_, translation) ->
                toDubbingStudios(translation.studios, balancer.manifest.id)
            }.filterValues { it.isNotEmpty() }
    }

    private suspend fun resolveBalancedMap(
        rawNames: List<String>,
    ): Pair<BalancerProvider?, Map<String, BalancedTranslation>> {
        val selectedBalancerId = playerSettingsManager.balancerProvider.value.takeIf { it.isNotBlank() }
        val balancer =
            selectedBalancerId?.let { providerRegistry?.getBalancerProvider(ProviderId(it)) }
                ?: providerRegistry?.balancerProviders()?.firstOrNull()
        if (balancer == null || rawNames.isEmpty()) return balancer to emptyMap()
        val result =
            try {
                balancer.resolveTranslations(rawNames)
            } catch (ce: kotlinx.coroutines.CancellationException) {
                throw ce
            } catch (_: Exception) {
                null
            }
        return balancer to (result as? ProviderResult.Success)?.data.orEmpty()
    }

    private fun toDubbingStudios(
        items: List<com.ineedmypills.zenith.provider.model.BalancedTranslationItem>,
        balancerId: ProviderId,
    ): List<DubbingStudio> =
        items.map { item ->
            DubbingStudio(
                id = item.id,
                name = item.displayName,
                shortName = item.shortName?.takeIf { it.isNotBlank() } ?: fallbackMonogram(item.displayName),
                logoFilePath = item.logoPath?.let { rel -> providerRegistry?.resolveAssetPath(balancerId, rel) },
            )
        }

    public open suspend operator fun invoke(
        sources: List<VideoSource>,
        kind: String?,
        status: String?,
        totalEpisodes: Int,
        episodesAired: Int?,
    ): List<TranslationGroup> =
        kotlinx.coroutines.withContext(appDispatchers.default) {
            val filtered = filterGarbageSources(sources, kind, status, totalEpisodes, episodesAired)
            val (balancer, balancedMap) =
                if (filtered.isNotEmpty()) {
                    resolveBalancedMap(filtered.map { it.translationName }.distinct())
                } else {
                    null to emptyMap()
                }
            filtered
                .groupBy { source -> buildGroupKey(source, balancedMap) }
                .map { (_, players) -> buildTranslationGroup(players, balancer, balancedMap) }
                .sortedBy { it.name }
        }

    private fun filterGarbageSources(
        sources: List<VideoSource>,
        kind: String?,
        status: String?,
        totalEpisodes: Int,
        episodesAired: Int?,
    ): List<VideoSource> {
        if (!playerSettingsManager.filterGarbagePlayers.value) return sources
        val isMovie = kind in listOf("movie", "special", "ova", "ona") && totalEpisodes <= 1
        val targetCount = if (status == "ongoing") episodesAired ?: 1 else totalEpisodes
        if (isMovie || targetCount <= 1) return sources
        val filteredList = sources.filter { it.isTorrent || it.episodes.size >= targetCount }
        return filteredList.ifEmpty { sources.maxByOrNull { it.episodes.size }?.let(::listOf) ?: sources }
    }

    private fun buildGroupKey(
        source: VideoSource,
        balancedMap: Map<String, BalancedTranslation>,
    ): String {
        val balanced = balancedMap[source.translationName]?.studios?.takeIf { it.isNotEmpty() }
        if (balanced != null) {
            val primaryType = balanced.first().type.toDomainTranslationType()
            return balanced.joinToString("+") { it.id } + "_" + primaryType.name
        }
        val normalizedName =
            source.translationName
                .lowercase()
                .replace(PAREN_REGEX, "")
                .replace(TYPE_TAG_REGEX, "")
                .trim()
                .ifBlank { source.translationName.lowercase() }
        val typeKey = if (source.translationType == TranslationType.SUB) "SUB" else "VO"
        return normalizedName + typeKey
    }

    private fun buildTranslationGroup(
        players: List<VideoSource>,
        balancer: BalancerProvider?,
        balancedMap: Map<String, BalancedTranslation>,
    ): TranslationGroup {
        val first = players.first()
        val balanced = balancedMap[first.translationName]?.studios?.takeIf { it.isNotEmpty() }
        if (balanced != null && balancer != null) {
            val studios = toDubbingStudios(balanced, balancer.manifest.id)
            val displayType = balanced
                .first()
                .type
                .toDomainTranslationType()
                .takeIf { it != TranslationType.UNKNOWN } ?: first.translationType
            val displayName = balanced.joinToString(" & ") { it.displayName }
            return TranslationGroup(displayName, displayType, players, studios)
        }
        val displayType = if (first.translationType == TranslationType.SUB) TranslationType.SUB else TranslationType.VO
        val displayName =
            if (displayType == TranslationType.SUB && !first.translationName.contains("Sub", ignoreCase = true)) {
                "${first.translationName} (SUB)"
            } else {
                first.translationName
            }
        return TranslationGroup(displayName, displayType, players)
    }

    private fun fallbackMonogram(name: String): String {
        val words = name.trim().split(Regex("[\\s\\-_/]+")).filter { it.isNotBlank() }
        return when {
            words.isEmpty() -> "VO"
            words.size == 1 -> words[0].take(2).uppercase()
            else -> (words[0].take(1) + words[1].take(1)).uppercase()
        }
    }
}
