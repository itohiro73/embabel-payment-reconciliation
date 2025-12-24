package com.example.reconciliation.shell.service

import com.example.reconciliation.core.ReconciliationCore
import com.example.reconciliation.domain.model.BankStatement
import com.example.reconciliation.domain.snapshot.ReconciliationEvent
import com.example.reconciliation.domain.snapshot.ReconciliationSnapshot
import com.example.reconciliation.domain.snapshot.ValidationFailureReason
import com.example.reconciliation.edge.agent.BankStatementParserAgent
import com.example.reconciliation.edge.matcher.SimpleReconciliationMatcher
import com.example.reconciliation.shell.effect.EffectExecutor
import com.example.reconciliation.shell.snapshot.SnapshotManager
import org.slf4j.LoggerFactory
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Transactional
import java.time.Instant

/**
 * 消込サービス（Shell層）
 *
 * Phase 1: ルールベースマッチャーを使用
 * Phase 2: Session 2.1 - パース処理のみEmbabel Agentに移行
 * Phase 2: Session 2.2 - 完全なEmbabel Agent統合
 *
 * 責務:
 * - Edge層（Matcher/Agent）の呼び出し
 * - Core層（純粋関数）による検証
 * - スナップショット管理
 * - イベント永続化
 */
@Service
@Transactional
class ReconciliationService(
    private val matcher: SimpleReconciliationMatcher,
    private val snapshotManager: SnapshotManager,
    private val effectExecutor: EffectExecutor
) {
    // Embabel BankStatementParserAgentを注入（Phase 2.1）
    @Autowired(required = false)
    private var parserAgent: BankStatementParserAgent? = null

    private val logger = LoggerFactory.getLogger(ReconciliationService::class.java)

    /**
     * 銀行振込明細を解析して消込提案を生成
     *
     * @param statements 銀行振込明細のリスト
     * @param executeEffects 検証成功時に副作用（DB更新）を実行するか
     * @return ReconciliationSnapshot - 処理結果のスナップショット
     */
    fun analyzeAndReconcile(
        statements: List<String>,
        executeEffects: Boolean = false
    ): ReconciliationSnapshot {
        logger.info("消込処理開始: {} 件の明細", statements.size)

        // 1. スナップショット作成（入力の不変化）
        val inputData = statements.joinToString("\n")
        val baseSnapshot = snapshotManager.createSnapshot(inputData, "bank-statements")

        logger.info("スナップショット作成: ${baseSnapshot.id}")

        // 2. 各明細を処理
        val events = statements.mapIndexed { index, text ->
            processStatement(text, baseSnapshot.id, index)
        }

        // 3. ReconciliationSnapshot作成
        val reconciliationSnapshot = ReconciliationSnapshot(
            id = baseSnapshot.id,
            inputPayload = inputData,
            events = events,
            createdAt = baseSnapshot.createdAt
        )

        // 4. 基底Snapshotを保存
        snapshotManager.saveSnapshot(baseSnapshot)

        // 5. 副作用の実行（オプション）
        if (executeEffects) {
            events.forEach { event ->
                when (event) {
                    is ReconciliationEvent.Reconciled,
                    is ReconciliationEvent.PartiallyReconciled -> {
                        val result = effectExecutor.execute(event)
                        logger.info("副作用実行結果: {}", result)
                    }
                    else -> {
                        logger.debug("イベント {} は副作用なし", event::class.simpleName)
                    }
                }
            }
        }

        logger.info("消込処理完了: ${events.size} 件のイベント生成")
        return reconciliationSnapshot
    }

    /**
     * 1つの銀行明細を処理
     *
     * 処理優先度:
     * 1. BankStatementParserAgent + Matcher（Phase 2.1）- パースのみAgent
     * 2. SimpleReconciliationMatcher（Phase 1）- ルールベース
     *
     * @param text 明細テキスト
     * @param snapshotId スナップショットID
     * @param lineNumber 行番号（ログ用）
     * @return ReconciliationEvent - 処理結果イベント
     */
    private fun processStatement(
        text: String,
        snapshotId: String,
        lineNumber: Int
    ): ReconciliationEvent {
        logger.debug("明細 {} を処理中: {}", lineNumber, text)

        return try {
            // Phase 2.1: BankStatementParserAgent + Matcher
            if (parserAgent != null) {
                logger.info("Using BankStatementParserAgent (Phase 2.1)")
                return processWithParserAgent(text, snapshotId, lineNumber)
            }

            // Phase 1: フォールバック - ルールベースマッチャー
            logger.warn("No Embabel Agent available, using rule-based matcher (Phase 1)")
            processWithMatcher(text, snapshotId, lineNumber)

        } catch (e: IllegalArgumentException) {
            logger.error("明細 {} のパースエラー: {}", lineNumber, e.message)
            ReconciliationEvent.ValidationFailed(
                invoiceId = "N/A",
                bankStatementId = "parse-error-$lineNumber",
                reason = ValidationFailureReason.INSUFFICIENT_INFORMATION,
                details = "パースエラー: ${e.message}"
            )
        } catch (e: Exception) {
            logger.error("明細 {} の処理中に予期しないエラー: {}", lineNumber, e.message, e)
            ReconciliationEvent.ValidationFailed(
                invoiceId = "N/A",
                bankStatementId = "error-$lineNumber",
                reason = ValidationFailureReason.INSUFFICIENT_INFORMATION,
                details = "処理エラー: ${e.message}"
            )
        }
    }

    /**
     * BankStatementParserAgent（Phase 2.1）を使用した処理
     */
    private fun processWithParserAgent(
        text: String,
        snapshotId: String,
        lineNumber: Int
    ): ReconciliationEvent {
        // 1. 明細パース（Embabel Agent）
        val bankStatement = parserAgent!!.parseBankStatement(text)
        logger.debug("パース成功: {}, ¥{}", bankStatement.payerName, bankStatement.amount)

        // 2-4. 顧客検索、候補絞り込み、提案生成（ルールベース）
        return processMatchingPhase(bankStatement, snapshotId, lineNumber)
    }

    /**
     * SimpleReconciliationMatcher（Phase 1）を使用した処理
     */
    private fun processWithMatcher(
        text: String,
        snapshotId: String,
        lineNumber: Int
    ): ReconciliationEvent {
        // 1. 明細パース（ルールベース）
        val bankStatement = matcher.parseBankStatement(text)
        logger.debug("パース成功: {}, ¥{}", bankStatement.payerName, bankStatement.amount)

        // 2-4. 顧客検索、候補絞り込み、提案生成
        return processMatchingPhase(bankStatement, snapshotId, lineNumber)
    }

    /**
     * マッチング処理フェーズ（顧客検索、候補絞り込み、提案生成、検証）
     */
    private fun processMatchingPhase(
        bankStatement: BankStatement,
        snapshotId: String,
        lineNumber: Int
    ): ReconciliationEvent {
        // 2. 顧客検索
        val customer = matcher.findMatchingCustomer(bankStatement.payerName)
        logger.debug("顧客検索結果: {}", customer?.name ?: "見つからず")

        // 3. 候補請求書の絞り込み
        val candidates = matcher.findCandidateInvoices(bankStatement, customer)
        logger.debug("候補請求書: {} 件", candidates.size)

        // 4. マッチング提案生成
        val proposalOutput = matcher.generateMatchProposal(
            bankStatement,
            candidates,
            customer
        )

        logger.debug("提案生成: confidence={}, reasoning={}",
            proposalOutput.result?.confidence,
            proposalOutput.provenance.rawResponse
        )

        // 提案がない場合
        val proposal = proposalOutput.result
        if (proposal == null) {
            return ReconciliationEvent.ValidationFailed(
                invoiceId = "N/A",
                bankStatementId = bankStatement.id,
                reason = ValidationFailureReason.INSUFFICIENT_INFORMATION,
                details = proposalOutput.provenance.rawResponse
            )
        }

        // === Core層（決定論的検証） ===
        val reconciledAt = Instant.now()
        val event = ReconciliationCore.calculateReconciliation(
            proposal = proposal,
            snapshotId = snapshotId,
            reconciledAt = reconciledAt
        )

        logger.info("明細 {} 処理完了: {}", lineNumber, event::class.simpleName)
        return event
    }
}
