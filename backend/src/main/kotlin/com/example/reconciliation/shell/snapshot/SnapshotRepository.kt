package com.example.reconciliation.shell.snapshot

import com.example.reconciliation.domain.snapshot.Snapshot
import com.example.reconciliation.shell.repository.entity.SnapshotEntity
import org.springframework.data.jpa.repository.JpaRepository
import org.springframework.stereotype.Repository

@Repository
interface SnapshotJpaRepository : JpaRepository<SnapshotEntity, String>

/**
 * スナップショットリポジトリ（Shell層）
 *
 * 不変なスナップショットの永続化
 */
@Repository
class SnapshotRepository(
    private val jpaRepository: SnapshotJpaRepository
) {
    fun findById(id: String): Snapshot? {
        return jpaRepository.findById(id).map { it.toDomain() }.orElse(null)
    }

    fun save(snapshot: Snapshot): Snapshot {
        val entity = SnapshotEntity.fromDomain(snapshot)
        return jpaRepository.save(entity).toDomain()
    }

    fun exists(id: String): Boolean {
        return jpaRepository.existsById(id)
    }
}
