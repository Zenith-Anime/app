package com.ineedmypills.zenith.domain.model

import com.ineedmypills.zenith.provider.model.ProviderId
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class EpisodeRangeSummaryTest {
    @Test
    fun summarizeEpisodeNumbers_empty_returnsNull() {
        assertNull(summarizeEpisodeNumbers(emptyList()))
        assertNull(summarizeEpisodeNumbers(listOf(-1, -5)))
    }

    @Test
    fun summarizeEpisodeNumbers_singleEpisodeOne() {
        val summary = assertNotNull(summarizeEpisodeNumbers(listOf(1)))
        assertEquals(1, summary.minEpisode)
        assertEquals(1, summary.maxEpisode)
        assertEquals(1, summary.totalLocalizedCount)
        assertTrue(summary.isSingleEpisode)
        assertTrue(summary.isContiguous)
        assertEquals("1", summary.formatRangeText())
    }

    @Test
    fun summarizeEpisodeNumbers_singleNonFirstEpisode() {
        val summary = assertNotNull(summarizeEpisodeNumbers(listOf(7)))
        assertEquals(7, summary.minEpisode)
        assertEquals(7, summary.maxEpisode)
        assertEquals(1, summary.totalLocalizedCount)
        assertTrue(summary.isSingleEpisode)
        assertTrue(summary.isContiguous)
        assertEquals("7", summary.formatRangeText())
    }

    @Test
    fun summarizeEpisodeNumbers_includesEpisodeZero() {
        val summary = assertNotNull(summarizeEpisodeNumbers((0..12).toList()))
        assertEquals(0, summary.minEpisode)
        assertEquals(12, summary.maxEpisode)
        assertEquals(13, summary.totalLocalizedCount)
        assertTrue(summary.isContiguous)
        assertEquals("0–12", summary.formatRangeText())
    }

    @Test
    fun summarizeEpisodeNumbers_unsortedWithDuplicates_returnsContiguousRange() {
        val summary = assertNotNull(summarizeEpisodeNumbers(listOf(3, 1, 2, 2, 4, 3, 5)))
        assertEquals(1, summary.minEpisode)
        assertEquals(5, summary.maxEpisode)
        assertEquals(5, summary.totalLocalizedCount)
        assertTrue(summary.isContiguous)
        assertEquals("1–5", summary.formatRangeText())
    }

    @Test
    fun summarizeEpisodeNumbers_contiguousOffsetRange() {
        val summary = assertNotNull(summarizeEpisodeNumbers((5..12).toList()))
        assertEquals(5, summary.minEpisode)
        assertEquals(12, summary.maxEpisode)
        assertEquals(8, summary.totalLocalizedCount)
        assertTrue(summary.isContiguous)
        assertEquals("5–12", summary.formatRangeText())
    }

    @Test
    fun summarizeEpisodeNumbers_twoSpansWithGap_formatsBothSpans() {
        val summary = assertNotNull(summarizeEpisodeNumbers(listOf(1, 2, 3, 5, 6)))
        assertEquals(1, summary.minEpisode)
        assertEquals(6, summary.maxEpisode)
        assertEquals(5, summary.totalLocalizedCount)
        assertFalse(summary.isContiguous)
        assertEquals(2, summary.spans.size)
        assertEquals("1–3, 5–6", summary.formatRangeText())
    }

    @Test
    fun summarizeEpisodeNumbers_moreThanTwoSpans_formatsOuterBounds() {
        val summary = assertNotNull(summarizeEpisodeNumbers(listOf(1, 3, 5, 7)))
        assertEquals(1, summary.minEpisode)
        assertEquals(7, summary.maxEpisode)
        assertEquals(4, summary.totalLocalizedCount)
        assertFalse(summary.isContiguous)
        assertEquals(4, summary.spans.size)
        assertEquals("1–7", summary.formatRangeText())
    }

    @Test
    fun translationGroupEpisodeRangeSummary_unionsPlayers() {
        val player1 =
            VideoSource(
                name = "Provider A",
                translationName = "Studio",
                translationType = TranslationType.DUB,
                providerId = ProviderId("a"),
                episodes = (1..8).map { number -> EpisodeSource(number = number, url = "u$number") },
            )
        val player2 =
            VideoSource(
                name = "Provider B",
                translationName = "Studio",
                translationType = TranslationType.DUB,
                providerId = ProviderId("b"),
                episodes = (1..12).map { number -> EpisodeSource(number = number, url = "v$number") },
            )
        val group = TranslationGroup(name = "Studio", type = TranslationType.DUB, players = listOf(player1, player2))

        val summary = assertNotNull(group.episodeRangeSummary())
        assertEquals(1, summary.minEpisode)
        assertEquals(12, summary.maxEpisode)
        assertEquals(12, summary.totalLocalizedCount)
        assertEquals("1–12", summary.formatRangeText())
    }
}
