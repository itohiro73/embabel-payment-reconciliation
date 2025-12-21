package com.example.reconciliation.edge.agents.actions.nondeterministic

import com.embabel.agent.Action
import com.embabel.agent.ActionContext
import com.embabel.agent.Condition
import com.embabel.agent.LlmOptions
import com.embabel.agent.PromptRunner
import com.example.reconciliation.domain.model.BankStatement
import com.example.reconciliation.domain.model.Customer
import com.example.reconciliation.domain.model.Invoice
import com.example.reconciliation.domain.proposal.MatchProposal
import com.example.reconciliation.domain.proposal.Provenance
import com.example.reconciliation.domain.proposal.ReasoningStep
import com.example.reconciliation.shell.repository.CustomerRepository
import kotlinx.serialization.json.Json
import org.springframework.stereotype.Component
import java.time.Instant

/**
 * マッチング提案生成アクション（非決定論的）
 *
 * LLMを使用して、振込明細と請求書の最適なペアを提案
 * 顧客名のバリエーション（aliases）を考慮したマッチング
 */
@Component
class GenerateMatchProposalsAction(
    private val promptRunner: PromptRunner,
    private val customerRepository: CustomerRepository
) {
    data class WorldState(
        val bankStatements: List<BankStatement> = emptyList(),
        val unpaidInvoices: List<Invoice> = emptyList(),
        var matchProposals: List<MatchProposal> = emptyList(),
        var matchingProvenance: Provenance? = null
    )

    @Action(
        name = "generateMatchProposals",
        description = "Generate invoice-statement match proposals using LLM",
        cost = 5.0  // 高コスト（複雑なLLMタスク）
    )
    @Condition(
        preconditions = ["bankStatementsParsed", "unpaidInvoicesFetched"],
        effects = ["matchProposalsGenerated"]
    )
    fun execute(context: ActionContext<WorldState>): ActionContext<WorldState> {
        val state = context.worldState

        // 顧客情報を取得（名前バリエーション含む）
        val customers = customerRepository.findAll()

        // LLMプロンプトの構築
        val prompt = buildMatchingPrompt(state.bankStatements, state.unpaidInvoices, customers)

        // LLM実行
        val llmOptions = LlmOptions.builder()
            .model("gpt-4")
            .temperature(0.2)
            .build()

        val response = promptRunner.run(prompt, llmOptions)

        // マッチング提案を生成（簡略化）
        val proposals = generateProposals(state.bankStatements, state.unpaidInvoices, response)

        // Provenance生成
        val provenance = Provenance(
            modelName = llmOptions.model ?: "gpt-4",
            prompt = prompt,
            rawResponse = response,
            steps = listOf(
                ReasoningStep(
                    stepNumber = 1,
                    description = "Analyze payer names and match with customers",
                    outcome = "Identified customer name variations"
                ),
                ReasoningStep(
                    stepNumber = 2,
                    description = "Match amounts and generate proposals",
                    outcome = "Generated ${proposals.size} match proposals"
                )
            ),
            timestamp = Instant.now(),
            temperature = llmOptions.temperature
        )

        // WorldState更新
        state.matchProposals = proposals
        state.matchingProvenance = provenance

        context.addMessage("Generated ${proposals.size} match proposals using LLM")

        return context
    }

    private fun buildMatchingPrompt(
        statements: List<BankStatement>,
        invoices: List<Invoice>,
        customers: List<Customer>
    ): String {
        val statementsJson = Json.encodeToString(
            kotlinx.serialization.builtins.ListSerializer(BankStatement.serializer()),
            statements
        )
        val invoicesJson = Json.encodeToString(
            kotlinx.serialization.builtins.ListSerializer(Invoice.serializer()),
            invoices
        )

        val customerAliases = customers.joinToString("\n") { customer ->
            "- ${customer.name}: ${customer.aliases.joinToString(", ")}"
        }

        return """
            You are a payment reconciliation AI assistant.

            Your task: Match bank transfer statements with unpaid invoices.

            Customer name variations:
            $customerAliases

            Bank Statements:
            $statementsJson

            Unpaid Invoices:
            $invoicesJson

            For each bank statement, find the most likely matching invoice based on:
            1. Payer name similarity (considering name variations)
            2. Amount matching (exact or within ¥1,000 tolerance)
            3. Date proximity

            Output format (JSON array):
            [
              {
                "bankStatementId": "...",
                "invoiceId": "...",
                "confidence": 0.95,
                "reasoning": "Payer name 'ログラス' matches customer alias for invoice INV001. Amount matches exactly."
              }
            ]

            Return ONLY valid matches with confidence > 0.7.
            Return ONLY the JSON array, no explanations.
        """.trimIndent()
    }

    /**
     * LLMレスポンスからMatchProposalリストを生成
     *
     * TODO: 実際のJSON parsing実装
     */
    private fun generateProposals(
        statements: List<BankStatement>,
        invoices: List<Invoice>,
        llmResponse: String
    ): List<MatchProposal> {
        // ダミー実装: 最初のstatementとinvoiceをペアリング
        if (statements.isEmpty() || invoices.isEmpty()) {
            return emptyList()
        }

        return listOf(
            MatchProposal(
                bankStatement = statements[0],
                invoice = invoices[0],
                confidence = 0.95,
                reasoning = "Amount and payer name match perfectly"
            )
        )
    }
}
