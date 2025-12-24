# AI-Powered Payment Reconciliation - 実装計画書

## プロジェクト概要

非決定的なAIを決定論的な基盤に組み込む**三層アーキテクチャ**を用いた、B2B入金消込システムのMVP実装計画。

**技術スタック:**
- Backend: Kotlin + Spring Boot 3.4.1 + Embabel Agent Framework 0.3.0
- AI Model: OpenAI GPT-5
- Frontend: Next.js 16 + TypeScript
- Database: PostgreSQL

**アーキテクチャ:**
- **Edge層**: 非決定的処理（AIエージェント）
- **Shell層**: オーケストレーション、スナップショット管理、副作用実行
- **Core層**: 純粋関数による検証ロジック

---

## 現在の実装状況 (2025-12-24 更新)

### ✅ 完了済み

1. **環境構築**
   - Gradle 9.2.1 + Java 21
   - Embabel Agent Framework 0.3.0 統合
   - Anthropic Claude API (Claude Sonnet 4.5)
   - Docker PostgreSQL (ポート自動検出機能付き)
   - Next.js 16 フロントエンド

2. **Domain層**
   - `Invoice`, `BankStatement`, `Customer` モデル
   - `MatchProposal`, `Provenance`, `EdgeOutput`
   - `ReconciliationEvent` (sealed class)
   - `Snapshot` (Content-Addressed Storage)

3. **Core層**
   - `ReconciliationCore`: 純粋関数による検証ロジック
   - `InvoiceValidator`, `AmountValidator`
   - I/O完全禁止、副作用なし

4. **Shell層**
   - `SnapshotManager`: JCS正規化 + SHA-256ハッシュ
   - `SnapshotRepository`: 不変スナップショットの永続化
   - `InvoiceRepository`, `CustomerRepository`
   - `EffectExecutor`: ReconciliationEventに基づく副作用実行

5. **API層**
   - `ReconciliationController` (完全実装)
   - CORS設定
   - DTO定義

6. **Phase 1: ルールベース実装** ✅
   - `SimpleReconciliationMatcher` 完全実装
   - 三層アーキテクチャ動作確認済み
   - フロントエンドとの統合完了

7. **Phase 2.1: BankStatementParserAgent** ✅
   - `BankStatementParserAgent` 実装（Anthropic Claude使用）
   - `ReconciliationService` 統合（Agentとルールベースのフォールバック）
   - End-to-end テスト成功
   - コードリファクタリング（処理フローの分離）

### ⏭️ 次のステップ (Phase 2.2)

**課題認識**:
- Embabel Agent Framework 0.3.0のAPI仕様が公式ドキュメントと一部異なる
- `OperationContext`パラメータを要求するAgentメソッドの直接呼び出しが困難
- GOAPフレームワーク経由での呼び出し方法の調査が必要

**必要な調査**:
1. Embabel Agent公式ドキュメントの詳細レビュー
2. embabel-agent-examplesリポジトリの実装パターン分析
3. `OperationContext`を使用したAgent実装の正しいパターン
4. 複数`@Action`メソッドのGOAP連携実装方法

---

## 段階的実装計画

> **重要**: 各フェーズは独立したセッションで実装することを推奨します。
> - 各フェーズの完了時にコミットして成果を保存
> - フェーズ間で設計レビューと動作確認
> - 記事執筆時に段階的な実装過程を説明可能

---

## Phase 1: ルールベース実装（Embabelなし）

**目的**: 三層アーキテクチャの動作確認とデバッグ

**セッション推奨**: 1セッション（2-3時間）

### 実装内容

#### 1.1 SimpleReconciliationMatcher（Edge層の代替）

**ファイル**: `src/main/kotlin/com/example/reconciliation/edge/matcher/SimpleReconciliationMatcher.kt`

```kotlin
@Component
class SimpleReconciliationMatcher(
    private val invoiceRepository: InvoiceRepository,
    private val customerRepository: CustomerRepository
) {
    /**
     * 銀行明細テキストをパース
     * フォーマット例: "2024-01-15 100000 株式会社ログラス 請求書#2024-0001"
     */
    fun parseBankStatement(text: String): BankStatement {
        // 正規表現でパース
        val regex = Regex("""(\d{4}-\d{2}-\d{2})\s+(\d+)\s+(.+?)(?:\s+(.+))?""")
        val match = regex.find(text) ?: throw IllegalArgumentException("Invalid format")

        return BankStatement(
            id = "stmt-${System.currentTimeMillis()}",
            transferDate = LocalDate.parse(match.groupValues[1]),
            amount = BigDecimal(match.groupValues[2]),
            payerName = match.groupValues[3],
            rawText = text
        )
    }

    /**
     * 顧客名の曖昧マッチング
     * - 正規化: 株式会社/カ)/（）などを削除
     * - 部分一致
     */
    fun findMatchingCustomer(payerName: String): Customer? {
        val normalized = normalizeCompanyName(payerName)
        return customerRepository.findAll().firstOrNull { customer ->
            val customerNormalized = normalizeCompanyName(customer.name)
            customerNormalized.contains(normalized) || normalized.contains(customerNormalized)
        }
    }

    /**
     * 未払い請求書から候補を絞り込み
     * - 顧客が特定できた場合はその顧客の請求書のみ
     * - 金額が±10%以内
     */
    fun findCandidateInvoices(
        bankStatement: BankStatement,
        customer: Customer?
    ): List<Invoice> {
        val unpaidInvoices = invoiceRepository.findUnpaidInvoices()
        val customerInvoices = customer?.let { c ->
            unpaidInvoices.filter { it.customerId == c.id }
        } ?: unpaidInvoices

        val tolerance = bankStatement.amount * BigDecimal("0.1")
        return customerInvoices.filter { invoice ->
            (invoice.amount - bankStatement.amount).abs() <= tolerance
        }.sortedBy { (it.amount - bankStatement.amount).abs() }
    }

    /**
     * 最適なマッチング提案を生成
     */
    fun generateMatchProposal(
        bankStatement: BankStatement,
        candidateInvoices: List<Invoice>,
        customer: Customer?
    ): EdgeOutput<MatchProposal?> {
        if (candidateInvoices.isEmpty()) {
            return EdgeOutput(
                result = null,
                provenance = Provenance(
                    modelName = "rule-based-matcher",
                    prompt = "N/A",
                    rawResponse = "No matching invoices found",
                    steps = emptyList(),
                    timestamp = Instant.now()
                )
            )
        }

        val bestMatch = candidateInvoices.first()
        val confidence = calculateConfidence(bankStatement, bestMatch)

        return EdgeOutput(
            result = MatchProposal(
                invoice = bestMatch,
                bankStatement = bankStatement,
                confidence = confidence
            ),
            provenance = Provenance(
                modelName = "rule-based-matcher",
                prompt = "Match bank statement to invoice",
                rawResponse = "Best match: Invoice ${bestMatch.invoiceNumber}",
                steps = listOf(
                    ReasoningStep(1, "Parse bank statement", "Success"),
                    ReasoningStep(2, "Find customer", customer?.name ?: "Not found"),
                    ReasoningStep(3, "Filter candidates", "${candidateInvoices.size} found"),
                    ReasoningStep(4, "Select best match", bestMatch.invoiceNumber)
                ),
                timestamp = Instant.now()
            )
        )
    }

    private fun normalizeCompanyName(name: String): String {
        return name.replace(Regex("[株式会社（）()カ\\s]"), "")
    }

    private fun calculateConfidence(statement: BankStatement, invoice: Invoice): Double {
        val diff = (invoice.amount - statement.amount).abs()
        return when {
            diff == BigDecimal.ZERO -> 1.0
            diff < invoice.amount * BigDecimal("0.01") -> 0.95
            diff < invoice.amount * BigDecimal("0.05") -> 0.85
            else -> 0.7
        }
    }
}
```

#### 1.2 ReconciliationService（Shell層）

**ファイル**: `src/main/kotlin/com/example/reconciliation/shell/service/ReconciliationService.kt`

```kotlin
@Service
@Transactional
class ReconciliationService(
    private val matcher: SimpleReconciliationMatcher,
    private val snapshotManager: SnapshotManager,
    private val effectExecutor: EffectExecutor
) {
    private val logger = LoggerFactory.getLogger(ReconciliationService::class.java)

    /**
     * 銀行振込明細を解析して消込提案を生成
     */
    fun analyzeAndReconcile(
        statements: List<String>,
        executeEffects: Boolean = false
    ): Snapshot {
        logger.info("消込処理開始: {} 件の明細", statements.size)

        // 1. スナップショット作成
        val inputData = statements.joinToString("\n")
        val snapshot = snapshotManager.createSnapshot(inputData, "bank-statements")

        // 2. 各明細を処理
        val events = statements.mapIndexed { index, text ->
            processStatement(text, snapshot.id, index)
        }

        // 3. スナップショット更新（eventsを含める）
        // Note: Snapshotにeventsフィールドを追加する必要あり
        val updatedSnapshot = snapshot.copy(
            payload = """{"statements": ${statements.size}, "events": ${events.size}}"""
        )
        snapshotManager.saveSnapshot(updatedSnapshot)

        // 4. 副作用実行
        if (executeEffects) {
            events.forEach { event ->
                when (event) {
                    is ReconciliationEvent.Reconciled,
                    is ReconciliationEvent.PartiallyReconciled -> {
                        effectExecutor.execute(event)
                    }
                    else -> {}
                }
            }
        }

        return updatedSnapshot
    }

    private fun processStatement(
        text: String,
        snapshotId: String,
        lineNumber: Int
    ): ReconciliationEvent {
        return try {
            // Edge層（Matcher）
            val bankStatement = matcher.parseBankStatement(text)
            val customer = matcher.findMatchingCustomer(bankStatement.payerName)
            val candidates = matcher.findCandidateInvoices(bankStatement, customer)
            val proposalOutput = matcher.generateMatchProposal(bankStatement, candidates, customer)

            val proposal = proposalOutput.result ?: return ReconciliationEvent.ValidationFailed(
                invoiceId = "N/A",
                bankStatementId = bankStatement.id,
                reason = ValidationFailureReason.INSUFFICIENT_INFORMATION,
                details = proposalOutput.provenance.rawResponse
            )

            // Core層（検証）
            ReconciliationCore.calculateReconciliation(
                proposal = proposal,
                snapshotId = snapshotId,
                reconciledAt = Instant.now()
            )
        } catch (e: Exception) {
            logger.error("明細処理エラー: {}", e.message, e)
            ReconciliationEvent.ValidationFailed(
                invoiceId = "N/A",
                bankStatementId = "error-$lineNumber",
                reason = ValidationFailureReason.INSUFFICIENT_INFORMATION,
                details = e.message ?: "Unknown error"
            )
        }
    }
}
```

#### 1.3 ReconciliationController更新

**変更点**:
- ReconciliationServiceを注入
- モック実装を実際の実装に置き換え

#### 1.4 Snapshotモデルの拡張

`Snapshot`に`events: List<ReconciliationEvent>`フィールドを追加（またはペイロード内に含める）

### 動作確認

1. ビルド成功
2. サーバー起動
3. サンプルデータで消込実行
4. フロントエンドで結果表示

### コミット

```
Phase 1: Implement three-layer architecture with rule-based matching

- Add SimpleReconciliationMatcher (Edge layer replacement)
- Implement ReconciliationService (Shell layer orchestration)
- Update ReconciliationController to use service
- Working MVP without Embabel Agent
```

---

## Phase 2: Embabel Agent導入（段階的統合）

**目的**: Embabel Agentで非決定的処理を実装

**セッション推奨**: 2セッション（各2-3時間）

### Session 2.1: 単純なAgent

#### 2.1.1 BankStatementParserAgent

**ファイル**: `src/main/kotlin/com/example/reconciliation/edge/agent/BankStatementParserAgent.kt`

```kotlin
@Agent(description = "銀行振込明細のテキストを解析して構造化データに変換")
@Component
class BankStatementParserAgent {

    @AchievesGoal(description = "振込明細を BankStatement オブジェクトに変換")
    @Action
    fun parseBankStatement(statementText: String): BankStatement {
        // Embabelが自動的にLLMを呼び出してパース
        // 戻り値の型からLLMに期待する出力を推論
        // 実装は空でOK（Embabelが処理）
    }
}
```

**ポイント**:
- `@Agent`アノテーションでEmbabelに認識させる
- `@Action`メソッドは戻り値の型でLLMの出力を指定
- `@AchievesGoal`でエージェントのゴールを明示
- メソッド本体は空でOK（Embabelが自動実装）

#### 2.1.2 ReconciliationServiceの一部をAgent化

```kotlin
@Service
class ReconciliationService(
    private val parserAgent: BankStatementParserAgent, // 追加
    private val matcher: SimpleReconciliationMatcher,  // 残す
    ...
) {
    private fun processStatement(...): ReconciliationEvent {
        // Agent使用
        val bankStatement = parserAgent.parseBankStatement(text)

        // 既存のマッチャーを継続使用
        val customer = matcher.findMatchingCustomer(bankStatement.payerName)
        ...
    }
}
```

#### 2.1.3 動作確認

1. Agentが正しくLLMを呼び出すか
2. パース精度の確認
3. エラーハンドリング

### Session 2.2: 複数Actionの組み合わせ

#### 2.2.1 ReconciliationAgent（完全版）

**ファイル**: `src/main/kotlin/com/example/reconciliation/edge/agent/ReconciliationAgent.kt`

```kotlin
@Agent(description = "銀行振込明細を解析し、未払い請求書とマッチングする")
@Component
class ReconciliationAgent(
    private val invoiceRepository: InvoiceRepository,
    private val customerRepository: CustomerRepository
) {

    @Action(description = "銀行明細テキストを解析")
    fun parseBankStatement(text: String): BankStatement

    @Action(description = "振込人名から顧客を検索。表記ゆれ、略称に対応")
    fun findMatchingCustomer(payerName: String): Customer? {
        // LLMが顧客リストから最適な候補を選択
        val customers = customerRepository.findAll()
        // Embabelが自動的にLLMに顧客リストを渡して判定
    }

    @Action(description = "未払い請求書の中からマッチング候補を絞り込む")
    fun findCandidateInvoices(
        bankStatement: BankStatement,
        customer: Customer?
    ): List<Invoice> {
        val unpaidInvoices = invoiceRepository.findUnpaidInvoices()
        // LLMが金額、日付、顧客情報を考慮して候補を絞り込む
    }

    @AchievesGoal(description = "最適なマッチング提案を理由とともに生成")
    @Action
    fun generateMatchProposal(
        bankStatement: BankStatement,
        candidates: List<Invoice>,
        customer: Customer?
    ): MatchProposal?
}
```

**ポイント**:
- EmbabelのGOAPが自動的にActionを組み合わせてゴール達成
- リポジトリは通常のSpring DIで注入可能
- LLMに判断させる部分と決定論的な部分を明確に分離

#### 2.2.2 ReconciliationServiceの完全移行

```kotlin
@Service
class ReconciliationService(
    private val agent: ReconciliationAgent,  // Agentのみ使用
    private val snapshotManager: SnapshotManager,
    private val effectExecutor: EffectExecutor
) {
    private fun processStatement(...): ReconciliationEvent {
        // すべてAgentに委譲
        val bankStatement = agent.parseBankStatement(text)
        val customer = agent.findMatchingCustomer(bankStatement.payerName)
        val candidates = agent.findCandidateInvoices(bankStatement, customer)
        val proposal = agent.generateMatchProposal(bankStatement, candidates, customer)

        // Core層での検証は変わらず
        ...
    }
}
```

#### 2.2.3 動作確認

1. 複数Actionの連携動作
2. GOAP（Goal-Oriented Action Planning）の確認
3. 精度の検証（Phase 1のルールベースと比較）

### コミット

```
Phase 2: Integrate Embabel Agent for non-deterministic processing

- Implement BankStatementParserAgent
- Implement ReconciliationAgent with multiple actions
- Migrate ReconciliationService to use Agent
- Replace rule-based matcher with AI-powered matching
```

---

## Phase 3: 完全なEmbabel統合とProduction対応

**目的**: Embabelの全機能活用と本番運用準備

**セッション推奨**: 2-3セッション（各2-3時間）

### Session 3.1: Provenance完全統合

#### 3.1.1 EdgeOutputの活用

```kotlin
// Agentからの戻り値をEdgeOutputでラップ
@Action
fun generateMatchProposal(...): EdgeOutput<MatchProposal?>

// ReconciliationServiceで展開
val proposalOutput = agent.generateMatchProposal(...)
val proposal = proposalOutput.result
val provenance = proposalOutput.provenance

// Provenanceをログ/DBに記録
logger.info("AI reasoning: {}", provenance.reasoning)
```

#### 3.1.2 ProvenanceのSnapshotへの記録

```kotlin
data class Snapshot(
    val id: String,
    val payload: String,
    val createdAt: Instant,
    val contentType: String,
    val events: List<ReconciliationEvent>,
    val provenances: List<Provenance>  // 追加
)
```

#### 3.1.3 Provenance API

```kotlin
@GetMapping("/api/reconciliation/provenance/{snapshotId}")
fun getProvenance(@PathVariable snapshotId: String): ResponseEntity<List<Provenance>>
```

### Session 3.2: エラーハンドリング強化

#### 3.2.1 LLM呼び出し失敗時のフォールバック

```kotlin
@Service
class ReconciliationService(
    private val agent: ReconciliationAgent,
    private val fallbackMatcher: SimpleReconciliationMatcher  // Phase 1のMatcherを保持
) {
    private fun processStatement(...): ReconciliationEvent {
        return try {
            // Agentで処理
            processWithAgent(text, snapshotId)
        } catch (e: LlmException) {
            logger.warn("LLM failed, using fallback matcher", e)
            // ルールベースにフォールバック
            processWithFallback(text, snapshotId)
        }
    }
}
```

#### 3.2.2 タイムアウト設定

```kotlin
@Agent(
    description = "...",
    timeout = 30000  // 30秒
)
```

#### 3.2.3 リトライロジック

```kotlin
@Action(
    description = "...",
    retryPolicy = RetryPolicy(
        maxAttempts = 3,
        backoff = ExponentialBackoff(initial = 1000, max = 10000)
    )
)
```

### Session 3.3: テストとドキュメント

#### 3.3.1 Unit Test

```kotlin
@ExtendWith(MockitoExtension::class)
class SimpleReconciliationMatcherTest {
    @Test
    fun `should parse bank statement correctly`() {
        val text = "2024-01-15 100000 株式会社ログラス"
        val result = matcher.parseBankStatement(text)

        assertEquals(LocalDate.of(2024, 1, 15), result.transferDate)
        assertEquals(BigDecimal("100000"), result.amount)
    }
}
```

#### 3.3.2 Integration Test（Agent）

```kotlin
@SpringBootTest
class ReconciliationAgentTest {
    @Autowired
    lateinit var agent: ReconciliationAgent

    @Test
    fun `should parse bank statement using LLM`() {
        val text = "1月15日に株式会社ログラス様より10万円の振込"
        val result = agent.parseBankStatement(text)

        assertNotNull(result)
        assertEquals(BigDecimal("100000"), result.amount)
    }
}
```

#### 3.3.3 E2E Test

```kotlin
@SpringBootTest(webEnvironment = WebEnvironment.RANDOM_PORT)
@AutoConfigureMockMvc
class ReconciliationE2ETest {
    @Autowired
    lateinit var mockMvc: MockMvc

    @Test
    fun `should reconcile bank statements end-to-end`() {
        val request = ReconciliationRequestDto(
            statements = listOf("2024-01-15 100000 株式会社ログラス")
        )

        mockMvc.perform(
            post("/api/reconciliation/analyze")
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(request))
        )
            .andExpect(status().isOk)
            .andExpect(jsonPath("$.summary.reconciled").value(1))
    }
}
```

#### 3.3.4 APIドキュメント

Spring REST Docs または OpenAPI/Swagger でAPIドキュメント生成

### コミット

```
Phase 3: Complete Embabel integration with production readiness

- Integrate Provenance tracking and API
- Add LLM fallback mechanism
- Implement comprehensive error handling
- Add unit, integration, and E2E tests
- Generate API documentation
```

---

## 記事執筆用の構成案

### 第1部: 課題と設計（Phase 1ベース）

1. **B2B入金消込の課題**
   - 非定型データ（銀行明細）
   - 表記ゆれ、略称
   - 人手作業の限界

2. **三層アーキテクチャの提案**
   - Edge: 非決定的処理
   - Shell: オーケストレーション
   - Core: 純粋関数

3. **Phase 1の実装**
   - ルールベースMatcher
   - 動作するMVP
   - アーキテクチャの実証

### 第2部: Embabel導入（Phase 2ベース）

4. **非決定的処理の課題**
   - ルールベースの限界
   - LLMの必要性

5. **Embabel Agent Framework**
   - GOAP（Goal-Oriented Action Planning）
   - @Agent, @Action, @AchievesGoal
   - Spring Boot統合

6. **段階的な導入**
   - 単純なAgent（Parser）
   - 複数Actionの組み合わせ
   - 完全移行

### 第3部: Production対応（Phase 3ベース）

7. **透明性の確保**
   - Provenance記録
   - AI推論の可視化

8. **信頼性の向上**
   - エラーハンドリング
   - フォールバック機構
   - テスト戦略

9. **まとめと今後の展望**

---

## 参考資料

- [Embabel Agent Framework](https://github.com/embabel/embabel-agent)
- [三層アーキテクチャ解説](https://zenn.dev/loglass)
- [Spring Boot with Kotlin](https://spring.io/guides/tutorials/spring-boot-kotlin/)

---

**最終更新**: 2025-12-24
**ステータス**: Phase 2.1 完了、Phase 2.2 調査中
