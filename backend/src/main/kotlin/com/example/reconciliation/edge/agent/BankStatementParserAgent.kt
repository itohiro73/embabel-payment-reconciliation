package com.example.reconciliation.edge.agent

import com.embabel.agent.api.annotation.AchievesGoal
import com.embabel.agent.api.annotation.Action
import com.embabel.agent.api.annotation.Agent
import com.embabel.agent.api.common.Ai
import com.example.reconciliation.domain.model.BankStatement
import org.springframework.stereotype.Component
import java.math.BigDecimal
import java.time.LocalDate

/**
 * 銀行振込明細のテキストを解析するEmbabel Agent
 *
 * Phase 2: Session 2.1 - 単純なAgentから開始
 *
 * このAgentはLLMを使用して以下を実現:
 * - フォーマットの自動認識（日付の区切り、金額のカンマなど）
 * - 柔軟なパース（表記ゆれに対応）
 * - 自然言語理解（摘要欄の解釈）
 */
@Agent(description = "銀行振込明細のテキストを解析して構造化データに変換")
@Component
class BankStatementParserAgent(
    private val ai: Ai
) {

    /**
     * 振込明細テキストを BankStatement オブジェクトに変換
     *
     * 対応フォーマット例:
     * - "2024-01-15 100000 株式会社XYZカンパニー"
     * - "2024/01/15 100,000 カ)XYZカンパニー 請求書#2024-0001"
     * - "2024年1月15日 10万円 XYZカンパニー"
     *
     * Embabelが自動的にLLMを呼び出し、以下を実行:
     * 1. 日付の抽出と正規化
     * 2. 金額の抽出（カンマ、漢数字、単位の処理）
     * 3. 振込人名の抽出
     *
     * @param statementText 銀行明細テキスト
     * @return 構造化されたBankStatement
     */
    @AchievesGoal(description = "振込明細テキストをBankStatementオブジェクトに変換")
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
        // Aiインスタンスを使ってLLMに銀行明細をパースさせる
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
            )
    }
}
