package com.munserv.photos.service

import com.munserv.shared.security.AdminActor
import com.munserv.shared.types.AdminId
import com.munserv.shared.types.MemberId
import io.kotest.matchers.shouldBe
import org.junit.jupiter.api.Test

class PhotoActorTest {
    @Test
    fun `should carry the admin actor an admin photo actor wraps`() {
        val actor = AdminActor.Administrator(AdminId.generate())

        PhotoActor.Admin(actor).actor shouldBe actor
    }

    @Test
    fun `should equal another admin photo actor when it wraps the same admin actor`() {
        val actor = AdminActor.Administrator(AdminId.generate())

        PhotoActor.Admin(actor) shouldBe PhotoActor.Admin(actor)
    }

    @Test
    fun `should carry the member id a member photo actor wraps`() {
        val id = MemberId.generate()

        PhotoActor.Member(id).id shouldBe id
    }
}
