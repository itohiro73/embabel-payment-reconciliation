package com.example.reconciliation.domain.snapshot

import java.time.Instant

/**
 * 消込処理のスナップショット
 *
 * Snapshotに加えて、処理結果のイベントリストを保持
 */
data class ReconciliationSnapshot(
    val id: String,
    val inputPayload: String,  // 元の入力（銀行明細テキスト）
    val events: List<ReconciliationEvent>,
    val createdAt: Instant
) {
    /**
     * 基底Snapshotに変換
     */
    fun toSnapshot(): Snapshot {
        return Snapshot(
            id = id,
            payload = inputPayload,
            createdAt = createdAt,
            contentType = "ReconciliationSnapshot"
        )
    }

    companion object {
        /**
         * Snapshotから復元
         */
        fun fromSnapshot(snapshot: Snapshot, events: List<ReconciliationEvent>): ReconciliationSnapshot {
            return ReconciliationSnapshot(
                id = snapshot.id,
                inputPayload = snapshot.payload,
                events = events,
                createdAt = snapshot.createdAt
            )
        }
    }
}
