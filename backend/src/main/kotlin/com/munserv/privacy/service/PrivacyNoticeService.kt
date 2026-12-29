package com.munserv.privacy.service

import com.munserv.privacy.config.PrivacyNoticeProperties
import com.munserv.privacy.domain.NoticeLanguage
import com.munserv.privacy.domain.NoticeParseResult
import com.munserv.privacy.domain.NoticeVersion
import com.munserv.privacy.domain.PrivacyNotice
import com.munserv.privacy.domain.parsePrivacyNotice
import org.springframework.core.io.ResourceLoader
import org.springframework.stereotype.Service
import java.nio.ByteBuffer

private const val VERSION_FILE = "version.txt"

/** Reads the notice once, at the start; a bad file stops the start and the message names it. */
@Service
class PrivacyNoticeService(
    properties: PrivacyNoticeProperties,
    private val resourceLoader: ResourceLoader,
) {
    private val folder = properties.location.removeSuffix("/") + "/"

    val currentVersion: NoticeVersion = readVersion()

    private val notices: Map<NoticeLanguage, PrivacyNotice> = readNotices()

    fun current(language: NoticeLanguage): PrivacyNotice = notices.getValue(language)

    private fun readVersion(): NoticeVersion =
        checkNotNull(NoticeVersion.parse(read(VERSION_FILE).removePrefix("\uFEFF").trim())) {
            "${describe(VERSION_FILE)} is malformed: it must hold 1 to 40 letters, digits, dots or hyphens"
        }

    private fun readNotices(): Map<NoticeLanguage, PrivacyNotice> {
        val read = NoticeLanguage.entries.associateWith(::readNotice)
        val expected = read.getValue(NoticeLanguage.EN).sections.size
        read.forEach { (language, notice) ->
            check(notice.sections.size == expected) {
                "${describe(fileOf(language))} has ${notice.sections.size} sections, " +
                    "but ${fileOf(NoticeLanguage.EN)} has $expected"
            }
        }
        return read
    }

    private fun readNotice(language: NoticeLanguage): PrivacyNotice {
        val name = fileOf(language)
        return when (val result = parsePrivacyNotice(currentVersion, language, read(name))) {
            is NoticeParseResult.Success -> result.notice
            is NoticeParseResult.Malformed -> error("${describe(name)} is malformed: ${result.reason}")
        }
    }

    private fun read(name: String): String {
        val resource = resourceLoader.getResource(folder + name)
        check(resource.exists()) { "${describe(name)} is missing" }
        return runCatching {
            // A new decoder refuses bytes that are not UTF-8 instead of replacing them.
            val bytes = resource.inputStream.use { it.readBytes() }
            Charsets.UTF_8
                .newDecoder()
                .decode(ByteBuffer.wrap(bytes))
                .toString()
        }.getOrElse { throw IllegalStateException("${describe(name)} cannot be read as UTF-8", it) }
    }

    private fun fileOf(language: NoticeLanguage) = "${language.wire}.txt"

    private fun describe(name: String) = "Privacy notice file $folder$name"
}
