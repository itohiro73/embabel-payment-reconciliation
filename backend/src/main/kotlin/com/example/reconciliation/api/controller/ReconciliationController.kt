package com.example.reconciliation.api.controller

import com.example.reconciliation.api.dto.*
import com.example.reconciliation.domain.snapshot.ReconciliationEvent
import com.example.reconciliation.shell.service.ReconciliationService
import org.slf4j.LoggerFactory
import org.springframework.http.HttpStatus
import org.springframework.http.ResponseEntity
import org.springframework.web.bind.annotation.*
import java.time.Instant

/**
 * 消込API Controller（Phase 1: ルールベース実装）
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
     * 銀行振込明細を解析し、消込提案を生成
     */
    @PostMapping("/analyze")
    fun analyzeAndReconcile(
        @RequestBody request: ReconciliationRequestDto
    ): ResponseEntity<ReconciliationResponseDto> {
        // 改行で明細を分割
        val statements = request.rawBankStatements.lines()
            .map { it.trim() }
            .filter { it.isNotBlank() }

        logger.info("消込リクエスト受信: {} 行の明細", statements.size)

        return try {
            // Shell層のサービスを呼び出し
            val snapshot = reconciliationService.analyzeAndReconcile(
                statements = statements,
                executeEffects = false // APIでは副作用を実行しない（手動承認フロー）
            )

            // ReconciliationSnapshotをDTOに変換
            val proposals = snapshot.events.mapIndexed { index, event ->
                eventToProposalDto(event, index)
            }

            // サマリー計算
            val summary = SummaryDto(
                total = snapshot.events.size,
                reconciled = snapshot.events.count { it is ReconciliationEvent.Reconciled },
                partiallyReconciled = snapshot.events.count { it is ReconciliationEvent.PartiallyReconciled },
                failed = snapshot.events.count { it is ReconciliationEvent.ValidationFailed }
            )

            val response = ReconciliationResponseDto(
                snapshotId = snapshot.id,
                proposals = proposals,
                summary = summary,
                createdAt = snapshot.createdAt
            )

            logger.info("消込完了: スナップショット {} 生成 (成功: {}, 部分: {}, 失敗: {})",
                snapshot.id, summary.reconciled, summary.partiallyReconciled, summary.failed)
            ResponseEntity.ok(response)

        } catch (e: Exception) {
            logger.error("消込処理失敗", e)
            ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR).build()
        }
    }

    /**
     * ReconciliationEventをProposalDtoに変換
     */
    private fun eventToProposalDto(event: ReconciliationEvent, index: Int): ProposalDto {
        return when (event) {
            is ReconciliationEvent.Reconciled -> ProposalDto(
                id = "proposal-$index",
                invoiceId = event.invoiceId,
                invoiceNumber = event.invoiceId,
                bankStatementId = event.bankStatementId,
                payerName = "Unknown", // TODO: BankStatementから取得
                amount = event.amount.toString(),
                confidence = 1.0,
                reasoning = "完全一致",
                status = ProposalStatus.RECONCILED
            )
            is ReconciliationEvent.PartiallyReconciled -> ProposalDto(
                id = "proposal-$index",
                invoiceId = event.invoiceId,
                invoiceNumber = event.invoiceId,
                bankStatementId = event.bankStatementId,
                payerName = "Unknown",
                amount = event.actualAmount.toString(),
                confidence = 0.85,
                reasoning = "金額差: ¥${event.difference}（期待: ¥${event.expectedAmount}）",
                status = ProposalStatus.PARTIALLY_RECONCILED
            )
            is ReconciliationEvent.ValidationFailed -> ProposalDto(
                id = "proposal-$index",
                invoiceId = event.invoiceId,
                invoiceNumber = event.invoiceId,
                bankStatementId = event.bankStatementId,
                payerName = "Unknown",
                amount = "0",
                confidence = 0.0,
                reasoning = "${event.reason}: ${event.details}",
                status = ProposalStatus.FAILED
            )
        }
    }

    /**
     * GET /api/reconciliation/proposals/{snapshotId}
     *
     * TODO: Embabel統合後に実装
     */
    @GetMapping("/proposals/{snapshotId}")
    fun getProposalBySnapshot(
        @PathVariable snapshotId: String
    ): ResponseEntity<SnapshotDetailDto> {
        logger.info("Fetching snapshot: $snapshotId (mock implementation)")
        return ResponseEntity.notFound().build()
    }

    /**
     * GET /api/reconciliation/health
     *
     * ヘルスチェック
     */
    @GetMapping("/health")
    fun health(): ResponseEntity<Map<String, String>> {
        return ResponseEntity.ok(mapOf(
            "status" to "healthy",
            "version" to "0.1.0-SNAPSHOT",
            "embabel" to "pending integration"
        ))
    }
}

data class SnapshotDetailDto(
    val snapshotId: String,
    val payload: String,
    val contentType: String,
    val createdAt: java.time.Instant
)
