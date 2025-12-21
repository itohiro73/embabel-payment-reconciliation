package com.example.reconciliation.domain.proposal

import com.example.reconciliation.domain.model.BankStatement
import com.example.reconciliation.domain.model.Invoice
import kotlinx.serialization.Serializable

/**
 * マッチング提案（Edge層からの出力）
 *
 * confidence: マッチング確信度 (0.0 ~ 1.0)
 * reasoning: なぜこのペアをマッチングしたかの説明
 */
@Serializable
data class MatchProposal(
    val bankStatement: BankStatement,
    val invoice: Invoice,
    val confidence: Double,
    val reasoning: String
) {
    init {
        require(confidence in 0.0..1.0) { "Confidence must be between 0.0 and 1.0" }
    }
}
