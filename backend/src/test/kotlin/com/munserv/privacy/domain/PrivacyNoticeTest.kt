package com.munserv.privacy.domain

import io.kotest.matchers.nulls.shouldBeNull
import io.kotest.matchers.nulls.shouldNotBeNull
import io.kotest.matchers.shouldBe
import io.kotest.matchers.types.shouldBeInstanceOf
import org.junit.jupiter.api.Test

class PrivacyNoticeTest {
    private val version = requireNotNull(NoticeVersion.parse("placeholder-1"))

    private fun parse(raw: String) = parsePrivacyNotice(version, NoticeLanguage.EN, raw)

    private fun parsed(raw: String) = parse(raw).shouldBeInstanceOf<NoticeParseResult.Success>().notice

    private fun reasonFor(raw: String) = parse(raw).shouldBeInstanceOf<NoticeParseResult.Malformed>().reason

    @Test
    fun `should read the title and the section when the file is good`() {
        val notice = parsed("# Title\n## Heading\nFirst paragraph.\n\nSecond paragraph.\n")

        notice shouldBe
            PrivacyNotice(
                version,
                NoticeLanguage.EN,
                "Title",
                listOf(NoticeSection("Heading", "First paragraph.\n\nSecond paragraph.")),
            )
    }

    @Test
    fun `should keep the order when there are two sections`() {
        val notice = parsed("# Title\n\n## One\nFirst.\n\n## Two\nSecond.")

        notice.sections shouldBe listOf(NoticeSection("One", "First."), NoticeSection("Two", "Second."))
    }

    @Test
    fun `should refuse a file when it has no title`() {
        reasonFor("## Heading\nText.") shouldBe "it has no title"
        reasonFor("") shouldBe "it has no title"
    }

    @Test
    fun `should refuse a file when it has two titles`() {
        reasonFor("# One\n# Two\n## Heading\nText.") shouldBe "it has more than one title"
    }

    @Test
    fun `should refuse a file when it has no section`() {
        reasonFor("# Title\n") shouldBe "it has no section"
    }

    @Test
    fun `should refuse a file when a section has no text`() {
        reasonFor("# Title\n## Empty\n\n## Full\nText.") shouldBe "the section 'Empty' has no text"
    }

    @Test
    fun `should refuse a file when text stands outside a section`() {
        reasonFor("# Title\nStray.\n## Heading\nText.") shouldBe "it has text before the first section"
    }

    @Test
    fun `should read the same notice when the file has Windows line ends and a byte order mark`() {
        val unix = "# Title\n## Heading\nOne.\n\nTwo.\n"

        parsed("\uFEFF" + unix.replace("\n", "\r\n")) shouldBe parsed(unix)
    }

    @Test
    fun `should accept a version of 1 to 40 letters, digits, dots and hyphens only`() {
        NoticeVersion.parse("2027-01.A").shouldNotBeNull()
        NoticeVersion.parse("a".repeat(40)).shouldNotBeNull()
        listOf("", "a".repeat(41), "v 1", "v_1", "v1\n").forEach { NoticeVersion.parse(it).shouldBeNull() }
    }

    @Test
    fun `should know exactly en, af and zu`() {
        NoticeLanguage.entries.map { it.wire } shouldBe listOf("en", "af", "zu")
        NoticeLanguage.fromWire("zu") shouldBe NoticeLanguage.ZU
        listOf("fr", "EN", "").forEach { NoticeLanguage.fromWire(it).shouldBeNull() }
    }
}
