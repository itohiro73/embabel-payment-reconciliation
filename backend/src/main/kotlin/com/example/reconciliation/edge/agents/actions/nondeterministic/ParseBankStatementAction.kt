package com.example.reconciliation.edge.agents.actions.nondeterministic

import com.embabel.agent.Action
import com.embabel.agent.ActionContext
import com.embabel.agent.Condition
import com.embabel.agent.LlmOptions
import com.embabel.agent.PromptRunner
import com.example.reconciliation.domain.model.BankStatement
import com.example.reconciliation.domain.proposal.EdgeOutput
import com.example.reconciliation.domain.proposal.Provenance
import com.example.reconciliation.domain.proposal.ReasoningStep
import org.springframework.stereotype.Component
import java.math.BigDecimal
import java.time.Instant
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.*

/**
 * 振込明細解析アクション（非決定論的）
 *
 * LLMを使用して、非構造化テキストから振込情報を抽出
 * Provenanceを必ず生成
 */
@Component
class ParseBankStatementAction(
    private val promptRunner: PromptRunner
) {
    data class WorldState(
        val rawBankStatements: String = "",
        var bankStatements: List<BankStatement> = emptyList(),
        var parseProvenance: Provenance? = null
    )

    @Action(
        name = "parseBankStatements",
        description = "Parse raw bank statement text using LLM to extract structured data",
        cost = 3.0  // LLM使用のためコスト高
    )
    @Condition(
        preconditions = [],
        effects = ["bankStatementsParsed"]
    )
    fun execute(context: ActionContext<WorldState>): ActionContext<WorldState> {
        val state = context.worldState

        // LLMプロンプトの構築
        val prompt = buildPrompt(state.rawBankStatements)

        // LLM実行
        val llmOptions = LlmOptions.builder()
            .model("gpt-4")
            .temperature(0.1)  // 低温度で確定的な出力を促す
            .build()

        val response = promptRunner.run(prompt, llmOptions)

        // レスポンスをパース（簡略化: 実際にはJSONパースが必要）
        val parsedStatements = parseStatements(response, state.rawBankStatements)

        // Provenance生成
        val provenance = Provenance(
            modelName = llmOptions.model ?: "gpt-4",
            prompt = prompt,
            rawResponse = response,
            steps = listOf(
                ReasoningStep(
                    stepNumber = 1,
                    description = "Parse raw bank statement text",
                    outcome = "Extracted ${parsedStatements.size} bank statements"
                )
            ),
            timestamp = Instant.now(),
            temperature = llmOptions.temperature
        )

        // WorldState更新
        state.bankStatements = parsedStatements
        state.parseProvenance = provenance

        context.addMessage("Parsed ${parsedStatements.size} bank statements using LLM")

        return context
    }

    private fun buildPrompt(rawText: String): String {
        return """
            You are a bank statement parser for B2B payment reconciliation.

            Parse the following bank transfer records and extract:
            - Transfer date (YYYY-MM-DD format)
            - Payer name (振込依頼人名)
            - Amount (as a number, no commas)

            Input:
            $rawText

            Output format (JSON array):
            [
              {
                "date": "2024-01-15",
                "payerName": "株式会社ログラス",
                "amount": "100000"
              }
            ]

            Return ONLY the JSON array, no explanations.
        """.trimIndent()
    }

    /**
     * LLMレスポンスをBankStatementリストにパース
     *
     * 注: 実際の実装では適切なJSONパースライブラリを使用すべき
     * ここでは簡略化のためダミーデータを返す
     */
    private fun parseStatements(llmResponse: String, rawText: String): List<BankStatement> {
        // TODO: 実際のJSON parsing実装
        // 現時点ではダミーデータを返す
        return listOf(
            BankStatement(
                id = UUID.randomUUID().toString(),
                amount = BigDecimal("100000"),
                payerName = "株式会社ログラス",
                transferDate = LocalDate.now(),
                rawText = rawText
            )
        )
    }
}
