package com.munserv.privacy.domain

private const val TITLE_MARK = "# "
private const val SECTION_MARK = "## "
private const val BYTE_ORDER_MARK = "\uFEFF"

/** One short text for all languages together; a change a member must accept again gets a new one. */
@JvmInline
value class NoticeVersion private constructor(
    val value: String,
) {
    companion object {
        private val PATTERN = Regex("[A-Za-z0-9.-]{1,40}")

        fun parse(raw: String): NoticeVersion? = raw.takeIf(PATTERN::matches)?.let(::NoticeVersion)
    }
}

enum class NoticeLanguage(
    val wire: String,
) {
    EN("en"),
    AF("af"),
    ZU("zu"),
    ;

    companion object {
        fun fromWire(wire: String): NoticeLanguage? = entries.firstOrNull { it.wire == wire }
    }
}

data class NoticeSection(
    val heading: String,
    val text: String,
)

data class PrivacyNotice(
    val version: NoticeVersion,
    val language: NoticeLanguage,
    val title: String,
    val sections: List<NoticeSection>,
)

sealed interface NoticeParseResult {
    data class Success(
        val notice: PrivacyNotice,
    ) : NoticeParseResult

    data class Malformed(
        val reason: String,
    ) : NoticeParseResult
}

/**
 * Reads one language file: a line with `# ` is the title, a line with `## ` starts a section,
 * and the rest is plain text in which an empty line separates paragraphs.
 */
fun parsePrivacyNotice(
    version: NoticeVersion,
    language: NoticeLanguage,
    raw: String,
): NoticeParseResult {
    val lines = raw.removePrefix(BYTE_ORDER_MARK).lines()
    val titles = lines.filter { it.startsWith(TITLE_MARK) }.map { it.removePrefix(TITLE_MARK).trim() }
    val body = lines.filterNot { it.startsWith(TITLE_MARK) }
    val starts = body.indices.filter { body[it].startsWith(SECTION_MARK) }
    val preamble = body.take(starts.firstOrNull() ?: body.size)
    val ends = starts.drop(1) + body.size
    val sections =
        starts.zip(ends) { start, end ->
            NoticeSection(
                heading = body[start].removePrefix(SECTION_MARK).trim(),
                text = body.subList(start + 1, end).joinToString("\n").trim(),
            )
        }
    val reason =
        when {
            titles.firstOrNull().isNullOrEmpty() -> "it has no title"
            titles.size > 1 -> "it has more than one title"
            preamble.any { it.isNotBlank() } -> "it has text before the first section"
            sections.isEmpty() -> "it has no section"
            sections.any { it.heading.isEmpty() } -> "a section has no heading"
            else -> sections.firstOrNull { it.text.isEmpty() }?.let { "the section '${it.heading}' has no text" }
        }
    return reason?.let(NoticeParseResult::Malformed)
        ?: NoticeParseResult.Success(PrivacyNotice(version, language, titles.first(), sections))
}
