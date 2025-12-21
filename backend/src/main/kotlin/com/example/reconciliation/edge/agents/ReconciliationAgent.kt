package com.example.reconciliation.edge.agents

import com.embabel.agent.Agent
import com.embabel.agent.Goal
import com.example.reconciliation.domain.model.BankStatement
import com.example.reconciliation.domain.proposal.MatchProposal
import com.example.reconciliation.domain.proposal.Provenance
import com.example.reconciliation.edge.agents.actions.deterministic.FetchInvoicesAction
import com.example.reconciliation.edge.agents.actions.deterministic.FilterCandidatesAction
import com.example.reconciliation.edge.agents.actions.deterministic.ValidateProposalAction
import com.example.reconciliation.edge.agents.actions.nondeterministic.ExplainReasoningAction
import com.example.reconciliation.edge.agents.actions.nondeterministic.GenerateMatchProposalsAction
import com.example.reconciliation.edge.agents.actions.nondeterministic.ParseBankStatementAction
import org.springframework.stereotype.Component

/**
 * 消込エージェント（Embabel Agent）
 *
 * GOAPプランニングで以下のワークフローを自動実行:
 * 1. 振込明細の解析（LLM）
 * 2. 未払い請求書の取得（決定論的）
 * 3. 候補のフィルタリング（決定論的）
 * 4. マッチング提案の生成（LLM）
 * 5. 提案の検証（Core呼び出し）
 * 6. 推論説明の生成（LLM）
 */
@Component
@Agent(
    name = "ReconciliationAgent",
    description = "AI agent for payment reconciliation using GOAP planning",
    goals = [ReconciliationGoal::class]
)
class ReconciliationAgent(
    private val parseBankStatementAction: ParseBankStatementAction,
    private val fetchInvoicesAction: FetchInvoicesAction,
    private val filterCandidatesAction: FilterCandidatesAction,
    private val generateMatchProposalsAction: GenerateMatchProposalsAction,
    private val validateProposalAction: ValidateProposalAction,
    private val explainReasoningAction: ExplainReasoningAction
) {
    /**
     * エージェントのワールドステート（全アクションで共有）
     */
    data class WorldState(
        // Input
        val rawBankStatements: String = "",

        // Parsed data
        var bankStatements: List<BankStatement> = emptyList(),
        var unpaidInvoices: List<com.example.reconciliation.domain.model.Invoice> = emptyList(),

        // Candidate pairs
        var candidatePairs: List<FilterCandidatesAction.CandidatePair> = emptyList(),

        // Match proposals
        var matchProposals: List<MatchProposal> = emptyList(),
        var validatedProposals: List<ValidateProposalAction.ValidationResult> = emptyList(),

        // Explanations
        var explanations: Map<String, String> = emptyMap(),

        // Provenance
        var parseProvenance: Provenance? = null,
        var matchingProvenance: Provenance? = null,
        var explanationProvenance: Provenance? = null
    )
}

/**
 * 消込ゴール
 */
@Goal(
    name = "reconcilePayments",
    description = "Generate validated payment reconciliation proposals with explanations"
)
class ReconciliationGoal {
    /**
     * ゴール達成条件: 提案が検証され、説明が生成されている
     */
    fun isGoalMet(state: ReconciliationAgent.WorldState): Boolean {
        return state.validatedProposals.isNotEmpty() &&
            state.explanations.isNotEmpty()
    }
}
