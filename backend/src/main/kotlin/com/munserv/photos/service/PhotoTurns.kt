package com.munserv.photos.service

import org.springframework.stereotype.Component
import java.time.Duration
import java.util.concurrent.Semaphore
import java.util.concurrent.TimeUnit

/** Lets only a few photos be decoded at the same moment. Everything that decodes shares the one bean. */
@Component
class PhotoTurns {
    private val turns = Semaphore(AT_ONCE, true)

    /** Runs [work] in a turn. Null when none came free within [wait], or the thread was interrupted. */
    fun <T : Any> take(
        wait: Duration,
        work: () -> T,
    ): T? {
        if (!acquired(wait)) return null
        return try {
            work()
        } finally {
            turns.release()
        }
    }

    private fun acquired(wait: Duration): Boolean =
        try {
            turns.tryAcquire(wait.toMillis(), TimeUnit.MILLISECONDS)
        } catch (e: InterruptedException) {
            Thread.currentThread().interrupt()
            false
        }

    private companion object {
        // Two photos of the most expensive kind still fit in a heap of 1 GB
        const val AT_ONCE = 2
    }
}
