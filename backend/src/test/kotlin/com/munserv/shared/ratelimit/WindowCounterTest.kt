package com.munserv.shared.ratelimit

import io.kotest.matchers.shouldBe
import org.junit.jupiter.api.Test
import java.time.Clock
import java.time.Duration
import java.time.Instant
import java.time.ZoneId
import java.time.ZoneOffset

class WindowCounterTest {
    private class MovableClock(
        var now: Instant = Instant.parse("2026-01-01T00:00:00Z"),
    ) : Clock() {
        override fun instant(): Instant = now

        override fun getZone(): ZoneId = ZoneOffset.UTC

        override fun withZone(zone: ZoneId): Clock = this

        fun advance(duration: Duration) {
            now = now.plus(duration)
        }
    }

    private val clock = MovableClock()
    private val counter = WindowCounter(Duration.ofMinutes(15), clock, sweepAbove = 2)

    @Test
    fun `should count up within one window`() {
        counter.take("a") shouldBe 1
        clock.advance(Duration.ofMinutes(14))
        counter.take("a") shouldBe 2
    }

    @Test
    fun `should start again when the window ends`() {
        repeat(3) { counter.take("a") }
        clock.advance(Duration.ofMinutes(15))

        counter.take("a") shouldBe 1
    }

    @Test
    fun `should count each key on its own`() {
        counter.take("a")

        counter.take("b") shouldBe 1
    }

    @Test
    fun `should forget a key that is cleared`() {
        repeat(3) { counter.take("a") }
        counter.clear("a")

        counter.take("a") shouldBe 1
    }

    @Test
    fun `should give one take back`() {
        repeat(3) { counter.take("a") }
        counter.giveBack("a")

        counter.take("a") shouldBe 3
    }

    @Test
    fun `should tell the seconds left in the window, rounded up`() {
        counter.take("a")
        clock.advance(Duration.ofMillis(60_500))

        counter.secondsLeft("a") shouldBe 840
    }

    @Test
    fun `should drop expired keys once the map holds more than the threshold`() {
        counter.take("a")
        counter.take("b")
        counter.take("c")
        clock.advance(Duration.ofMinutes(16))
        counter.take("d")

        counter.size shouldBe 1
    }
}
