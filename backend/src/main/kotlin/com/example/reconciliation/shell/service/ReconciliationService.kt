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

    // Embabel ReconciliationAgentを注入（Phase 2.2.3-A）
    @Autowired(required = false)
    private var reconciliationAgent: com.example.reconciliation.edge.agent.ReconciliationAgent? = null

    // Embabel AgentInvocationServiceを注入（Phase 2.2.3-B）
    @Autowired(required = false)
    private var agentInvocationService: AgentInvocationService? = null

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
     * 1. GOAP auto-chaining（Phase 2.2.3-B）- AgentInvocationによる自動Action連携
     * 2. ReconciliationAgent（Phase 2.2.3-A）- 段階的Action呼び出し
     * 3. BankStatementParserAgent + Matcher（Phase 2.1）- パースのみAgent
     * 4. SimpleReconciliationMatcher（Phase 1）- ルールベース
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
            // Phase 2.2.3-B: GOAP auto-chaining (実験的)
            // AgentInvocationを使い、入力（String）と出力型（MatchProposal）だけを指定
            // Embabel GOAPが自動的に必要なAction chainを実行することを期待
            if (agentInvocationService != null) {
                logger.info("🔬 Attempting GOAP auto-chaining (Phase 2.2.3-B experimental)")
                return processWithGoapAgent(text, snapshotId, lineNumber)
            }

            // Phase 2.2.3-A: ReconciliationAgent (段階的Action呼び出し)
            if (reconciliationAgent != null) {
                logger.info("Using ReconciliationAgent with sequential actions (Phase 2.2.3-A)")
                return processWithReconciliationAgent(text, snapshotId, lineNumber)
            }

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
     * GOAP auto-chaining（Phase 2.2.3-B 実験的）
     *
     * AgentInvocation経由でMatchProposalを要求するだけで、
     * Embabel GOAPが自動的に必要なAction chainを実行することを期待:
     * String → parseBankStatement → BankStatement
     *        → findMatchingCustomer → Customer
     *        → findCandidateInvoices → List<Invoice>
     *        → generateMatchProposal → MatchProposal
     *
     * この実験により、GOAPの真の力（自動Action計画・実行）を検証
     */
    private fun processWithGoapAgent(
        text: String,
        snapshotId: String,
        lineNumber: Int
    ): ReconciliationEvent {
        logger.info("🚀 GOAP Experiment: Requesting MatchProposal for text: {}", text)

        try {
            // GOAPに丸投げ: 入力（String）と出力型（MatchProposal）だけを指定
            // Embabel GOAPが必要なActionを自動的に発見・実行することを期待
            val proposal = agentInvocationService!!.invokeAgent(
                input = text,
                outputClass = com.example.reconciliation.domain.proposal.MatchProposal::class.java
            )

            logger.info("✅ GOAP Success: Received proposal for invoice {}", proposal.invoice.invoiceNumber)

            // === Core層（決定論的検証） ===
            val reconciledAt = Instant.now()
            val event = ReconciliationCore.calculateReconciliation(
                proposal = proposal,
                snapshotId = snapshotId,
                reconciledAt = reconciledAt
            )

            logger.info("明細 {} 処理完了 (Phase 2.2.3-B GOAP): {}", lineNumber, event::class.simpleName)
            return event

        } catch (e: Exception) {
            logger.error("❌ GOAP Failed: {}", e.message, e)
            logger.warn("Falling back to sequential actions (Phase 2.2.3-A)")

            // GOAPが失敗した場合は、段階的呼び出しにフォールバック
            return processWithReconciliationAgent(text, snapshotId, lineNumber)
        }
    }

    /**
     * ReconciliationAgent（Phase 2.2.3-A）を使用した処理
     *
     * 全4つのActionを段階的に呼び出し:
     * 1. parseBankStatement - 明細パース
     * 2. findMatchingCustomer - 顧客検索
     * 3. findCandidateInvoices - 候補絞り込み
     * 4. generateMatchProposal - 提案生成
     */
    private fun processWithReconciliationAgent(
        text: String,
        snapshotId: String,
        lineNumber: Int
    ): ReconciliationEvent {
        // Action 1: 明細パース
        val bankStatement = reconciliationAgent!!.parseBankStatement(text)
        logger.debug("Action 1 完了: payerName={}, amount={}", bankStatement.payerName, bankStatement.amount)

        // Action 2: 顧客検索
        val customer = reconciliationAgent!!.findMatchingCustomer(bankStatement.payerName)
        logger.debug("Action 2 完了: customer={}", customer?.name ?: "見つからず")

        // Action 3: 候補請求書の絞り込み
        val candidates = reconciliationAgent!!.findCandidateInvoices(bankStatement, customer)
        logger.debug("Action 3 完了: {} 件の候補", candidates.size)

        // Action 4: マッチング提案生成
        val proposal = reconciliationAgent!!.generateMatchProposal(bankStatement, customer, candidates)
        logger.debug("Action 4 完了: proposal={}", proposal?.invoice?.invoiceNumber ?: "null")

        // 提案がない場合
        if (proposal == null) {
            return ReconciliationEvent.ValidationFailed(
                invoiceId = "N/A",
                bankStatementId = bankStatement.id,
                reason = ValidationFailureReason.INSUFFICIENT_INFORMATION,
                details = "ReconciliationAgent could not generate a match proposal"
            )
        }

        // === Core層（決定論的検証） ===
        val reconciledAt = Instant.now()
        val event = ReconciliationCore.calculateReconciliation(
            proposal = proposal,
            snapshotId = snapshotId,
            reconciledAt = reconciledAt
        )

        logger.info("明細 {} 処理完了 (Phase 2.2.3-A): {}", lineNumber, event::class.simpleName)
        return event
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
