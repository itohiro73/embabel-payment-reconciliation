package com.example.reconciliation.shell.repository.entity

import com.example.reconciliation.domain.snapshot.Snapshot
import jakarta.persistence.*
import java.time.Instant

@Entity
@Table(name = "snapshots")
data class SnapshotEntity(
    @Id
    val id: String,  // BLAKE3 hash

    @Column(nullable = false, columnDefinition = "TEXT")
    val payload: String,  // JCS normalized JSON

    @Column(nullable = false)
    val createdAt: Instant,

    @Column(nullable = false)
    val contentType: String
) {
    fun toDomain(): Snapshot = Snapshot(
        id = id,
        payload = payload,
        createdAt = createdAt,
        contentType = contentType
    )

    companion object {
        fun fromDomain(snapshot: Snapshot): SnapshotEntity = SnapshotEntity(
            id = snapshot.id,
            payload = snapshot.payload,
            createdAt = snapshot.createdAt,
            contentType = snapshot.contentType
        )
    }
}
