package com.example.reconciliation.edge.agents.actions.deterministic

import com.embabel.agent.Action
import com.embabel.agent.ActionContext
import com.embabel.agent.Condition
import com.example.reconciliation.domain.model.BankStatement
import com.example.reconciliation.domain.model.Invoice
import org.springframework.stereotype.Component
import java.math.BigDecimal

/**
 * 候補フィルタリングアクション（決定論的）
 *
 * 振込明細と請求書のペアから、明らかに不適切なものを除外する
 * LLMを使用しない確定的なフィルタリング
 */
@Component
class FilterCandidatesAction {
    data class WorldState(
        val bankStatements: List<BankStatement> = emptyList(),
        val unpaidInvoices: List<Invoice> = emptyList(),
        var candidatePairs: List<CandidatePair> = emptyList()
    )

    data class CandidatePair(
        val bankStatement: BankStatement,
        val invoice: Invoice,
        val amountMatch: AmountMatchType
    )

    enum class AmountMatchType {
        EXACT,
        WITHIN_TOLERANCE,
        NO_MATCH
    }

    @Action(
        name = "filterCandidatePairs",
        description = "Filter candidate pairs based on amount matching",
        cost = 1.0
    )
    @Condition(
        preconditions = ["unpaidInvoicesFetched", "bankStatementsParsed"],
        effects = ["candidatesFiltered"]
    )
    fun execute(context: ActionContext<WorldState>): ActionContext<WorldState> {
        val state = context.worldState
        val tolerance = BigDecimal("1000")  // 1,000円の許容誤差

        val candidates = mutableListOf<CandidatePair>()

        // すべての組み合わせを評価
        for (statement in state.bankStatements) {
            for (invoice in state.unpaidInvoices) {
                val matchType = evaluateAmountMatch(statement.amount, invoice.amount, tolerance)

                // 一致タイプが NO_MATCH でない場合のみ候補に追加
                if (matchType != AmountMatchType.NO_MATCH) {
                    candidates.add(
                        CandidatePair(
                            bankStatement = statement,
                            invoice = invoice,
                            amountMatch = matchType
                        )
                    )
                }
            }
        }

        state.candidatePairs = candidates

        context.addMessage("Filtered ${candidates.size} candidate pairs from ${state.bankStatements.size} statements and ${state.unpaidInvoices.size} invoices")

        return context
    }

    /**
     * 金額マッチングタイプを評価
     */
    private fun evaluateAmountMatch(
        statementAmount: BigDecimal,
        invoiceAmount: BigDecimal,
        tolerance: BigDecimal
    ): AmountMatchType {
        val difference = (statementAmount - invoiceAmount).abs()

        return when {
            difference.compareTo(BigDecimal.ZERO) == 0 -> AmountMatchType.EXACT
            difference.compareTo(tolerance) <= 0 -> AmountMatchType.WITHIN_TOLERANCE
            else -> AmountMatchType.NO_MATCH
        }
    }
}
