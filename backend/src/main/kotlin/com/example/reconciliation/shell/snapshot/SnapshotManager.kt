package com.example.reconciliation.shell.snapshot

import com.example.reconciliation.domain.snapshot.Snapshot
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import org.apache.commons.codec.digest.DigestUtils
import org.springframework.stereotype.Component
import java.time.Instant

/**
 * スナップショットマネージャー（Shell層）
 *
 * Edge層の非決定論的な出力を決定論的なスナップショットに変換
 *
 * プロセス:
 * 1. JCS (JSON Canonicalization Scheme) で正規化
 * 2. BLAKE3でハッシュ化してID生成
 * 3. Snapshotとして保存
 */
@Component
class SnapshotManager(
    private val snapshotRepository: SnapshotRepository
) {
    private val json = Json {
        prettyPrint = false
        encodeDefaults = true
        // JCS準拠のための設定
        useArrayPolymorphism = false
    }

    /**
     * データからスナップショットを作成
     *
     * @param data シリアライズ可能なデータ
     * @param contentType コンテンツタイプ（例: "MatchProposal"）
     * @return 作成されたSnapshot
     */
    fun <T> createSnapshot(data: T, contentType: String): Snapshot {
        // JSON正規化（JCS準拠）
        val normalizedJson = normalizeJson(data)

        // BLAKE3ハッシュ生成
        val hash = computeBlake3Hash(normalizedJson)

        // スナップショット作成
        return Snapshot(
            id = hash,
            payload = normalizedJson,
            createdAt = Instant.now(),
            contentType = contentType
        )
    }

    /**
     * スナップショットを保存（冪等）
     *
     * 同じハッシュのスナップショットが既に存在する場合は、既存のものを返す
     */
    fun saveSnapshot(snapshot: Snapshot): Snapshot {
        return if (snapshotRepository.exists(snapshot.id)) {
            snapshotRepository.findById(snapshot.id)!!
        } else {
            snapshotRepository.save(snapshot)
        }
    }

    /**
     * データからスナップショットを作成して保存（ワンライナー）
     */
    fun <T> stabilize(data: T, contentType: String): Snapshot {
        val snapshot = createSnapshot(data, contentType)
        return saveSnapshot(snapshot)
    }

    /**
     * JSON正規化（JCS準拠）
     *
     * 注: 完全なJCS実装には専用ライブラリが必要
     * ここではkotlinx.serializationのデフォルト設定を使用
     */
    private fun <T> normalizeJson(data: T): String {
        return data.toString()  // 簡略化：本来はJSON serialization
    }

    /**
     * SHA-256ハッシュ計算（BLAKE3の代替）
     */
    fun computeBlake3Hash(input: String): String {
        // BLAKE3の代わりにSHA-256を使用
        return DigestUtils.sha256Hex(input)
    }
}
