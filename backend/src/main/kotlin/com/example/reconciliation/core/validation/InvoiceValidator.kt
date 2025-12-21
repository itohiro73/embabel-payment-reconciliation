package com.example.reconciliation.core.validation

import arrow.core.Either
import arrow.core.left
import arrow.core.right
import com.example.reconciliation.domain.model.Invoice
import com.example.reconciliation.domain.model.InvoiceStatus

/**
 * 請求書状態の検証（純粋関数）
 *
 * Constraint: I/O禁止、すべて引数で受け取る
 */
object InvoiceValidator {

    /**
     * 請求書が消込可能な状態かを検証
     *
     * @param invoice 検証対象の請求書
     * @return Either<ValidationError, Invoice> - 成功時は請求書、失敗時はエラー
     */
    fun validateInvoiceForReconciliation(invoice: Invoice): Either<ValidationError, Invoice> {
        return when {
            invoice.status != InvoiceStatus.UNPAID -> {
                ValidationError.InvoiceNotUnpaid(
                    invoiceId = invoice.id,
                    currentStatus = invoice.status,
                    message = "Invoice ${invoice.invoiceNumber} is ${invoice.status}, not UNPAID"
                ).left()
            }
            else -> invoice.right()
        }
    }

    /**
     * 請求書が存在するかを検証（Nullチェック）
     *
     * @param invoice 検証対象の請求書（nullable）
     * @param invoiceId 請求書ID（エラーメッセージ用）
     * @return Either<ValidationError, Invoice> - 成功時は請求書、失敗時はエラー
     */
    fun validateInvoiceExists(invoice: Invoice?, invoiceId: String): Either<ValidationError, Invoice> {
        return invoice?.right() ?: ValidationError.InvoiceNotFound(
            invoiceId = invoiceId,
            message = "Invoice with id $invoiceId not found"
        ).left()
    }
}

/**
 * 検証エラーの型定義
 */
sealed class ValidationError {
    abstract val message: String

    data class InvoiceNotUnpaid(
        val invoiceId: String,
        val currentStatus: InvoiceStatus,
        override val message: String
    ) : ValidationError()

    data class InvoiceNotFound(
        val invoiceId: String,
        override val message: String
    ) : ValidationError()

    data class AmountMismatch(
        val invoiceId: String,
        val expected: String,
        val actual: String,
        val difference: String,
        override val message: String
    ) : ValidationError()

    data class InsufficientInformation(
        val field: String,
        override val message: String
    ) : ValidationError()
}
