package com.example.reconciliation.api.dto

import com.example.reconciliation.domain.proposal.MatchProposal
import com.example.reconciliation.domain.snapshot.ReconciliationEvent
import com.fasterxml.jackson.annotation.JsonProperty
import java.time.Instant

/**
 * 消込レスポンスDTO
 */
data class ReconciliationResponseDto(
    @JsonProperty("snapshotId")
    val snapshotId: String,

    @JsonProperty("proposals")
    val proposals: List<ProposalDto>,

    @JsonProperty("summary")
    val summary: SummaryDto,

    @JsonProperty("createdAt")
    val createdAt: Instant
)

data class ProposalDto(
    @JsonProperty("id")
    val id: String,

    @JsonProperty("invoiceId")
    val invoiceId: String,

    @JsonProperty("invoiceNumber")
    val invoiceNumber: String,

    @JsonProperty("bankStatementId")
    val bankStatementId: String,

    @JsonProperty("payerName")
    val payerName: String,

    @JsonProperty("amount")
    val amount: String,

    @JsonProperty("confidence")
    val confidence: Double,

    @JsonProperty("reasoning")
    val reasoning: String,

    @JsonProperty("status")
    val status: ProposalStatus
)

enum class ProposalStatus {
    RECONCILED,
    PARTIALLY_RECONCILED,
    FAILED
}

data class SummaryDto(
    @JsonProperty("total")
    val total: Int,

    @JsonProperty("reconciled")
    val reconciled: Int,

    @JsonProperty("partiallyReconciled")
    val partiallyReconciled: Int,

    @JsonProperty("failed")
    val failed: Int
)
