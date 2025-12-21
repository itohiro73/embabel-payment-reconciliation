package com.example.reconciliation.core

import arrow.core.Either
import arrow.core.flatMap
import com.example.reconciliation.core.validation.*
import com.example.reconciliation.domain.model.Invoice
import com.example.reconciliation.domain.proposal.MatchProposal
import com.example.reconciliation.domain.snapshot.ReconciliationEvent
import com.example.reconciliation.domain.snapshot.ValidationFailureReason
import java.math.BigDecimal
import java.time.Instant

/**
 * 消込処理の純粋関数コア
 *
 * Constraint:
 * - I/O一切禁止（DB、API、ログ、時刻取得など）
 * - すべてのデータを引数で受け取る
 * - 純粋関数のみ
 * - 副作用なし
 */
object ReconciliationCore {

    /**
     * マッチング提案を検証
     *
     * @param proposal マッチング提案
     * @param tolerance 許容誤差（デフォルト: 1,000円）
     * @return Either<ValidationError, MatchProposal> - 検証済みの提案 or エラー
     */
    fun validateMatch(
        proposal: MatchProposal,
        tolerance: BigDecimal = AmountValidator.DEFAULT_TOLERANCE
    ): Either<ValidationError, MatchProposal> {
        return InvoiceValidator.validateInvoiceForReconciliation(proposal.invoice)
            .flatMap { validInvoice ->
                AmountValidator.validateWithTolerance(
                    expected = validInvoice.amount,
                    actual = proposal.bankStatement.amount,
                    tolerance = tolerance
                ).map { proposal }
            }
    }

    /**
     * 消込イベントを計算（純粋関数）
     *
     * @param proposal 検証済みのマッチング提案
     * @param snapshotId スナップショットID
     * @param reconciledAt 消込日時（引数で受け取る - I/O禁止のため）
     * @param tolerance 許容誤差
     * @return ReconciliationEvent - 消込イベント
     */
    fun calculateReconciliation(
        proposal: MatchProposal,
        snapshotId: String,
        reconciledAt: Instant,
        tolerance: BigDecimal = AmountValidator.DEFAULT_TOLERANCE
    ): ReconciliationEvent {
        // 検証を実行
        val validationResult = validateMatch(proposal, tolerance)

        return validationResult.fold(
            ifLeft = { error ->
                // 検証失敗
                mapValidationErrorToEvent(
                    error = error,
                    invoiceId = proposal.invoice.id,
                    bankStatementId = proposal.bankStatement.id
                )
            },
            ifRight = { validProposal ->
                // 検証成功 - 金額チェック
                val amountMatchResult = AmountValidator.validateWithTolerance(
                    expected = validProposal.invoice.amount,
                    actual = validProposal.bankStatement.amount,
                    tolerance = tolerance
                )

                amountMatchResult.fold(
                    ifLeft = { error ->
                        mapValidationErrorToEvent(
                            error = error,
                            invoiceId = proposal.invoice.id,
                            bankStatementId = proposal.bankStatement.id
                        )
                    },
                    ifRight = { matchResult ->
                        when (matchResult) {
                            is AmountMatchResult.ExactMatch -> {
                                ReconciliationEvent.Reconciled(
                                    invoiceId = validProposal.invoice.id,
                                    bankStatementId = validProposal.bankStatement.id,
                                    amount = matchResult.amount,
                                    reconciledAt = reconciledAt,
                                    snapshotId = snapshotId
                                )
                            }
                            is AmountMatchResult.WithinTolerance -> {
                                ReconciliationEvent.PartiallyReconciled(
                                    invoiceId = validProposal.invoice.id,
                                    bankStatementId = validProposal.bankStatement.id,
                                    expectedAmount = matchResult.expected,
                                    actualAmount = matchResult.actual,
                                    difference = matchResult.difference,
                                    reconciledAt = reconciledAt,
                                    snapshotId = snapshotId
                                )
                            }
                        }
                    }
                )
            }
        )
    }

    /**
     * ValidationErrorをReconciliationEventにマッピング（純粋関数）
     */
    private fun mapValidationErrorToEvent(
        error: ValidationError,
        invoiceId: String,
        bankStatementId: String
    ): ReconciliationEvent.ValidationFailed {
        return when (error) {
            is ValidationError.InvoiceNotUnpaid -> {
                ReconciliationEvent.ValidationFailed(
                    invoiceId = invoiceId,
                    bankStatementId = bankStatementId,
                    reason = ValidationFailureReason.INVOICE_NOT_UNPAID,
                    details = error.message
                )
            }
            is ValidationError.AmountMismatch -> {
                ReconciliationEvent.ValidationFailed(
                    invoiceId = invoiceId,
                    bankStatementId = bankStatementId,
                    reason = ValidationFailureReason.AMOUNT_MISMATCH,
                    details = error.message
                )
            }
            is ValidationError.InvoiceNotFound -> {
                ReconciliationEvent.ValidationFailed(
                    invoiceId = invoiceId,
                    bankStatementId = bankStatementId,
                    reason = ValidationFailureReason.INVOICE_NOT_FOUND,
                    details = error.message
                )
            }
            is ValidationError.InsufficientInformation -> {
                ReconciliationEvent.ValidationFailed(
                    invoiceId = invoiceId,
                    bankStatementId = bankStatementId,
                    reason = ValidationFailureReason.INSUFFICIENT_INFORMATION,
                    details = error.message
                )
            }
        }
    }
}
