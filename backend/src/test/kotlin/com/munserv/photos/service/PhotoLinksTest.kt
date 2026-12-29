package com.munserv.photos.service

import com.munserv.shared.config.PublicAddressProperties
import io.kotest.matchers.shouldBe
import org.junit.jupiter.api.Test

class PhotoLinksTest {
    @Test
    fun `should link to the file under uploads at the public address`() {
        val links = PhotoLinks(PublicAddressProperties("https://ward42.example.org"))

        links.linkTo("pothole-1.jpg") shouldBe "https://ward42.example.org/uploads/pothole-1.jpg"
    }

    @Test
    fun `should not double the slash when the public address ends in one`() {
        val links = PhotoLinks(PublicAddressProperties("https://ward42.example.org/"))

        links.linkTo("pothole-1.jpg") shouldBe "https://ward42.example.org/uploads/pothole-1.jpg"
    }
}
