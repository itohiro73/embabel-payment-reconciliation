package com.example.reconciliation.shell.service

import com.embabel.agent.AgentPlatform
import com.example.reconciliation.core.ReconciliationCore
import com.example.reconciliation.domain.proposal.EdgeOutput
import com.example.reconciliation.domain.proposal.MatchProposal
import com.example.reconciliation.domain.snapshot.ReconciliationEvent
import com.example.reconciliation.domain.snapshot.Snapshot
import com.example.reconciliation.edge.agents.ReconciliationAgent
import com.example.reconciliation.shell.effect.EffectExecutor
import com.example.reconciliation.shell.effect.EffectResult
import com.example.reconciliation.shell.snapshot.SnapshotManager
import org.slf4j.LoggerFactory
import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Transactional
import java.time.Instant

/**
 * 消込サービス（Shell層のオーケストレーター）
 *
 * 三層アーキテクチャの接合点:
 * 1. Edge層（Embabel）から非決定論的な提案を取得
 * 2. Snapshotとして安定化
 * 3. Core層で検証
 * 4. Effect Executorで副作用実行
 */
@Service
class ReconciliationService(
    private val agentPlatform: AgentPlatform,
    private val snapshotManager: SnapshotManager,
    private val effectExecutor: EffectExecutor
) {
    private val logger = LoggerFactory.getLogger(ReconciliationService::class.java)

    /**
     * 消込処理の全体ワークフロー
     *
     * @param rawBankStatements 振込明細の生テキスト
     * @return 処理結果
     */
    @Transactional
    fun executeReconciliation(rawBankStatements: String): ReconciliationResult {
        logger.info("Starting reconciliation workflow")

        // Step 1: Edge層 - Embabelエージェントで提案生成
        val edgeOutput = runEdgeAgent(rawBankStatements)

        // Step 2: Shell層 - スナップショットとして安定化
        val snapshot = stabilizeEdgeOutput(edgeOutput)

        // Step 3: Core層 - ビジネスロジック検証と消込イベント生成
        val events = validateAndGenerateEvents(edgeOutput.result, snapshot.id)

        // Step 4: Shell層 - Effect実行（DB更新）
        val effectResults = executeEffects(events)

        logger.info("Reconciliation workflow completed. ${events.size} events processed.")

        return ReconciliationResult(
            snapshot = snapshot,
            proposals = edgeOutput.result,
            events = events,
            effectResults = effectResults
        )
    }

    /**
     * Step 1: Edge層でマッチング提案を生成
     */
    private fun runEdgeAgent(rawBankStatements: String): EdgeOutput<List<MatchProposal>> {
        logger.debug("Running Edge agent for bank statement analysis")

        // WorldStateの初期化
        val initialState = ReconciliationAgent.WorldState(
            rawBankStatements = rawBankStatements
        )

        // Embabelエージェントを実行（GOAPプランニング）
        val result = agentPlatform.execute(
            agentName = "ReconciliationAgent",
            goalName = "reconcilePayments",
            initialState = initialState
        )

        // EdgeOutput生成（Provenance付き）
        val proposals = result.worldState.matchProposals
        val provenance = result.worldState.matchingProvenance
            ?: throw IllegalStateException("Matching provenance not generated")

        return EdgeOutput(
            result = proposals,
            provenance = provenance
        )
    }

    /**
     * Step 2: Edge層の出力を安定化（Snapshot生成）
     */
    private fun stabilizeEdgeOutput(edgeOutput: EdgeOutput<List<MatchProposal>>): Snapshot {
        logger.debug("Stabilizing Edge output as Snapshot")

        return snapshotManager.stabilize(
            data = edgeOutput,
            contentType = "EdgeOutput<List<MatchProposal>>"
        )
    }

    /**
     * Step 3: Core層で検証して消込イベントを生成
     */
    private fun validateAndGenerateEvents(
        proposals: List<MatchProposal>,
        snapshotId: String
    ): List<ReconciliationEvent> {
        logger.debug("Validating proposals and generating reconciliation events")

        val now = Instant.now()

        return proposals.map { proposal ->
            ReconciliationCore.calculateReconciliation(
                proposal = proposal,
                snapshotId = snapshotId,
                reconciledAt = now
            )
        }
    }

    /**
     * Step 4: Effect実行（DB更新）
     */
    private fun executeEffects(events: List<ReconciliationEvent>): List<EffectResult> {
        logger.debug("Executing effects for ${events.size} events")

        return events.map { event ->
            effectExecutor.execute(event)
        }
    }

    /**
     * スナップショットIDから過去の消込結果を取得
     */
    fun getReconciliationBySnapshotId(snapshotId: String): Snapshot? {
        return snapshotManager.snapshotRepository.findById(snapshotId)
    }
}

/**
 * 消込処理結果
 */
data class ReconciliationResult(
    val snapshot: Snapshot,
    val proposals: List<MatchProposal>,
    val events: List<ReconciliationEvent>,
    val effectResults: List<EffectResult>
) {
    fun getSuccessCount(): Int = effectResults.count { it is EffectResult.Success }
    fun getFailureCount(): Int = effectResults.count { it is EffectResult.Failure }
    fun getPartialCount(): Int = effectResults.count { it is EffectResult.PartialSuccess }
}
