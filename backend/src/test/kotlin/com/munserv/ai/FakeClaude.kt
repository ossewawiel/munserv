package com.munserv.ai

import com.sun.net.httpserver.HttpExchange
import com.sun.net.httpserver.HttpServer
import tools.jackson.module.kotlin.jacksonObjectMapper
import java.net.InetAddress
import java.net.InetSocketAddress
import java.time.Duration
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.Executors

/** A request as the fake service got it. Header names are lower case. */
data class FakeRequest(
    val method: String,
    val path: String,
    val headers: Map<String, String>,
    val body: String,
)

/** What the fake service says to `POST /v1/messages`. */
data class FakeResponse(
    val status: Int = OK,
    val answer: String = """{"looks_right":true}""",
    val stopReason: String = "end_turn",
    val inputTokens: Long = 1200,
    val outputTokens: Long = 34,
    val delay: Duration = Duration.ZERO,
) {
    companion object {
        const val OK = 200
    }
}

/** Stands in for Anthropic's API on a free port of this machine, so a test spends nothing. */
class FakeClaude : AutoCloseable {
    private val mapper = jacksonObjectMapper()
    private val received = CopyOnWriteArrayList<FakeRequest>()
    private val executor = Executors.newCachedThreadPool()
    private val server = HttpServer.create(InetSocketAddress(InetAddress.getLoopbackAddress(), 0), 0)

    @Volatile
    private var response = FakeResponse()

    init {
        server.createContext("/") { handle(it) }
        server.executor = executor
        server.start()
    }

    val baseUrl: String get() = "http://${server.address.hostString}:${server.address.port}"

    val requests: List<FakeRequest> get() = received.toList()

    fun answerWith(next: FakeResponse) {
        response = next
    }

    fun reset() {
        received.clear()
        response = FakeResponse()
    }

    override fun close() {
        server.stop(0)
        executor.shutdownNow()
    }

    private fun handle(exchange: HttpExchange) {
        exchange.use {
            val request =
                FakeRequest(
                    method = it.requestMethod,
                    path = it.requestURI.path,
                    headers = it.requestHeaders.entries.associate { (name, values) -> name.lowercase() to values.joinToString() },
                    body = it.requestBody.readBytes().decodeToString(),
                )
            received.add(request)
            val next = response
            Thread.sleep(next.delay.toMillis())
            val known = request.method == "POST" && request.path == "/v1/messages"
            val status = if (known) next.status else NOT_FOUND
            val body = mapper.writeValueAsBytes(if (status == FakeResponse.OK) message(next) else error())
            it.responseHeaders.add("Content-Type", "application/json")
            it.sendResponseHeaders(status, body.size.toLong())
            it.responseBody.write(body)
        }
    }

    private fun message(next: FakeResponse): Map<String, Any?> =
        mapOf(
            "id" to "msg_fake",
            "type" to "message",
            "role" to "assistant",
            "model" to "claude-fake",
            "content" to listOf(mapOf("type" to "text", "text" to next.answer)),
            "stop_reason" to next.stopReason,
            "stop_sequence" to null,
            "usage" to mapOf("input_tokens" to next.inputTokens, "output_tokens" to next.outputTokens),
        )

    private fun error(): Map<String, Any> =
        mapOf("type" to "error", "error" to mapOf("type" to "fake_error", "message" to "The fake service says no"))

    private companion object {
        const val NOT_FOUND = 404
    }
}
