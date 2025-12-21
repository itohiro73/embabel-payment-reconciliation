package com.example.reconciliation.domain.snapshot

import com.example.reconciliation.domain.model.Invoice
import kotlinx.serialization.Serializable
import java.math.BigDecimal
import java.time.Instant

/**
 * 消込イベント（Core層からの出力）
 *
 * sealed classで消込処理の結果を型安全に表現
 */
@Serializable
sealed class ReconciliationEvent {

    /**
     * 消込成功
     */
    @Serializable
    data class Reconciled(
        val invoiceId: String,
        val bankStatementId: String,
        @Serializable(with = com.example.reconciliation.domain.model.BigDecimalSerializer::class)
        val amount: BigDecimal,
        @Serializable(with = com.example.reconciliation.domain.proposal.InstantSerializer::class)
        val reconciledAt: Instant,
        val snapshotId: String
    ) : ReconciliationEvent()

    /**
     * 消込失敗（不変条件違反）
     */
    @Serializable
    data class ValidationFailed(
        val invoiceId: String,
        val bankStatementId: String,
        val reason: ValidationFailureReason,
        val details: String
    ) : ReconciliationEvent()

    /**
     * 部分消込（金額不一致だが許容範囲内）
     */
    @Serializable
    data class PartiallyReconciled(
        val invoiceId: String,
        val bankStatementId: String,
        @Serializable(with = com.example.reconciliation.domain.model.BigDecimalSerializer::class)
        val expectedAmount: BigDecimal,
        @Serializable(with = com.example.reconciliation.domain.model.BigDecimalSerializer::class)
        val actualAmount: BigDecimal,
        @Serializable(with = com.example.reconciliation.domain.model.BigDecimalSerializer::class)
        val difference: BigDecimal,
        @Serializable(with = com.example.reconciliation.domain.proposal.InstantSerializer::class)
        val reconciledAt: Instant,
        val snapshotId: String
    ) : ReconciliationEvent()
}

@Serializable
enum class ValidationFailureReason {
    INVOICE_NOT_UNPAID,
    AMOUNT_MISMATCH,
    INVOICE_NOT_FOUND,
    DUPLICATE_RECONCILIATION,
    INSUFFICIENT_INFORMATION
}
