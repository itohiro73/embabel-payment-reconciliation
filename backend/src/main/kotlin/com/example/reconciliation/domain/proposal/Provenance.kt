package com.example.reconciliation.domain.proposal

import kotlinx.serialization.Serializable
import java.time.Instant

/**
 * AI推論証跡
 *
 * 非決定論的な処理の透明性を確保するため、
 * すべてのLLM出力に付与される推論過程の記録
 */
@Serializable
data class Provenance(
    val modelName: String,
    val prompt: String,
    val rawResponse: String,
    val steps: List<ReasoningStep>,
    @Serializable(with = InstantSerializer::class)
    val timestamp: Instant,
    val temperature: Double? = null,
    val tokens: TokenUsage? = null
)

@Serializable
data class ReasoningStep(
    val stepNumber: Int,
    val description: String,
    val outcome: String
)

@Serializable
data class TokenUsage(
    val promptTokens: Int,
    val completionTokens: Int,
    val totalTokens: Int
)
