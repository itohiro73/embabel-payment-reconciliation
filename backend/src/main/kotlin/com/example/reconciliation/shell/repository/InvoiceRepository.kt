package com.example.reconciliation.shell.repository

import com.example.reconciliation.domain.model.Invoice
import com.example.reconciliation.domain.model.InvoiceStatus
import com.example.reconciliation.shell.repository.entity.InvoiceEntity
import org.springframework.data.jpa.repository.JpaRepository
import org.springframework.stereotype.Repository

@Repository
interface InvoiceJpaRepository : JpaRepository<InvoiceEntity, String> {
    fun findByStatus(status: InvoiceStatus): List<InvoiceEntity>
    fun findByCustomerId(customerId: String): List<InvoiceEntity>
    fun findByStatusAndCustomerId(status: InvoiceStatus, customerId: String): List<InvoiceEntity>
}

/**
 * 請求書リポジトリ（Shell層）
 *
 * DBアクセスを担当するが、ビジネスロジックは持たない
 */
@Repository
class InvoiceRepository(
    private val jpaRepository: InvoiceJpaRepository
) {
    fun findById(id: String): Invoice? {
        return jpaRepository.findById(id).map { it.toDomain() }.orElse(null)
    }

    fun findAll(): List<Invoice> {
        return jpaRepository.findAll().map { it.toDomain() }
    }

    fun findByStatus(status: InvoiceStatus): List<Invoice> {
        return jpaRepository.findByStatus(status).map { it.toDomain() }
    }

    fun findUnpaidInvoices(): List<Invoice> {
        return findByStatus(InvoiceStatus.UNPAID)
    }

    fun findByCustomerId(customerId: String): List<Invoice> {
        return jpaRepository.findByCustomerId(customerId).map { it.toDomain() }
    }

    fun save(invoice: Invoice): Invoice {
        val entity = InvoiceEntity.fromDomain(invoice)
        return jpaRepository.save(entity).toDomain()
    }

    fun updateStatus(invoiceId: String, newStatus: InvoiceStatus): Invoice? {
        return findById(invoiceId)?.let { invoice ->
            val updated = invoice.copy(status = newStatus)
            save(updated)
        }
    }
}
