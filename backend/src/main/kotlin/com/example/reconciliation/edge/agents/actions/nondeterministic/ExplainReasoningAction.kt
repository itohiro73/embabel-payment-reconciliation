package com.example.reconciliation.edge.agents.actions.nondeterministic

import com.embabel.agent.Action
import com.embabel.agent.ActionContext
import com.embabel.agent.Condition
import com.embabel.agent.LlmOptions
import com.embabel.agent.PromptRunner
import com.example.reconciliation.domain.proposal.MatchProposal
import com.example.reconciliation.domain.proposal.Provenance
import com.example.reconciliation.domain.proposal.ReasoningStep
import org.springframework.stereotype.Component
import java.time.Instant

/**
 * 推論説明生成アクション（非決定論的）
 *
 * マッチング提案に対して、より詳細な説明を生成
 * ユーザーがなぜこのペアをマッチしたかを理解できるようにする
 */
@Component
class ExplainReasoningAction(
    private val promptRunner: PromptRunner
) {
    data class WorldState(
        val matchProposals: List<MatchProposal> = emptyList(),
        var explanations: Map<String, String> = emptyMap(),  // invoiceId -> explanation
        var explanationProvenance: Provenance? = null
    )

    @Action(
        name = "explainMatchingReasoning",
        description = "Generate detailed explanations for match proposals",
        cost = 3.0
    )
    @Condition(
        preconditions = ["matchProposalsGenerated"],
        effects = ["reasoningExplained"]
    )
    fun execute(context: ActionContext<WorldState>): ActionContext<WorldState> {
        val state = context.worldState

        if (state.matchProposals.isEmpty()) {
            context.addMessage("No proposals to explain")
            return context
        }

        // 各提案に対する詳細説明を生成
        val explanations = mutableMapOf<String, String>()

        for (proposal in state.matchProposals) {
            val prompt = buildExplanationPrompt(proposal)

            val llmOptions = LlmOptions.builder()
                .model("gpt-4")
                .temperature(0.3)
                .build()

            val explanation = promptRunner.run(prompt, llmOptions)
            explanations[proposal.invoice.id] = explanation
        }

        // Provenance生成
        val provenance = Provenance(
            modelName = "gpt-4",
            prompt = "Generated explanations for ${state.matchProposals.size} proposals",
            rawResponse = explanations.values.joinToString("\n---\n"),
            steps = listOf(
                ReasoningStep(
                    stepNumber = 1,
                    description = "Generate detailed explanations",
                    outcome = "Created ${explanations.size} explanations"
                )
            ),
            timestamp = Instant.now(),
            temperature = 0.3
        )

        state.explanations = explanations
        state.explanationProvenance = provenance

        context.addMessage("Generated detailed explanations for ${explanations.size} proposals")

        return context
    }

    private fun buildExplanationPrompt(proposal: MatchProposal): String {
        return """
            Explain why this bank statement matches this invoice in Japanese.

            Bank Statement:
            - Payer: ${proposal.bankStatement.payerName}
            - Amount: ¥${proposal.bankStatement.amount}
            - Date: ${proposal.bankStatement.transferDate}

            Invoice:
            - Number: ${proposal.invoice.invoiceNumber}
            - Amount: ¥${proposal.invoice.amount}
            - Customer: ${proposal.invoice.customerId}

            Current reasoning: ${proposal.reasoning}

            Provide a detailed, user-friendly explanation in Japanese (2-3 sentences).
            Focus on: name matching logic, amount comparison, and confidence level.
        """.trimIndent()
    }
}
