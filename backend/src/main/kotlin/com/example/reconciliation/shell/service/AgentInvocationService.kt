package com.example.reconciliation.shell.service

import com.embabel.agent.core.AgentPlatform
import com.embabel.agent.core.ProcessOptions
import com.embabel.agent.api.common.autonomy.AgentInvocation
import org.slf4j.LoggerFactory
import org.springframework.stereotype.Service

/**
 * Embabel Agent Platformを使用してAgentをプログラマティックに呼び出すサービス
 *
 * Phase 2.2.1: AgentPlatformの統合
 *
 * このサービスは以下を提供:
 * - AgentInvocation APIによるタイプセーフなAgent呼び出し
 * - Provenance情報の取得（透明性確保）
 * - エラーハンドリング
 * - ログ出力設定
 *
 * Spring DIベースの直接Agent注入からの移行:
 * - Before: @Autowired private var agent: SomeAgent
 * - After: agentInvocationService.invokeAgent(SomeAgent::class.java, input, OutputType::class.java)
 *
 * メリット:
 * - Embabel GOAPフレームワークによる自動Action連携
 * - Provenance情報の自動記録
 * - 複数Agentの統一的な呼び出しインターフェース
 */
@Service
class AgentInvocationService(
    private val agentPlatform: AgentPlatform
) {
    private val logger = LoggerFactory.getLogger(AgentInvocationService::class.java)

    /**
     * Agentを呼び出してoutputTypeの結果を取得
     *
     * Embabel AgentInvocation.create() を使用したシンプルな呼び出し
     *
     * @param input Agent への入力データ
     * @param outputClass 期待する出力型
     * @return Agent実行結果
     */
    fun <T : Any> invokeAgent(
        input: Any,
        outputClass: Class<T>
    ): T {
        logger.info("Invoking agent with input type: {}, output type: {}",
            input::class.simpleName,
            outputClass.simpleName
        )

        try {
            // シンプルなcreate()メソッドを使用
            val invocation: AgentInvocation<T> = AgentInvocation.create(agentPlatform, outputClass)

            val result = invocation.invoke(input)

            logger.info("Agent invocation successful, result type: {}", result::class.simpleName)
            return result

        } catch (e: Exception) {
            logger.error("Agent invocation failed for output type {}: {}",
                outputClass.simpleName,
                e.message,
                e
            )
            throw AgentInvocationException(
                "Failed to invoke agent with output type ${outputClass.simpleName}",
                e
            )
        }
    }

}

/**
 * Agent呼び出し時の例外
 */
class AgentInvocationException(
    message: String,
    cause: Throwable? = null
) : RuntimeException(message, cause)
