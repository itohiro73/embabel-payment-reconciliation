package com.example.reconciliation.shell.effect

import com.example.reconciliation.domain.model.InvoiceStatus
import com.example.reconciliation.domain.snapshot.ReconciliationEvent
import com.example.reconciliation.shell.repository.InvoiceRepository
import org.slf4j.LoggerFactory
import org.springframework.stereotype.Component
import org.springframework.transaction.annotation.Transactional

/**
 * Effect Executor (Shell層)
 *
 * Core層から返されたReconciliationEventに基づいて、
 * DBの更新やイベント発行などの副作用（Effect）を実行する
 *
 * Constraint: ビジネスロジックの判定は行わず、Coreの指示に従うのみ
 */
@Component
class EffectExecutor(
    private val invoiceRepository: InvoiceRepository
) {
    private val logger = LoggerFactory.getLogger(EffectExecutor::class.java)

    /**
     * ReconciliationEventに基づいて副作用を実行
     *
     * @param event Core層から返されたイベント
     * @return 実行結果のサマリー
     */
    @Transactional
    fun execute(event: ReconciliationEvent): EffectResult {
        return when (event) {
            is ReconciliationEvent.Reconciled -> {
                executeReconciled(event)
            }
            is ReconciliationEvent.PartiallyReconciled -> {
                executePartiallyReconciled(event)
            }
            is ReconciliationEvent.ValidationFailed -> {
                executeValidationFailed(event)
            }
        }
    }

    /**
     * 完全消込の実行
     */
    private fun executeReconciled(event: ReconciliationEvent.Reconciled): EffectResult {
        logger.info("Executing reconciliation: invoiceId=${event.invoiceId}, amount=${event.amount}")

        // 請求書ステータスをPAIDに更新
        val updatedInvoice = invoiceRepository.updateStatus(event.invoiceId, InvoiceStatus.PAID)

        return if (updatedInvoice != null) {
            logger.info("Invoice ${event.invoiceId} marked as PAID")
            EffectResult.Success(
                message = "Invoice ${event.invoiceId} successfully reconciled with amount ${event.amount}",
                updatedInvoiceIds = listOf(event.invoiceId)
            )
        } else {
            logger.error("Failed to update invoice ${event.invoiceId}")
            EffectResult.Failure(
                message = "Failed to update invoice ${event.invoiceId}",
                reason = "Invoice not found or update failed"
            )
        }
    }

    /**
     * 部分消込の実行
     */
    private fun executePartiallyReconciled(event: ReconciliationEvent.PartiallyReconciled): EffectResult {
        logger.info(
            "Executing partial reconciliation: invoiceId=${event.invoiceId}, " +
                "expected=${event.expectedAmount}, actual=${event.actualAmount}, diff=${event.difference}"
        )

        // 部分消込でもPAIDにマーク（ビジネス要件による）
        val updatedInvoice = invoiceRepository.updateStatus(event.invoiceId, InvoiceStatus.PAID)

        return if (updatedInvoice != null) {
            logger.warn(
                "Invoice ${event.invoiceId} partially reconciled. " +
                    "Difference: ${event.difference}"
            )
            EffectResult.PartialSuccess(
                message = "Invoice ${event.invoiceId} partially reconciled. " +
                    "Expected: ${event.expectedAmount}, Actual: ${event.actualAmount}, " +
                    "Difference: ${event.difference}",
                updatedInvoiceIds = listOf(event.invoiceId),
                warnings = listOf("Amount difference: ${event.difference}")
            )
        } else {
            logger.error("Failed to update invoice ${event.invoiceId}")
            EffectResult.Failure(
                message = "Failed to update invoice ${event.invoiceId}",
                reason = "Invoice not found or update failed"
            )
        }
    }

    /**
     * 検証失敗時の処理（副作用なし、ログのみ）
     */
    private fun executeValidationFailed(event: ReconciliationEvent.ValidationFailed): EffectResult {
        logger.warn(
            "Reconciliation validation failed: invoiceId=${event.invoiceId}, " +
                "reason=${event.reason}, details=${event.details}"
        )

        return EffectResult.Failure(
            message = "Validation failed for invoice ${event.invoiceId}",
            reason = "${event.reason}: ${event.details}"
        )
    }
}

/**
 * Effect実行結果
 */
sealed class EffectResult {
    data class Success(
        val message: String,
        val updatedInvoiceIds: List<String>
    ) : EffectResult()

    data class PartialSuccess(
        val message: String,
        val updatedInvoiceIds: List<String>,
        val warnings: List<String>
    ) : EffectResult()

    data class Failure(
        val message: String,
        val reason: String
    ) : EffectResult()
}
