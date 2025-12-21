package com.example.reconciliation.edge.tools

import com.embabel.agent.Tool
import com.example.reconciliation.domain.model.BankStatement
import org.springframework.stereotype.Component
import java.math.BigDecimal
import java.time.LocalDate

/**
 * 振込明細操作ツール（Embabelツール）
 */
@Component
class StatementTools {

    /**
     * 金額範囲でフィルタリング
     */
    @Tool(description = "Filter bank statements by amount range")
    fun filterByAmountRange(
        statements: List<BankStatement>,
        minAmount: BigDecimal,
        maxAmount: BigDecimal
    ): List<BankStatement> {
        return statements.filter { it.amount in minAmount..maxAmount }
    }

    /**
     * 日付範囲でフィルタリング
     */
    @Tool(description = "Filter bank statements by date range")
    fun filterByDateRange(
        statements: List<BankStatement>,
        startDate: LocalDate,
        endDate: LocalDate
    ): List<BankStatement> {
        return statements.filter { it.transferDate in startDate..endDate }
    }

    /**
     * 振込人名で検索（部分一致）
     */
    @Tool(description = "Search bank statements by payer name (partial match)")
    fun searchByPayerName(statements: List<BankStatement>, keyword: String): List<BankStatement> {
        return statements.filter { it.payerName.contains(keyword, ignoreCase = true) }
    }
}
