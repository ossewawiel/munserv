package com.munserv.ai.service

import com.munserv.ai.config.AiProperties
import com.munserv.ai.domain.AiAdvisor
import com.munserv.ai.domain.AiCallId
import com.munserv.ai.domain.AiCallResult
import com.munserv.ai.domain.AiHelper
import com.munserv.ai.domain.AiKey
import com.munserv.ai.domain.AiKeyTestResult
import com.munserv.ai.domain.AiOffReason
import com.munserv.ai.domain.AiQuestion
import com.munserv.ai.domain.AiReply
import com.munserv.ai.domain.AiUsage
import com.munserv.ai.domain.CallOverLimit
import com.munserv.ai.domain.SealedBytes
import com.munserv.ai.repository.AiAccountRepository
import com.munserv.ai.repository.AiCallRepository
import com.munserv.pod.service.PodService
import com.munserv.shared.types.PodId
import org.springframework.stereotype.Service
import org.springframework.transaction.PlatformTransactionManager
import org.springframework.transaction.TransactionDefinition
import org.springframework.transaction.annotation.Propagation
import org.springframework.transaction.annotation.Transactional
import org.springframework.transaction.support.TransactionTemplate
import java.time.Clock
import java.time.Instant

/** What a helper gets back for its question. */
sealed interface AiOutcome {
    data class Answer(
        val json: String,
        val model: String,
    ) : AiOutcome

    /** The service declined, or cut the answer off. */
    data object NoAnswer : AiOutcome

    /** The helpers are off or paused. */
    data class NotAsked(
        val reason: AiOffReason,
    ) : AiOutcome

    /** The service did not answer this time. */
    data object TryLater : AiOutcome
}

private class ReadableKey(
    val key: AiKey,
    val sealed: SealedBytes,
)

private sealed interface Sent {
    data object LimitReached : Sent

    data class Replied(
        val reply: AiReply,
    ) : Sent
}

/**
 * The one way to the AI service. It sets the highest cost of a call aside before the call goes out,
 * so that calls at the same moment cannot pass the daily limit, and it makes one try.
 */
@Service
class AiCalls(
    private val accounts: AiAccountRepository,
    private val ledger: AiCallRepository,
    private val helpersState: AiHelpersStateReader,
    private val cipher: KeyCipher,
    private val advisor: AiAdvisor,
    private val properties: AiProperties,
    private val podService: PodService,
    transactionManager: PlatformTransactionManager,
    private val clock: Clock,
) {
    private val ownTransaction =
        TransactionTemplate(transactionManager).apply {
            propagationBehavior = TransactionDefinition.PROPAGATION_REQUIRES_NEW
        }

    // No transaction, and so no lock, is held while the service answers
    @Transactional(propagation = Propagation.NOT_SUPPORTED)
    fun ask(
        helper: AiHelper,
        question: AiQuestion,
    ): AiOutcome {
        val podId = podService.currentPodId() ?: return AiOutcome.NotAsked(AiOffReason.NO_KEY)
        helpersState.stateOf(podId).reason?.let { return AiOutcome.NotAsked(it) }
        val key = readableKey(podId) ?: return AiOutcome.NotAsked(AiOffReason.NO_KEY)
        return when (val sent = send(podId, key, helper, question)) {
            is Sent.LimitReached -> AiOutcome.NotAsked(AiOffReason.LIMIT_REACHED)
            is Sent.Replied -> outcomeOf(sent.reply, question.model)
        }
    }

    /**
     * Asks for one word. It holds no data, so it goes out whatever the privacy notice says,
     * and also with a key that was refused.
     */
    @Transactional(propagation = Propagation.NOT_SUPPORTED)
    fun testKey(podId: PodId): AiKeyTestResult {
        val key = readableKey(podId) ?: return noKeyResult(podId)
        return when (val sent = send(podId, key, AiHelper.KEY_TEST, testQuestion())) {
            is Sent.LimitReached -> {
                AiKeyTestResult.LIMIT_REACHED
            }

            is Sent.Replied -> {
                val result = testResultOf(sent.reply)
                if (result == AiKeyTestResult.WORKS) accounts.setKeyRefused(podId, key.sealed, null)
                result
            }
        }
    }

    private fun noKeyResult(podId: PodId): AiKeyTestResult =
        if (accounts.find(podId).key == null) AiKeyTestResult.NO_KEY else AiKeyTestResult.KEY_UNREADABLE

    private fun readableKey(podId: PodId): ReadableKey? {
        val sealed = accounts.find(podId).key?.sealed ?: return null
        return when (val result = cipher.decrypt(sealed, podId)) {
            is DecryptResult.Decrypted -> ReadableKey(result.key, sealed)
            is DecryptResult.NoSecret, is DecryptResult.Unreadable -> null
        }
    }

    private fun send(
        podId: PodId,
        key: ReadableKey,
        helper: AiHelper,
        question: AiQuestion,
    ): Sent {
        // A model without a price cannot be held to the limit
        val model = properties.models[question.model] ?: return Sent.Replied(AiReply.Failed(mayCost = false))
        val price = AiPrice(model)
        val callId = setAside(podId, helper, question.model, price.highestCostNanoUsd(question)) ?: return Sent.LimitReached
        val reply = advisor.ask(key.key, question)
        settle(podId, key.sealed, callId, price, reply)
        return Sent.Replied(reply)
    }

    /**
     * Null when the limit has no room. The lock on the account makes calls take their turn here.
     * A test of the key asks for little, so one that does not fit says nothing about the helpers.
     */
    private fun setAside(
        podId: PodId,
        helper: AiHelper,
        model: String,
        highestNanoUsd: Long,
    ): AiCallId? =
        ownTransaction.execute<AiCallId?> {
            val limit = accounts.lockDailyLimit(podId)
            val day = helpersState.today(podId)
            if (limit == null || ledger.spentNanoUsd(podId, day) + highestNanoUsd > limit.nanoUsd) {
                if (helper != AiHelper.KEY_TEST) accounts.saveOverLimit(podId, CallOverLimit(day, highestNanoUsd))
                null
            } else {
                ledger.setAside(podId, helper, model, day, highestNanoUsd)
            }
        }

    private fun settle(
        podId: PodId,
        key: SealedBytes,
        callId: AiCallId,
        price: AiPrice,
        reply: AiReply,
    ) {
        ownTransaction.executeWithoutResult {
            when (reply) {
                is AiReply.Answer -> {
                    settleUsage(callId, AiCallResult.ANSWER, price, reply.usage)
                }

                is AiReply.NoAnswer -> {
                    settleUsage(callId, AiCallResult.NO_ANSWER, price, reply.usage)
                }

                is AiReply.KeyRefused -> {
                    ledger.settle(callId, AiCallResult.KEY_REFUSED, 0, null)
                    accounts.setKeyRefused(podId, key, Instant.now(clock))
                }

                is AiReply.NoCredit -> {
                    ledger.settle(callId, AiCallResult.NO_CREDIT, 0, null)
                }

                is AiReply.Busy -> {
                    ledger.settle(callId, AiCallResult.BUSY, 0, null)
                }

                is AiReply.Failed -> {
                    ledger.settle(callId, AiCallResult.FAILED, if (reply.mayCost) null else 0, null)
                }
            }
        }
    }

    private fun settleUsage(
        callId: AiCallId,
        result: AiCallResult,
        price: AiPrice,
        usage: AiUsage,
    ) = ledger.settle(callId, result, price.costNanoUsd(usage), usage)

    private fun outcomeOf(
        reply: AiReply,
        model: String,
    ): AiOutcome =
        when (reply) {
            is AiReply.Answer -> AiOutcome.Answer(reply.json, model)
            is AiReply.NoAnswer -> AiOutcome.NoAnswer
            is AiReply.KeyRefused -> AiOutcome.NotAsked(AiOffReason.KEY_REFUSED)
            is AiReply.NoCredit, is AiReply.Busy, is AiReply.Failed -> AiOutcome.TryLater
        }

    private fun testResultOf(reply: AiReply): AiKeyTestResult =
        when (reply) {
            is AiReply.Answer, is AiReply.NoAnswer -> AiKeyTestResult.WORKS
            is AiReply.KeyRefused -> AiKeyTestResult.REFUSED
            is AiReply.NoCredit -> AiKeyTestResult.NO_CREDIT
            is AiReply.Busy, is AiReply.Failed -> AiKeyTestResult.UNREACHABLE
        }

    private fun testQuestion(): AiQuestion {
        val settings = properties.helpers.photoCheck
        return AiQuestion(
            model = settings.model,
            instructions = "Answer with one word.",
            pictures = emptyList(),
            text = "Say yes.",
            answerSchema = TEST_SCHEMA,
            maxAnswerTokens = TEST_ANSWER_TOKENS,
            timeout = settings.timeout,
        )
    }

    private companion object {
        const val TEST_ANSWER_TOKENS = 20
        val TEST_SCHEMA: Map<String, Any> =
            mapOf(
                "type" to "object",
                "properties" to mapOf("word" to mapOf("type" to "string")),
                "required" to listOf("word"),
                "additionalProperties" to false,
            )
    }
}
