package com.munserv.ai

import ch.qos.logback.classic.Level
import ch.qos.logback.classic.Logger
import ch.qos.logback.classic.spi.ILoggingEvent
import ch.qos.logback.classic.spi.ThrowableProxyUtil
import ch.qos.logback.core.read.ListAppender
import org.slf4j.LoggerFactory

/** Keeps every log line of every logger, down to [level]. */
class LogCapture(
    level: Level = Level.TRACE,
) : AutoCloseable {
    private val root = LoggerFactory.getLogger(org.slf4j.Logger.ROOT_LOGGER_NAME) as Logger
    private val previous = root.level
    private val appender = ListAppender<ILoggingEvent>().apply { start() }

    init {
        root.level = level
        root.addAppender(appender)
    }

    fun text(): String =
        appender.list.toList().joinToString("\n") { event ->
            event.formattedMessage + event.throwableProxy?.let { ThrowableProxyUtil.asString(it) }.orEmpty()
        }

    override fun close() {
        root.detachAppender(appender)
        root.level = previous
    }
}
