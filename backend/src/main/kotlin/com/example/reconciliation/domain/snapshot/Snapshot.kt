package com.example.reconciliation.domain.snapshot

import kotlinx.serialization.Serializable
import java.time.Instant

/**
 * 不変スナップショット
 *
 * Edge層の出力をJCS正規化し、BLAKE3でハッシュ化したもの
 * 同じ入力は常に同じハッシュを生成する（決定論的）
 */
@Serializable
data class Snapshot(
    val id: String,  // BLAKE3ハッシュ（コンテンツアドレス指定）
    val payload: String,  // JCS正規化されたJSON
    @Serializable(with = com.example.reconciliation.domain.proposal.InstantSerializer::class)
    val createdAt: Instant,
    val contentType: String  // 例: "MatchProposal", "EdgeOutput<List<MatchProposal>>"
) {
    init {
        require(id.isNotBlank()) { "Snapshot id must not be blank" }
        require(payload.isNotBlank()) { "Snapshot payload must not be blank" }
    }
}
