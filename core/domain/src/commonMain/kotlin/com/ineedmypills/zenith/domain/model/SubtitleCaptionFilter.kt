package com.ineedmypills.zenith.domain.model

/**
 * Intelligent filter for ASS (Advanced SubStation Alpha) subtitle tracks.
 * Separates dialogue lines from screen signs, song lyrics, title cards, and visual typesetting,
 * generating a clean "Captions Only" subtitle track.
 *
 * Designed for anime viewing with dubbing + signboards.
 */
public object SubtitleCaptionFilter {
    public fun filterCaptionsOnly(assContent: String): String {
        val lines = assContent.lines()
        val filteredLines = filterCaptionsOnly(lines)
        return filteredLines.joinToString("\n")
    }

    public fun filterCaptionsOnly(lines: List<String>): List<String> {
        val script = parseAssScript(lines)
        val captionLineIndexes = script.captionLineIndexes()
        return lines.filterIndexed { index, line ->
            !script.isDialogueLine(index, line) || index in captionLineIndexes
        }
    }

    private fun parseAssScript(lines: List<String>): AssScript {
        val state = AssParserState()
        for ((index, line) in lines.withIndex()) {
            state.consumeLine(index, line)
        }
        return AssScript(lines = lines, events = state.events, styles = state.styles)
    }

    private class AssParserState {
        private var currentSection = AssSection.OTHER
        private var eventFormat: AssFormat? = null
        private var styleFormat: AssFormat? = null
        val styles: MutableMap<String, AssStyle> = mutableMapOf()
        val events: MutableList<AssEvent> = mutableListOf()

        fun consumeLine(
            index: Int,
            line: String,
        ) {
            val trimmed = line.trim()
            if (trimmed.startsWith('[') && trimmed.endsWith(']')) {
                currentSection = AssSection.fromHeader(trimmed)
                return
            }
            when (currentSection) {
                AssSection.STYLES -> consumeStyleLine(line)
                AssSection.EVENTS -> consumeEventLine(index, line)
                AssSection.OTHER -> Unit
            }
        }

        private fun consumeStyleLine(line: String) {
            when {
                line.startsWithAssPrefix("Format:") -> styleFormat = AssFormat.fromLine(line)

                line.startsWithAssPrefix("Style:") -> {
                    val style = AssStyle.fromLine(line, styleFormat ?: AssFormat.defaultStyleFormat())
                    styles[style.key] = style
                }
            }
        }

        private fun consumeEventLine(
            index: Int,
            line: String,
        ) {
            when {
                line.startsWithAssPrefix("Format:") -> eventFormat = AssFormat.fromLine(line)

                line.startsWithAssPrefix("Dialogue:") -> {
                    events += AssEvent.fromLine(index, line, eventFormat ?: AssFormat.defaultEventFormat())
                }
            }
        }
    }
}
