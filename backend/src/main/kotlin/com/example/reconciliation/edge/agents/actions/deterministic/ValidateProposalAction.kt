package com.example.reconciliation.edge.agents.actions.deterministic

import com.embabel.agent.Action
import com.embabel.agent.ActionContext
import com.embabel.agent.Condition
import com.example.reconciliation.core.ReconciliationCore
import com.example.reconciliation.domain.proposal.MatchProposal
import org.springframework.stereotype.Component

/**
 * 提案検証アクション（決定論的）
 *
 * Core層の純粋関数を呼び出して、マッチング提案を検証する
 * LLMを使用しない
 */
@Component
class ValidateProposalAction {
    data class WorldState(
        val matchProposals: List<MatchProposal> = emptyList(),
        var validatedProposals: List<ValidationResult> = emptyList()
    )

    data class ValidationResult(
        val proposal: MatchProposal,
        val isValid: Boolean,
        val errorMessage: String? = null
    )

    @Action(
        name = "validateMatchProposals",
        description = "Validate match proposals using core business logic",
        cost = 1.0
    )
    @Condition(
        preconditions = ["matchProposalsGenerated"],
        effects = ["proposalsValidated"]
    )
    fun execute(context: ActionContext<WorldState>): ActionContext<WorldState> {
        val state = context.worldState

        val results = state.matchProposals.map { proposal ->
            val validationResult = ReconciliationCore.validateMatch(proposal)

            validationResult.fold(
                ifLeft = { error ->
                    ValidationResult(
                        proposal = proposal,
                        isValid = false,
                        errorMessage = error.message
                    )
                },
                ifRight = {
                    ValidationResult(
                        proposal = proposal,
                        isValid = true
                    )
                }
            )
        }

        state.validatedProposals = results

        val validCount = results.count { it.isValid }
        val invalidCount = results.count { !it.isValid }

        context.addMessage("Validated ${results.size} proposals: $validCount valid, $invalidCount invalid")

        return context
    }
}
