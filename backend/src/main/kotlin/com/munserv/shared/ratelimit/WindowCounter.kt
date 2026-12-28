package com.munserv.shared.ratelimit

import java.time.Clock
import java.time.Duration
import java.time.Instant
import java.util.concurrent.ConcurrentHashMap

private const val DEFAULT_SWEEP_ABOVE = 10_000
private const val MILLIS_PER_SECOND = 1_000L

/**
 * Counts per key in fixed windows: a window starts with the first take and is not extended.
 * Held in memory, which is enough for a deployment with one backend (ADR 008).
 */
class WindowCounter(
    private val window: Duration,
    private val clock: Clock,
    private val sweepAbove: Int = DEFAULT_SWEEP_ABOVE,
) {
    private data class Window(
        val count: Int,
        val endsAt: Instant,
    )

    private val windows = ConcurrentHashMap<String, Window>()

    val size: Int get() = windows.size

    /** Adds one to the key and returns the new count, in one atomic step. */
    fun take(key: String): Int {
        val now = clock.instant()
        if (windows.size > sweepAbove) windows.values.removeIf { !it.endsAt.isAfter(now) }
        val taken =
            windows.compute(key) { _, current ->
                if (current == null || !current.endsAt.isAfter(now)) {
                    Window(1, now.plus(window))
                } else {
                    current.copy(count = current.count + 1)
                }
            }
        return requireNotNull(taken).count
    }

    fun giveBack(key: String) {
        windows.computeIfPresent(key) { _, current ->
            current.copy(count = current.count - 1).takeIf { it.count > 0 }
        }
    }

    fun clear(key: String) {
        windows.remove(key)
    }

    /** Whole seconds until the window of the key ends, rounded up and at least one. */
    fun secondsLeft(key: String): Long {
        val endsAt = windows[key]?.endsAt ?: return 1
        val millis = Duration.between(clock.instant(), endsAt).toMillis()
        return ((millis + MILLIS_PER_SECOND - 1) / MILLIS_PER_SECOND).coerceAtLeast(1)
    }
}
