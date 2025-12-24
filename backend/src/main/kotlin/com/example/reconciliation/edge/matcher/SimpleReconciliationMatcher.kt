package com.example.reconciliation.edge.matcher

import com.example.reconciliation.domain.model.BankStatement
import com.example.reconciliation.domain.model.Customer
import com.example.reconciliation.domain.model.Invoice
import com.example.reconciliation.domain.model.InvoiceStatus
import com.example.reconciliation.domain.proposal.EdgeOutput
import com.example.reconciliation.domain.proposal.MatchProposal
import com.example.reconciliation.domain.proposal.Provenance
import com.example.reconciliation.domain.proposal.ReasoningStep
import com.example.reconciliation.shell.repository.CustomerRepository
import com.example.reconciliation.shell.repository.InvoiceRepository
import org.slf4j.LoggerFactory
import org.springframework.stereotype.Component
import java.math.BigDecimal
import java.time.Instant
import java.time.LocalDate

/**
 * Edge層の代替実装（ルールベース）
 *
 * Phase 1: Embabelを使わずにルールベースで実装
 * Phase 2以降でEmbabel Agentに置き換え
 */
@Component
class SimpleReconciliationMatcher(
    private val invoiceRepository: InvoiceRepository,
    private val customerRepository: CustomerRepository
) {
    private val logger = LoggerFactory.getLogger(SimpleReconciliationMatcher::class.java)

    /**
     * 銀行明細テキストをパース
     *
     * フォーマット例:
     * - "2024-01-15 100000 株式会社XYZカンパニー"
     * - "2024/01/15 100,000 カ)XYZカンパニー 請求書#2024-0001"
     */
    fun parseBankStatement(text: String): BankStatement {
        logger.debug("Parsing bank statement: {}", text)

        // 正規表現でパース
        // パターン: 日付 金額 振込人名 [摘要]
        val regex = Regex("""(\d{4}[-/]\d{2}[-/]\d{2})\s+([0-9,]+)\s+(.+?)(?:\s+(.+))?$""")
        val match = regex.find(text.trim())
            ?: throw IllegalArgumentException("Invalid bank statement format: $text")

        val dateStr = match.groupValues[1].replace("/", "-")
        val amountStr = match.groupValues[2].replace(",", "")
        val payerName = match.groupValues[3].trim()
        val description = match.groupValues.getOrNull(4)?.trim() ?: ""

        return BankStatement(
            id = "stmt-${System.currentTimeMillis()}-${text.hashCode()}",
            transferDate = LocalDate.parse(dateStr),
            amount = BigDecimal(amountStr),
            payerName = payerName,
            rawText = text
        )
    }

    /**
     * 顧客名の曖昧マッチング
     *
     * - 正規化: 株式会社/カ)/（）などを削除
     * - 部分一致
     */
    fun findMatchingCustomer(payerName: String): Customer? {
        logger.debug("Finding customer for payer: {}", payerName)

        val normalized = normalizeCompanyName(payerName)
        val allCustomers = customerRepository.findAll()

        return allCustomers.firstOrNull { customer ->
            val customerNormalized = normalizeCompanyName(customer.name)
            // 双方向の部分一致
            customerNormalized.contains(normalized) ||
                normalized.contains(customerNormalized) ||
                // エイリアスとのマッチング（簡易実装）
                customer.name.contains(payerName, ignoreCase = true) ||
                payerName.contains(customer.name, ignoreCase = true)
        }?.also {
            logger.debug("Found matching customer: {}", it.name)
        }
    }

    /**
     * 未払い請求書から候補を絞り込み
     *
     * - 顧客が特定できた場合はその顧客の請求書のみ
     * - 金額が±10%以内
     */
    fun findCandidateInvoices(
        bankStatement: BankStatement,
        customer: Customer?
    ): List<Invoice> {
        logger.debug(
            "Finding candidate invoices for amount: {}, customer: {}",
            bankStatement.amount,
            customer?.name ?: "unknown"
        )

        val unpaidInvoices = invoiceRepository.findByStatus(InvoiceStatus.UNPAID)

        // 顧客フィルタ
        val customerInvoices = customer?.let { c ->
            unpaidInvoices.filter { it.customerId == c.id }
        } ?: unpaidInvoices

        // 金額フィルタ（±10%）
        val tolerance = bankStatement.amount.multiply(BigDecimal("0.1"))
        val candidates = customerInvoices.filter { invoice ->
            val diff = (invoice.amount - bankStatement.amount).abs()
            diff <= tolerance
        }.sortedBy { invoice ->
            // 金額の近い順
            (invoice.amount - bankStatement.amount).abs()
        }

        logger.debug("Found {} candidate invoices", candidates.size)
        return candidates
    }

    /**
     * 最適なマッチング提案を生成
     */
    fun generateMatchProposal(
        bankStatement: BankStatement,
        candidateInvoices: List<Invoice>,
        customer: Customer?
    ): EdgeOutput<MatchProposal?> {
        logger.debug("Generating match proposal for {} candidates", candidateInvoices.size)

        if (candidateInvoices.isEmpty()) {
            return EdgeOutput(
                result = null,
                provenance = Provenance(
                    modelName = "rule-based-matcher",
                    prompt = "Match bank statement to invoice using rules",
                    rawResponse = "No matching invoices found for amount ${bankStatement.amount}",
                    steps = listOf(
                        ReasoningStep(
                            stepNumber = 1,
                            description = "Parse bank statement",
                            outcome = "Success: ${bankStatement.payerName}"
                        ),
                        ReasoningStep(
                            stepNumber = 2,
                            description = "Find customer",
                            outcome = customer?.let { "Found: ${it.name}" } ?: "Not found"
                        ),
                        ReasoningStep(
                            stepNumber = 3,
                            description = "Filter candidates by amount",
                            outcome = "No candidates within tolerance"
                        )
                    ),
                    timestamp = Instant.now()
                )
            )
        }

        val bestMatch = candidateInvoices.first()
        val confidence = calculateConfidence(bankStatement, bestMatch)

        val reasoning = buildString {
            append("振込明細「${bankStatement.payerName}」¥${bankStatement.amount}")
            append(" と請求書#${bestMatch.invoiceNumber}")
            if (customer != null) {
                append("（顧客: ${customer.name}）")
            }
            append(" ¥${bestMatch.amount} をマッチング。")
            val diff = (bestMatch.amount - bankStatement.amount).abs()
            if (diff > BigDecimal.ZERO) {
                append(" 金額差: ¥$diff")
            }
        }

        val steps = listOf(
            ReasoningStep(
                stepNumber = 1,
                description = "Parse bank statement",
                outcome = "Success: ${bankStatement.payerName}, ¥${bankStatement.amount}"
            ),
            ReasoningStep(
                stepNumber = 2,
                description = "Find customer",
                outcome = customer?.let { "Found: ${it.name}" } ?: "Not found, searching all invoices"
            ),
            ReasoningStep(
                stepNumber = 3,
                description = "Filter by amount (±10%)",
                outcome = "${candidateInvoices.size} candidates found"
            ),
            ReasoningStep(
                stepNumber = 4,
                description = "Select best match",
                outcome = "Invoice #${bestMatch.invoiceNumber}, confidence: $confidence"
            )
        )

        return EdgeOutput(
            result = MatchProposal(
                bankStatement = bankStatement,
                invoice = bestMatch,
                confidence = confidence,
                reasoning = reasoning
            ),
            provenance = Provenance(
                modelName = "rule-based-matcher",
                prompt = "Match bank statement (${bankStatement.payerName}, ¥${bankStatement.amount}) to unpaid invoices",
                rawResponse = reasoning,
                steps = steps,
                timestamp = Instant.now()
            )
        )
    }

    /**
     * 会社名の正規化
     */
    private fun normalizeCompanyName(name: String): String {
        return name
            .replace(Regex("[株式会社（）()カ\\s]"), "")
            .replace("有限会社", "")
            .replace("合同会社", "")
            .lowercase()
    }

    /**
     * 信頼度計算
     */
    private fun calculateConfidence(statement: BankStatement, invoice: Invoice): Double {
        val diff = (invoice.amount - statement.amount).abs()
        return when {
            diff == BigDecimal.ZERO -> 1.0
            diff < invoice.amount.multiply(BigDecimal("0.01")) -> 0.95 // 1%以内
            diff < invoice.amount.multiply(BigDecimal("0.05")) -> 0.85 // 5%以内
            else -> 0.70 // 10%以内
        }
    }
}
