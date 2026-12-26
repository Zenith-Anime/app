package com.ineedmypills.zenith.provider

import com.ineedmypills.zenith.provider.model.PluginManifest
import com.ineedmypills.zenith.provider.model.ProviderCapability
import com.ineedmypills.zenith.provider.model.ProviderId
import com.ineedmypills.zenith.provider.model.ProviderResult
import com.ineedmypills.zenith.provider.model.SettingItemSpec
import com.ineedmypills.zenith.provider.model.SettingType
import com.ineedmypills.zenith.provider.model.localizedDescription
import com.ineedmypills.zenith.provider.model.localizedName
import com.ineedmypills.zenith.provider.model.toSettingItems
import kotlinx.serialization.json.Json
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class ProviderSdkTest {
    @Test
    fun testProviderIdEquality() {
        val id1 = ProviderId("kodik")
        val id2 = ProviderId("kodik")
        assertEquals(id1, id2)
        assertEquals("kodik", id1.value)
    }

    @Test
    fun testProviderResultSuccess() {
        val result = ProviderResult.Success("test_data")
        assertEquals("test_data", result.data)
        assertEquals("test_data", result.getOrNull())
        val mapped = result.map { it.length }
        assertTrue(mapped is ProviderResult.Success)
        assertEquals(9, mapped.data)
    }

    @Test
    fun testProviderResultFailure() {
        val result: ProviderResult<String> = ProviderResult.Failure("network_error")
        assertTrue(result.getOrNull() == null)
        assertEquals("fallback", result.getOrDefault("fallback"))
    }

    @Test
    fun streamExtractorFailuresDoNotPreventLaterMatches() =
        kotlinx.coroutines.test.runTest {
            val matchingExtractor = object : StreamExtractor {
                override val name: String = "matching"

                override suspend fun canExtract(url: String): ProviderResult<Boolean> = ProviderResult.Success(true)

                override suspend fun extract(
                    url: String,
                    referer: String?,
                    context: com.ineedmypills.zenith.provider.context.ProviderContext?,
                ): ProviderResult<List<com.ineedmypills.zenith.provider.model.ProviderMediaStream>> =
                    ProviderResult.Success(
                        listOf(
                            com.ineedmypills.zenith.provider.model
                                .ProviderMediaStream(url)
                        )
                    )
            }
            val failingExtractor = object : StreamExtractor {
                override val name: String = "failing"

                override suspend fun canExtract(url: String): ProviderResult<Boolean> = ProviderResult.Failure("Worker unavailable")

                override suspend fun extract(
                    url: String,
                    referer: String?,
                    context: com.ineedmypills.zenith.provider.context.ProviderContext?,
                ): ProviderResult<List<com.ineedmypills.zenith.provider.model.ProviderMediaStream>> = ProviderResult.Failure("Not expected to be called")
            }
            val registry = DefaultStreamExtractorRegistry(listOf(failingExtractor, matchingExtractor))

            val result = registry.extract("https://example.com/video")

            assertTrue(result is ProviderResult.Success)
            assertEquals("https://example.com/video", result.data.single().url)
        }

    @Test
    fun testPluginManifestSerialization() {
        val manifest = PluginManifest(
            id = ProviderId("sample"),
            name = "Sample Provider",
            version = "1.0.0",
            capabilities = setOf(ProviderCapability.MEDIA_SOURCE, ProviderCapability.CATALOG),
            hosts = listOf("example.com", "*.example.com"),
        )
        val json = Json { ignoreUnknownKeys = true }
        val encoded = json.encodeToString(PluginManifest.serializer(), manifest)
        val decoded = json.decodeFromString(PluginManifest.serializer(), encoded)
        assertEquals(manifest.id, decoded.id)
        assertEquals(manifest.name, decoded.name)
        assertTrue(decoded.capabilities.contains(ProviderCapability.CATALOG))
        assertEquals(2, decoded.hosts.size)
    }

    @Test
    fun testManifestSettingItemsPreservesLabelsPlaceholdersMirrorsAndActions() {
        val manifest = PluginManifest(
            id = ProviderId("sample"),
            name = "Sample Provider",
            version = "1.0.0",
            settingsSchema = listOf(
                com.ineedmypills.zenith.provider.model.ProviderSettingSpec(
                    key = "mirror",
                    label = "API Mirror",
                    type = SettingType.MIRROR_LIST,
                    defaultMirrors = listOf("https://api.example.com"),
                ),
                com.ineedmypills.zenith.provider.model.ProviderSettingSpec(
                    key = "ping",
                    label = "Test Connection",
                    type = SettingType.ACTION,
                    actionId = "ping",
                ),
                com.ineedmypills.zenith.provider.model.ProviderSettingSpec(
                    key = "mode",
                    label = "Mode",
                    type = SettingType.SELECT,
                    options = listOf("api", "scrape"),
                    optionLabels = mapOf("api" to "API"),
                ),
                com.ineedmypills.zenith.provider.model.ProviderSettingSpec(
                    key = "token",
                    label = "Token",
                    type = SettingType.PASSWORD,
                    placeholder = "Paste token",
                ),
            ),
            mirrors = listOf(
                com.ineedmypills.zenith.provider.model.ProviderMirrorSpec(
                    url = "https://api.example.com",
                    displayName = "Primary",
                ),
            ),
        )

        val items = manifest.toSettingItems()

        assertEquals(4, items.size)
        assertEquals("mirror", (items[0] as SettingItemSpec.MirrorList).key)
        assertEquals("ping", (items[1] as SettingItemSpec.Action).actionId)
        val choice = items[2] as SettingItemSpec.Choice
        assertEquals("API", choice.options[0].label)
        assertEquals("scrape", choice.options[1].label)
        assertEquals("Paste token", (items[3] as SettingItemSpec.Text).placeholder)
    }

    @Test
    fun testAnimeTitleMatcherNormalizationAndSeasons() {
        val season = com.ineedmypills.zenith.provider.matcher.AnimeTitleMatcher
            .extractSeasonNumber("Клинок, рассекающий демонов 2 сезон")
        assertEquals(2, season)

        val romanSeason = com.ineedmypills.zenith.provider.matcher.AnimeTitleMatcher
            .extractSeasonNumber("Jujutsu Kaisen Season 2")
        assertEquals(2, romanSeason)

        val norm = com.ineedmypills.zenith.provider.matcher.AnimeTitleMatcher
            .normalize("   Sousou no Frieren! (2023)   ")
        assertEquals("sousou no frieren 2023", norm)

        val distance = com.ineedmypills.zenith.provider.matcher.AnimeTitleMatcher
            .levenshteinDistance("kitten", "sitting")
        assertEquals(3, distance)
    }

    @Test
    fun testTorrentTitleParser() {
        val parsed = com.ineedmypills.zenith.provider.matcher.TorrentTitleParser
            .parse("[SubsPlease] Bocchi the Rock! - 01 (1080p) [x265] [Dual Audio].mkv")
        assertEquals("Bocchi the Rock! - 01", parsed.cleanTitle)
        assertEquals("SubsPlease", parsed.releaseGroup)
        assertEquals(1, parsed.episode)
        assertEquals("1080P", parsed.resolution)
        assertTrue(parsed.tags.any { it.name.contains("Dual Audio") })
        assertTrue(parsed.tags.any { it.name.contains("x265") })
    }

    @Test
    fun testCleanForSearch() {
        val cleaned = com.ineedmypills.zenith.provider.matcher.AnimeTitleMatcher
            .cleanForSearch("Клинок, рассекающий демонов: 2 сезон (AniLibria)")
        assertEquals("Клинок, рассекающий демонов", cleaned)

        val cleaned2 = com.ineedmypills.zenith.provider.matcher.AnimeTitleMatcher
            .cleanForSearch("Spy x Family Part 2!")
        assertEquals("Spy x Family", cleaned2)
    }

    @Test
    fun testTorrentTitleParserByteSizeAndQuality() {
        assertEquals(
            1503238553L,
            com.ineedmypills.zenith.provider.matcher.TorrentTitleParser
                .parseByteSize("1.4 GB")
        )
        assertEquals(
            1610612736L,
            com.ineedmypills.zenith.provider.matcher.TorrentTitleParser
                .parseByteSize("1.5 GiB")
        )
        assertEquals(
            786432000L,
            com.ineedmypills.zenith.provider.matcher.TorrentTitleParser
                .parseByteSize("750 MB")
        )
        assertEquals(
            102400L,
            com.ineedmypills.zenith.provider.matcher.TorrentTitleParser
                .parseByteSize("100 KB")
        )
        assertEquals(
            0L,
            com.ineedmypills.zenith.provider.matcher.TorrentTitleParser
                .parseByteSize("invalid")
        )

        val parsed = com.ineedmypills.zenith.provider.matcher.TorrentTitleParser
            .parse("[SubsPlease] Bocchi the Rock! - 01 (1080p).mkv")
        assertEquals("1080p", parsed.normalizedQuality)

        val parsedNoRes = com.ineedmypills.zenith.provider.matcher.TorrentTitleParser
            .parse("[Group] Anime - 01.mkv")
        assertEquals("1080p", parsedNoRes.normalizedQuality)

        assertEquals(
            2160,
            com.ineedmypills.zenith.provider.matcher.TorrentTitleParser
                .qualityScore("2160p")
        )
        assertEquals(
            2160,
            com.ineedmypills.zenith.provider.matcher.TorrentTitleParser
                .qualityScore("4k")
        )
        assertEquals(
            1080,
            com.ineedmypills.zenith.provider.matcher.TorrentTitleParser
                .qualityScore("1080p")
        )
        assertEquals(
            720,
            com.ineedmypills.zenith.provider.matcher.TorrentTitleParser
                .qualityScore("720p")
        )
        assertEquals(
            480,
            com.ineedmypills.zenith.provider.matcher.TorrentTitleParser
                .qualityScore("480p")
        )
        assertEquals(
            0,
            com.ineedmypills.zenith.provider.matcher.TorrentTitleParser
                .qualityScore("unknown")
        )
    }

    @Test
    fun testMeasureTestSuccessAndFailure() =
        kotlinx.coroutines.test.runTest {
            val success = com.ineedmypills.zenith.provider.model.measureTest {
                "API Online"
            }
            assertTrue(success is com.ineedmypills.zenith.provider.model.ProviderTestResult.Success)
            assertEquals("API Online", success.message)

            val failure = com.ineedmypills.zenith.provider.model.measureTest {
                throw IllegalStateException("Connection failed")
            }
            assertTrue(failure is com.ineedmypills.zenith.provider.model.ProviderTestResult.Failure)
            assertEquals("Connection failed", failure.error)
        }

    @Test
    fun testProviderCapabilityDeserializationResilience() {
        val json = Json { ignoreUnknownKeys = true }

        val standard = json.decodeFromString<ProviderCapability>("\"TORRENT_SOURCE\"")
        assertEquals(ProviderCapability.TORRENT_SOURCE, standard)

        val alias = json.decodeFromString<ProviderCapability>("\"TORRENT\"")
        assertEquals(ProviderCapability.TORRENT_SOURCE, alias)

        val lowercaseAlias = json.decodeFromString<ProviderCapability>("\"torrent\"")
        assertEquals(ProviderCapability.TORRENT_SOURCE, lowercaseAlias)

        val unknown = json.decodeFromString<ProviderCapability>("\"FUTURE_UNSUPPORTED\"")
        assertEquals(ProviderCapability.UNKNOWN, unknown)

        val manifestJson =
            """
            {
                "id": "nyaa",
                "name": "Nyaa",
                "version": "1.0.0",
                "capabilities": ["TORRENT", "FUTURE_FEATURE", "MEDIA_SOURCE"]
            }
            """.trimIndent()
        val manifest = json.decodeFromString<PluginManifest>(manifestJson)
        assertTrue(manifest.capabilities.contains(ProviderCapability.TORRENT_SOURCE))
        assertTrue(manifest.capabilities.contains(ProviderCapability.MEDIA_SOURCE))
        assertTrue(manifest.capabilities.contains(ProviderCapability.UNKNOWN))
    }

    @Test
    fun testLocalizedManifestFields() {
        val manifest = PluginManifest(
            id = ProviderId("test-id"),
            name = "Test Provider",
            version = "1.0.0",
            description = "Default description",
            i18n = mapOf(
                "ru" to com.ineedmypills.zenith.provider.model.ProviderLocaleBundle(
                    name = "Тестовый провайдер",
                    description = "Описание на русском",
                ),
                "en-US" to com.ineedmypills.zenith.provider.model.ProviderLocaleBundle(
                    name = "Test Provider US",
                ),
                "en" to com.ineedmypills.zenith.provider.model.ProviderLocaleBundle(
                    description = "English description",
                ),
            ),
        )

        assertEquals("Тестовый провайдер", manifest.localizedName("ru"))
        assertEquals("Тестовый провайдер", manifest.localizedName("ru_RU"))
        assertEquals("Test Provider US", manifest.localizedName("en-US"))
        assertEquals("Test Provider", manifest.localizedName("fr"))
        assertEquals("Test Provider", manifest.localizedName(null))

        assertEquals("Описание на русском", manifest.localizedDescription("ru"))
        assertEquals("English description", manifest.localizedDescription("en-GB"))
        assertEquals("Default description", manifest.localizedDescription("es"))
    }
}
