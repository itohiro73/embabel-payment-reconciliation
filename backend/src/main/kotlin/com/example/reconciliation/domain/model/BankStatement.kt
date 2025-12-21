package com.example.reconciliation.domain.model

import kotlinx.serialization.Serializable
import java.math.BigDecimal
import java.time.LocalDate

/**
 * 銀行振込明細
 *
 * rawText: ユーザーが貼り付けた元のテキスト（証跡用）
 * payerName: LLMが抽出した振込依頼人名（非正規化）
 */
@Serializable
data class BankStatement(
    val id: String,
    @Serializable(with = BigDecimalSerializer::class)
    val amount: BigDecimal,
    val payerName: String,
    @Serializable(with = LocalDateSerializer::class)
    val transferDate: LocalDate,
    val rawText: String
) {
    init {
        require(amount > BigDecimal.ZERO) { "Bank statement amount must be positive" }
        require(payerName.isNotBlank()) { "Payer name must not be blank" }
    }
}
