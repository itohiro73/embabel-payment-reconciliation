package com.example.reconciliation.domain.model

import kotlinx.serialization.Serializable
import java.math.BigDecimal
import java.time.LocalDate

/**
 * 請求書エンティティ
 *
 * 不変条件:
 * - UNPAID状態の請求書のみ消込可能
 * - amountは正の値
 */
@Serializable
data class Invoice(
    val id: String,
    val invoiceNumber: String,
    val customerId: String,
    @Serializable(with = BigDecimalSerializer::class)
    val amount: BigDecimal,
    val status: InvoiceStatus,
    @Serializable(with = LocalDateSerializer::class)
    val issueDate: LocalDate,
    @Serializable(with = LocalDateSerializer::class)
    val dueDate: LocalDate,
    val description: String? = null
) {
    init {
        require(amount > BigDecimal.ZERO) { "Invoice amount must be positive" }
    }
}

@Serializable
enum class InvoiceStatus {
    UNPAID,
    PAID,
    CANCELLED,
    OVERDUE
}
