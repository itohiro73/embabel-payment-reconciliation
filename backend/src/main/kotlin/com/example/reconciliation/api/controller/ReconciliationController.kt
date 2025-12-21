package com.example.reconciliation.api.controller

import com.example.reconciliation.api.dto.*
import org.slf4j.LoggerFactory
import org.springframework.http.HttpStatus
import org.springframework.http.ResponseEntity
import org.springframework.web.bind.annotation.*
import java.time.Instant

/**
 * 消込API Controller（簡略版 - Embabel統合前）
 */
@RestController
@RequestMapping("/api/reconciliation")
@CrossOrigin(origins = ["http://localhost:3000"])
class ReconciliationController {
    private val logger = LoggerFactory.getLogger(ReconciliationController::class.java)

    /**
     * POST /api/reconciliation/analyze
     *
     * TODO: Embabel統合後に実装
     */
    @PostMapping("/analyze")
    fun analyzeAndReconcile(
        @RequestBody request: ReconciliationRequestDto
    ): ResponseEntity<ReconciliationResponseDto> {
        logger.info("Received reconciliation request (mock implementation)")

        return try {
            // モックレスポンス
            val response = ReconciliationResponseDto(
                snapshotId = "mock-snapshot-id",
                proposals = emptyList(),
                summary = SummaryDto(
                    total = 0,
                    reconciled = 0,
                    partiallyReconciled = 0,
                    failed = 0
                ),
                createdAt = Instant.now()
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
