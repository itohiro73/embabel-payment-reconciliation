package com.example.reconciliation.domain.proposal

import kotlinx.serialization.Serializable

/**
 * Edge層の出力ラッパー
 *
 * 非決定論的な処理の結果を、必ずProvenanceと共に返す
 * ジェネリック型Tで任意の結果型をサポート
 */
@Serializable
data class EdgeOutput<T>(
    val result: T,
    val provenance: Provenance
)
