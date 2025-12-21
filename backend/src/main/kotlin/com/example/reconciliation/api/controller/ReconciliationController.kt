package com.example.reconciliation.api.controller

import com.example.reconciliation.api.dto.*
import com.example.reconciliation.domain.snapshot.ReconciliationEvent
import com.example.reconciliation.shell.service.ReconciliationService
import org.slf4j.LoggerFactory
import org.springframework.http.HttpStatus
import org.springframework.http.ResponseEntity
import org.springframework.web.bind.annotation.*

/**
 * 消込API Controller
 */
@RestController
@RequestMapping("/api/reconciliation")
@CrossOrigin(origins = ["http://localhost:3000"])
class ReconciliationController(
    private val reconciliationService: ReconciliationService
) {
    private val logger = LoggerFactory.getLogger(ReconciliationController::class.java)

    /**
     * POST /api/reconciliation/analyze
     *
     * 振込明細を解析してマッチング提案を生成し、消込を実行
     */
    @PostMapping("/analyze")
    fun analyzeAndReconcile(
        @RequestBody request: ReconciliationRequestDto
    ): ResponseEntity<ReconciliationResponseDto> {
        logger.info("Received reconciliation request")

        return try {
            val result = reconciliationService.executeReconciliation(request.rawBankStatements)

            val response = ReconciliationResponseDto(
                snapshotId = result.snapshot.id,
                proposals = result.proposals.zip(result.events).map { (proposal, event) ->
                    ProposalDto(
                        id = proposal.invoice.id,
                        invoiceId = proposal.invoice.id,
                        invoiceNumber = proposal.invoice.invoiceNumber,
                        bankStatementId = proposal.bankStatement.id,
                        payerName = proposal.bankStatement.payerName,
                        amount = proposal.bankStatement.amount.toPlainString(),
                        confidence = proposal.confidence,
                        reasoning = proposal.reasoning,
                        status = mapEventToStatus(event)
                    )
                },
                summary = SummaryDto(
                    total = result.events.size,
                    reconciled = result.getSuccessCount(),
                    partiallyReconciled = result.getPartialCount(),
                    failed = result.getFailureCount()
                ),
                createdAt = result.snapshot.createdAt
            )

            ResponseEntity.ok(response)
        } catch (e: Exception) {
            logger.error("Reconciliation failed", e)
            ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR).build()
        }
    }

    /**
     * GET /api/reconciliation/proposals/{snapshotId}
     *
     * スナップショットIDから過去の消込結果を取得
     */
    @GetMapping("/proposals/{snapshotId}")
    fun getProposalBySnapshot(
        @PathVariable snapshotId: String
    ): ResponseEntity<SnapshotDetailDto> {
        logger.info("Fetching snapshot: $snapshotId")

        val snapshot = reconciliationService.getReconciliationBySnapshotId(snapshotId)

        return if (snapshot != null) {
            val response = SnapshotDetailDto(
                snapshotId = snapshot.id,
                payload = snapshot.payload,
                contentType = snapshot.contentType,
                createdAt = snapshot.createdAt
            )
            ResponseEntity.ok(response)
        } else {
            ResponseEntity.notFound().build()
        }
    }

    /**
     * GET /api/reconciliation/health
     *
     * ヘルスチェック
     */
    @GetMapping("/health")
    fun health(): ResponseEntity<Map<String, String>> {
        return ResponseEntity.ok(mapOf("status" to "healthy"))
    }

    private fun mapEventToStatus(event: ReconciliationEvent): ProposalStatus {
        return when (event) {
            is ReconciliationEvent.Reconciled -> ProposalStatus.RECONCILED
            is ReconciliationEvent.PartiallyReconciled -> ProposalStatus.PARTIALLY_RECONCILED
            is ReconciliationEvent.ValidationFailed -> ProposalStatus.FAILED
        }
    }
}

data class SnapshotDetailDto(
    val snapshotId: String,
    val payload: String,
    val contentType: String,
    val createdAt: java.time.Instant
)
