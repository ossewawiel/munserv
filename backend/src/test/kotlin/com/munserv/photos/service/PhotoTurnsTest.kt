package com.munserv.photos.service

import io.kotest.matchers.booleans.shouldBeTrue
import io.kotest.matchers.nulls.shouldBeNull
import io.kotest.matchers.shouldBe
import org.junit.jupiter.api.Test
import java.time.Duration
import java.util.concurrent.Callable
import java.util.concurrent.CountDownLatch
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger

/** Runs [block] while both turns are taken. */
fun <T : Any> PhotoTurns.whileFull(block: () -> T): T {
    val wait = Duration.ofSeconds(1)
    return requireNotNull(take(wait) { requireNotNull(take(wait, block)) })
}

class PhotoTurnsTest {
    private val turns = PhotoTurns()
    private val short = Duration.ofMillis(100)
    private val long = Duration.ofSeconds(10)

    @Test
    fun `should give the answer of the work`() {
        turns.take(short) { "done" } shouldBe "done"
    }

    @Test
    fun `should give a third caller nothing after its wait when two turns are taken`() {
        turns.whileFull {
            val started = System.nanoTime()

            turns.take(short) { "done" }.shouldBeNull()

            (System.nanoTime() - started >= short.toNanos()).shouldBeTrue()
        }
    }

    @Test
    fun `should give a waiting caller its turn when one comes free`() {
        val taken = CountDownLatch(2)
        val release = CountDownLatch(1)
        Executors.newFixedThreadPool(3).use { pool ->
            repeat(2) {
                pool.submit {
                    turns.take(long) {
                        taken.countDown()
                        release.await(10, TimeUnit.SECONDS)
                    }
                }
            }
            taken.await(10, TimeUnit.SECONDS).shouldBeTrue()
            val third = pool.submit(Callable { turns.take(long) { "done" } })
            Thread.sleep(short.toMillis())
            third.isDone shouldBe false

            release.countDown()

            third.get(10, TimeUnit.SECONDS) shouldBe "done"
        }
    }

    @Test
    fun `should never run more than two works at the same moment`() {
        val now = AtomicInteger()
        val most = AtomicInteger()
        val work = {
            most.accumulateAndGet(now.incrementAndGet(), ::maxOf)
            Thread.sleep(short.toMillis())
            now.decrementAndGet()
        }

        val answers =
            Executors.newFixedThreadPool(6).use { pool ->
                pool.invokeAll(List(6) { Callable { turns.take(long, work) } }).map { it.get() }
            }

        answers.count { it != null } shouldBe 6
        most.get() shouldBe 2
    }

    @Test
    fun `should free the turn when the work throws`() {
        repeat(3) { runCatching { turns.take<String>(short) { error("broken") } } }

        turns.whileFull { "done" } shouldBe "done"
    }

    @Test
    fun `should give nothing and keep the interrupted flag when the thread is interrupted`() {
        Thread.currentThread().interrupt()

        val answer = turns.take(long) { "done" }

        Thread.interrupted().shouldBeTrue()
        answer.shouldBeNull()
    }
}
