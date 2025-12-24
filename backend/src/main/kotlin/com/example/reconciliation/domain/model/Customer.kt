package com.example.reconciliation.domain.model

import kotlinx.serialization.Serializable

/**
 * 顧客エンティティ
 *
 * aliases: LLMマッチング用の顧客名バリエーション
 * 例: "株式会社XYZカンパニー", "XYZカンパニー", "XYZ Company", "XYZ COMPANY"
 */
@Serializable
data class Customer(
    val id: String,
    val name: String,
    val aliases: List<String> = emptyList(),
    val email: String? = null,
    val phone: String? = null
)
