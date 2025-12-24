package com.example.reconciliation.edge.agent

import com.embabel.agent.api.annotation.AchievesGoal
import com.embabel.agent.api.annotation.Action
import com.embabel.agent.api.annotation.Agent
import com.embabel.agent.api.common.Ai
import com.example.reconciliation.domain.model.BankStatement
import com.example.reconciliation.domain.model.Customer
import com.example.reconciliation.domain.model.Invoice
import com.example.reconciliation.domain.model.InvoiceStatus
import com.example.reconciliation.domain.proposal.MatchProposal
import com.example.reconciliation.shell.repository.CustomerRepository
import com.example.reconciliation.shell.repository.InvoiceRepository
import org.slf4j.LoggerFactory
import org.springframework.stereotype.Component
import java.math.BigDecimal

/**
 * 銀行振込明細の解析から消込提案までを行う統合型Embabel Agent
 *
 * Phase 2.2.3-A: 複数@Actionを持つAgent実装
 *
 * このAgentは4つのActionを提供:
 * 1. parseBankStatement: 明細テキストのパース
 * 2. findMatchingCustomer: 顧客名の曖昧マッチング
 * 3. findCandidateInvoices: 請求書候補の絞り込み
 * 4. generateMatchProposal: 最終的なマッチング提案生成（@AchievesGoal）
 *
 * Phase 2.2.3-A: 各ActionをReconciliationServiceから段階的に呼び出し
 * Phase 2.2.3-B: AgentInvocation経由でGOAPによる自動Action連携を試験（オプション）
 */
@Agent(description = "銀行振込明細を解析し、未払い請求書とマッチングして消込提案を生成")
@Component
class ReconciliationAgent(
    private val ai: Ai,
    private val customerRepository: CustomerRepository,
    private val invoiceRepository: InvoiceRepository
) {
    private val logger = LoggerFactory.getLogger(ReconciliationAgent::class.java)

    /**
     * Action 1: 銀行明細テキストをパース
     *
     * LLMを使用して様々なフォーマットに対応:
     * - "2024-01-15 100000 株式会社XYZカンパニー"
     * - "2024/01/15 100,000 カ)XYZカンパニー 請求書#2024-0001"
     * - "2024年1月15日 10万円 XYZカンパニー"
     */
    @Action(description = """
        振込明細テキストから以下の情報を抽出してBankStatementオブジェクトを作成:
        - transferDate: 振込日（LocalDate形式）
        - amount: 金額（BigDecimal形式、カンマや漢数字を数値に変換）
        - payerName: 振込人名（会社名や個人名）
        - rawText: 元のテキスト

        日付は様々なフォーマット（YYYY-MM-DD, YYYY/MM/DD, YYYY年M月D日）に対応。
        金額は「100,000」「10万円」などを BigDecimal に変換。
    """)
    fun parseBankStatement(statementText: String): BankStatement {
        logger.debug("Action 1: Parsing bank statement: {}", statementText)

        return ai
            .withDefaultLlm()
            .createObject(
                """
                以下の銀行振込明細テキストを解析して、BankStatementオブジェクトに変換してください。

                明細テキスト: "$statementText"

                以下の情報を抽出してください:
                - id: ユニークなID（"stmt-" + タイムスタンプ + ハッシュ値）
                - transferDate: 振込日（LocalDate形式、YYYY-MM-DD）
                - amount: 金額（BigDecimal形式。カンマ区切りや「円」「万円」などの単位を除去して数値化）
                - payerName: 振込人名（会社名または個人名。「株式会社」「カ)」などの接頭辞・接尾辞を含む）
                - rawText: 元のテキストそのまま

                様々なフォーマットに対応してください:
                - 日付: "2024-01-15", "2024/01/15", "2024年1月15日" など
                - 金額: "100000", "100,000", "10万円" など
                - 振込人: "株式会社XYZカンパニー", "カ)XYZカンパニー", "XYZカンパニー" など

                idは "stmt-${System.currentTimeMillis()}-${statementText.hashCode()}" の形式で生成してください。
                """.trimIndent(),
                BankStatement::class.java
            ).also {
                logger.debug("Action 1 result: payerName={}, amount={}", it.payerName, it.amount)
            }
    }

    /**
     * Action 2: 振込人名から顧客を検索
     *
     * LLMを使用した高精度な曖昧マッチング:
     * - 表記ゆれに対応（「株式会社」「カ)」などの接頭辞）
     * - エイリアスとのマッチング
     * - 部分一致・略称対応
     */
    @Action(description = """
        振込人名から最も一致する顧客をデータベースから検索。
        LLMを使用して以下を実現:
        - 表記ゆれの吸収（「株式会社XYZカンパニー」と「カ)XYZカンパニー」を同一視）
        - エイリアス（別名）とのマッチング
        - 部分一致や略称への対応

        マッチングできない場合はnullを返す。
    """)
    fun findMatchingCustomer(payerName: String): Customer? {
        logger.debug("Action 2: Finding customer for payer: {}", payerName)

        val allCustomers = customerRepository.findAll()

        if (allCustomers.isEmpty()) {
            logger.warn("No customers found in database")
            return null
        }

        // LLMにCustomerリストを渡して最適なマッチを選択させる
        val prompt = """
            振込人名: "$payerName"

            以下の顧客リストから、この振込人名に最も一致する顧客を1つ選択してください。

            顧客リスト:
            ${allCustomers.joinToString("\n") { customer ->
                "- ID: ${customer.id}, 名前: ${customer.name}, エイリアス: ${customer.aliases.joinToString(", ")}"
            }}

            判定基準:
            1. 表記ゆれを考慮（「株式会社」「カ)」「()」などの接頭辞・接尾辞を無視）
            2. エイリアス（別名）とのマッチングも考慮
            3. 部分一致や略称も考慮

            一致する顧客がない場合は null を返してください。
            一致する顧客がある場合は、その顧客のIDを持つCustomerオブジェクトを返してください。
        """.trimIndent()

        data class CustomerMatch(val customerId: String?)

        val match = ai
            .withDefaultLlm()
            .createObject(prompt, CustomerMatch::class.java)

        return match.customerId?.let { id ->
            allCustomers.find { it.id == id }
        }.also {
            logger.debug("Action 2 result: {}", it?.name ?: "No match")
        }
    }

    /**
     * Action 3: 請求書候補を絞り込み
     *
     * LLMを使用したインテリジェントなフィルタリング:
     * - 顧客が特定できた場合はその顧客の請求書を優先
     * - 金額の近似度を柔軟に判定（厳密な±10%ではなく、文脈を考慮）
     * - 期日や発行日も考慮
     */
    @Action(description = """
        銀行振込明細と顧客情報をもとに、未払い請求書から候補を絞り込む。

        フィルタリング基準:
        - 顧客が特定できた場合はその顧客の請求書のみ
        - 金額が近い請求書（厳密な閾値ではなく、LLMが文脈判断）
        - 期日や発行日の妥当性も考慮

        候補が見つからない場合は空リストを返す。
    """)
    fun findCandidateInvoices(
        bankStatement: BankStatement,
        customer: Customer?
    ): List<Invoice> {
        logger.debug("Action 3: Finding candidates for amount={}, customer={}",
            bankStatement.amount, customer?.name ?: "unknown")

        val unpaidInvoices = invoiceRepository.findByStatus(InvoiceStatus.UNPAID)

        if (unpaidInvoices.isEmpty()) {
            logger.warn("No unpaid invoices found")
            return emptyList()
        }

        // 顧客フィルタ（ルールベース）
        val customerFiltered = customer?.let { c ->
            unpaidInvoices.filter { it.customerId == c.id }
        } ?: unpaidInvoices

        if (customerFiltered.isEmpty()) {
            logger.debug("No invoices for customer: {}", customer?.name)
            return emptyList()
        }

        // LLMに金額フィルタリングを依頼
        val prompt = """
            銀行振込金額: ¥${bankStatement.amount}
            振込日: ${bankStatement.transferDate}

            以下の未払い請求書リストから、この振込に対応する可能性が高い請求書を選択してください（複数可）。

            請求書リスト:
            ${customerFiltered.joinToString("\n") { invoice ->
                "- ID: ${invoice.id}, 請求書番号: ${invoice.invoiceNumber}, 金額: ¥${invoice.amount}, " +
                "発行日: ${invoice.issueDate}, 期日: ${invoice.dueDate}"
            }}

            判定基準:
            1. 金額が近い（完全一致でなくても、振込手数料差や端数処理を考慮）
            2. 期日と振込日の関係が妥当
            3. 複数請求書の合算の可能性も考慮

            候補がない場合は空リストを返してください。
            候補がある場合は、可能性の高い順にIDのリストを返してください。
        """.trimIndent()

        data class InvoiceCandidates(val invoiceIds: List<String>)

        val result = ai
            .withDefaultLlm()
            .createObject(prompt, InvoiceCandidates::class.java)

        return result.invoiceIds.mapNotNull { id ->
            customerFiltered.find { it.id == id }
        }.also {
            logger.debug("Action 3 result: {} candidates", it.size)
        }
    }

    /**
     * GOAP用の統合Action: String → MatchProposal
     *
     * Phase 2.2.3-B GOAP実験用
     * 入力が明細テキスト（String）のみの場合、GOAPが自動的にこのメソッドを選択
     * 内部で全4ステップを実行:
     * 1. parseBankStatement
     * 2. findMatchingCustomer
     * 3. findCandidateInvoices
     * 4. generateMatchProposal
     */
    @AchievesGoal(description = "明細テキストから直接マッチング提案を生成（GOAP統合用）")
    @Action(description = """
        明細テキスト（String）を受け取り、内部で全処理を実行してMatchProposalを返す。
        GOAP auto-chaining実験用の統合エンドポイント。
    """)
    fun reconcileFromText(statementText: String): MatchProposal? {
        logger.debug("🎯 GOAP Integration: reconcileFromText called with: {}", statementText)

        // Step 1: Parse
        val bankStatement = parseBankStatement(statementText)
        logger.debug("  → Parsed: {}, ¥{}", bankStatement.payerName, bankStatement.amount)

        // Step 2: Find Customer
        val customer = findMatchingCustomer(bankStatement.payerName)
        logger.debug("  → Customer: {}", customer?.name ?: "not found")

        // Step 3: Find Candidates
        val candidates = findCandidateInvoices(bankStatement, customer)
        logger.debug("  → Candidates: {} invoices", candidates.size)

        // Step 4: Generate Proposal
        val proposal = generateMatchProposal(bankStatement, customer, candidates)
        logger.debug("  → Proposal: {}", proposal?.invoice?.invoiceNumber ?: "null")

        return proposal
    }

    /**
     * Action 4: マッチング提案を生成（段階的呼び出し用）
     *
     * LLMを使用して:
     * - 最適な請求書を選択
     * - 信頼度（confidence）を算出
     * - マッチング理由を説明
     */
    @Action(description = """
        銀行振込明細、顧客情報、請求書候補リストをもとに、最終的なマッチング提案を生成。

        LLMが以下を判断:
        - 最も適切な請求書の選択
        - マッチングの信頼度（0.0〜1.0）
        - マッチング理由の説明文

        候補が空または適切なマッチがない場合はnullを返す。
    """)
    fun generateMatchProposal(
        bankStatement: BankStatement,
        customer: Customer?,
        candidates: List<Invoice>
    ): MatchProposal? {
        logger.debug("Action 4: Generating proposal for {} candidates", candidates.size)

        if (candidates.isEmpty()) {
            logger.debug("Action 4 result: No candidates, returning null")
            return null
        }

        val prompt = """
            銀行振込明細:
            - 振込人名: ${bankStatement.payerName}
            - 金額: ¥${bankStatement.amount}
            - 振込日: ${bankStatement.transferDate}

            顧客情報:
            ${customer?.let { "- 顧客名: ${it.name} (ID: ${it.id})" } ?: "- 顧客: 不明"}

            請求書候補:
            ${candidates.joinToString("\n") { invoice ->
                "- 請求書番号: ${invoice.invoiceNumber}, 金額: ¥${invoice.amount}, " +
                "発行日: ${invoice.issueDate}, 期日: ${invoice.dueDate}, " +
                "説明: ${invoice.description ?: "なし"}"
            }}

            この振込明細に最も適した請求書を1つ選択し、以下を含むマッチング提案を作成してください:

            1. 選択した請求書の番号（invoiceNumber）
            2. マッチングの信頼度（confidence: 0.0〜1.0）
               - 1.0: 完全一致（金額、顧客、期日が完璧）
               - 0.9: ほぼ確実（金額がわずかに異なるが明らか）
               - 0.7-0.8: 妥当（複数の一致点があるが不確定要素もある）
               - 0.5-0.6: 可能性あり（一部一致だが要確認）
            3. マッチング理由の説明（reasoning: 日本語で簡潔に）

            適切なマッチがない場合は null を返してください。
        """.trimIndent()

        data class ProposalResult(
            val invoiceNumber: String?,
            val confidence: Double?,
            val reasoning: String?
        )

        val result = ai
            .withDefaultLlm()
            .createObject(prompt, ProposalResult::class.java)

        if (result.invoiceNumber == null || result.confidence == null || result.reasoning == null) {
            logger.debug("Action 4 result: LLM returned null proposal")
            return null
        }

        val selectedInvoice = candidates.find { it.invoiceNumber == result.invoiceNumber }
        if (selectedInvoice == null) {
            logger.warn("LLM selected non-existent invoice: {}", result.invoiceNumber)
            return null
        }

        return MatchProposal(
            bankStatement = bankStatement,
            invoice = selectedInvoice,
            confidence = result.confidence,
            reasoning = result.reasoning
        ).also {
            logger.debug("Action 4 result: Matched invoice {} with confidence {}",
                it.invoice.invoiceNumber, it.confidence)
        }
    }
}
