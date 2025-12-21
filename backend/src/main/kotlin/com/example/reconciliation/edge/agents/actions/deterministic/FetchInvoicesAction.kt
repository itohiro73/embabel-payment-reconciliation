package com.example.reconciliation.edge.agents.actions.deterministic

import com.embabel.agent.Action
import com.embabel.agent.ActionContext
import com.embabel.agent.Condition
import com.example.reconciliation.domain.model.Invoice
import com.example.reconciliation.edge.tools.InvoiceTools
import org.springframework.stereotype.Component

/**
 * 請求書取得アクション（決定論的）
 *
 * DBから未払い請求書を取得する
 * LLMを使用しない確定的なアクション
 */
@Component
class FetchInvoicesAction(
    private val invoiceTools: InvoiceTools
) {
    data class WorldState(
        var unpaidInvoices: List<Invoice> = emptyList()
    )

    @Action(
        name = "fetchUnpaidInvoices",
        description = "Fetch all unpaid invoices from the database",
        cost = 1.0
    )
    @Condition(
        preconditions = [],  // 前提条件なし
        effects = ["unpaidInvoicesFetched"]
    )
    fun execute(context: ActionContext<WorldState>): ActionContext<WorldState> {
        val state = context.worldState

        // 未払い請求書を取得
        val unpaidInvoices = invoiceTools.getUnpaidInvoices()

        // WorldStateを更新
        state.unpaidInvoices = unpaidInvoices

        context.addMessage("Fetched ${unpaidInvoices.size} unpaid invoices")

        return context
    }
}
