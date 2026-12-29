package com.munserv.privacy.service

import com.munserv.privacy.config.PrivacyNoticeProperties
import com.munserv.privacy.domain.NoticeLanguage
import io.kotest.assertions.throwables.shouldThrow
import io.kotest.matchers.shouldBe
import io.kotest.matchers.string.shouldContain
import io.kotest.matchers.string.shouldNotContain
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.io.TempDir
import org.springframework.core.io.DefaultResourceLoader
import java.nio.file.Path
import kotlin.io.path.deleteExisting
import kotlin.io.path.writeBytes
import kotlin.io.path.writeText

class PrivacyNoticeServiceTest {
    @TempDir
    private lateinit var folder: Path

    @BeforeEach
    fun writeGoodFiles() {
        folder.resolve("version.txt").writeText("2027-01\n")
        NoticeLanguage.entries.forEach {
            folder.resolve("${it.wire}.txt").writeText("# Title ${it.wire}\n## Heading\nText ê.\n")
        }
    }

    private fun serviceFor(location: String) = PrivacyNoticeService(PrivacyNoticeProperties(location), DefaultResourceLoader())

    private fun startFailure() = shouldThrow<IllegalStateException> { serviceFor(folder.toUri().toString()) }.message.orEmpty()

    @Test
    fun `should serve the files of the pod folder when it is set`() {
        val service = serviceFor(folder.toUri().toString().removeSuffix("/"))

        service.currentVersion.value shouldBe "2027-01"
        NoticeLanguage.entries.forEach {
            service.current(it).title shouldBe "Title ${it.wire}"
            service
                .current(it)
                .sections
                .single()
                .text shouldBe "Text ê."
        }
    }

    @Test
    fun `should stop the start and name the file when a file is missing`() {
        listOf("version.txt", "en.txt", "af.txt", "zu.txt").forEach { name ->
            writeGoodFiles()
            folder.resolve(name).deleteExisting()

            startFailure() shouldContain "$name is missing"
        }
    }

    @Test
    fun `should stop the start and name the file when a file is empty`() {
        folder.resolve("af.txt").writeText("")

        startFailure() shouldContain "af.txt is malformed: it has no title"
    }

    @Test
    fun `should stop the start and name the file when the version is malformed`() {
        folder.resolve("version.txt").writeText("version one")

        startFailure() shouldContain "version.txt is malformed"
    }

    @Test
    fun `should stop the start and name the file when a file is not UTF-8`() {
        folder.resolve("zu.txt").writeBytes("# Title\n## Heading\nTe\u00ea.\n".toByteArray(Charsets.ISO_8859_1))

        startFailure() shouldContain "zu.txt cannot be read as UTF-8"
    }

    @Test
    fun `should stop the start when the languages differ in their number of sections`() {
        folder.resolve("zu.txt").writeText("# Title\n## One\nText.\n## Two\nText.\n")

        startFailure() shouldContain "zu.txt has 2 sections"
    }

    @Test
    fun `should ship a placeholder that says so in each language`() {
        val service = serviceFor("classpath:/privacy-notice/")
        val words = mapOf(NoticeLanguage.EN to "placeholder", NoticeLanguage.AF to "plekhouer", NoticeLanguage.ZU to "isibambi ndawo")

        service.currentVersion.value shouldBe "placeholder-1"
        words.forEach { (language, word) ->
            val notice = service.current(language)
            notice.title shouldContain word
            notice.sections.single().text shouldContain word
            notice.toString() shouldNotContain "South Africa"
        }
    }
}
