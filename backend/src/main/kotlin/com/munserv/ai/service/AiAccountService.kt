package com.munserv.ai.service

import com.munserv.admin.domain.Admin
import com.munserv.admin.domain.AdminRole
import com.munserv.admin.repository.AdminRepository
import com.munserv.ai.domain.AiAccount
import com.munserv.ai.domain.AiKey
import com.munserv.ai.domain.AiKeyState
import com.munserv.ai.domain.AiKeyTestResult
import com.munserv.ai.domain.DailyAiLimit
import com.munserv.ai.domain.StoredAiKey
import com.munserv.ai.repository.AiAccountRepository
import com.munserv.audit.domain.AuditAction
import com.munserv.audit.service.AuditService
import com.munserv.shared.types.AdminId
import com.munserv.shared.types.PodId
import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Transactional
import java.math.BigDecimal
import java.time.Clock
import java.time.Instant

/** What the pod chief may know of the AI account. */
data class AiAccountView(
    val keyState: AiKeyState,
    val lastFour: String?,
    val savedAt: Instant?,
    val canSaveKey: Boolean,
    val dailyLimit: DailyAiLimit,
    val spentTodayNanoUsd: Long,
    val helpers: AiHelpersState,
)

sealed interface AiAccountResult {
    data class Tested(
        val result: AiKeyTestResult,
    ) : AiAccountResult

    data class Success(
        val account: AiAccountView,
    ) : AiAccountResult

    data class ValidationError(
        val field: String,
        val message: String,
    ) : AiAccountResult

    data object SecretMissing : AiAccountResult

    data object NotAllowed : AiAccountResult
}

/** The pod's AI account. Only the pod chief reads or changes it; a support grant is no pod chief. */
@Service
class AiAccountService(
    private val accounts: AiAccountRepository,
    private val cipher: KeyCipher,
    private val adminRepository: AdminRepository,
    private val auditService: AuditService,
    private val clock: Clock,
    private val helpersState: AiHelpersStateReader,
    private val calls: AiCalls,
) {
    fun account(actor: AdminId): AiAccountResult = asPodChief(actor) { _, podId -> success(podId) }

    @Transactional
    fun saveKey(
        actor: AdminId,
        input: String,
    ): AiAccountResult =
        asPodChief(actor) { admin, podId ->
            val key = AiKey.parse(input) ?: return@asPodChief AiAccountResult.ValidationError("key", BAD_KEY)
            when (val result = cipher.encrypt(key, podId)) {
                is EncryptResult.NoSecret -> {
                    AiAccountResult.SecretMissing
                }

                is EncryptResult.Encrypted -> {
                    accounts.saveKey(podId, StoredAiKey(result.sealed, key.lastFour, Instant.now(clock)))
                    auditService.logAiAccountChange(AuditAction.AI_KEY_SAVED, admin.email, podId)
                    success(podId)
                }
            }
        }

    @Transactional
    fun removeKey(actor: AdminId): AiAccountResult =
        asPodChief(actor) { admin, podId ->
            if (accounts.find(podId).key != null) {
                accounts.removeKey(podId)
                auditService.logAiAccountChange(AuditAction.AI_KEY_REMOVED, admin.email, podId)
            }
            success(podId)
        }

    @Transactional
    fun setDailyLimit(
        actor: AdminId,
        usd: BigDecimal,
    ): AiAccountResult =
        asPodChief(actor) { admin, podId ->
            val limit = DailyAiLimit.of(usd) ?: return@asPodChief AiAccountResult.ValidationError("dailyLimitUsd", BAD_LIMIT)
            val previous = accounts.find(podId).dailyLimit
            accounts.saveDailyLimit(podId, limit)
            auditService.logAiAccountChange(
                AuditAction.AI_LIMIT_CHANGED,
                admin.email,
                podId,
                mapOf(
                    "oldDailyLimitUsd" to previous.toUsd().toPlainString(),
                    "newDailyLimitUsd" to limit.toUsd().toPlainString(),
                ),
            )
            success(podId)
        }

    // Not one transaction: none may be open while the service answers
    fun testKey(actor: AdminId): AiAccountResult =
        asPodChief(actor) { admin, podId ->
            val result = calls.testKey(podId)
            auditService.logAiAccountChange(AuditAction.AI_KEY_TESTED, admin.email, podId, mapOf("result" to result.wireValue))
            AiAccountResult.Tested(result)
        }

    private fun asPodChief(
        actor: AdminId,
        action: (Admin, PodId) -> AiAccountResult,
    ): AiAccountResult {
        val admin = adminRepository.findById(actor)
        val podId = admin?.podId
        if (admin == null || podId == null || admin.role != AdminRole.POD_CHIEF) return AiAccountResult.NotAllowed
        return action(admin, podId)
    }

    private fun success(podId: PodId): AiAccountResult = AiAccountResult.Success(viewOf(accounts.find(podId)))

    private fun viewOf(account: AiAccount): AiAccountView =
        AiAccountView(
            keyState = helpersState.keyState(account),
            lastFour = account.key?.lastFour,
            savedAt = account.key?.savedAt,
            canSaveKey = cipher.hasSecret,
            dailyLimit = account.dailyLimit,
            spentTodayNanoUsd = helpersState.spentTodayNanoUsd(account.podId),
            helpers = helpersState.stateOf(account.podId),
        )

    private companion object {
        const val BAD_KEY = "An AI key starts with sk-ant-, has 20 to 300 characters and no space"
        const val BAD_LIMIT = "The daily limit is from 0.10 to 100.00 US dollars, in whole cents"
    }
}
