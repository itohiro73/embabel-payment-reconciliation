package com.example.reconciliation.shell.repository.entity

import com.example.reconciliation.domain.model.Invoice
import com.example.reconciliation.domain.model.InvoiceStatus
import jakarta.persistence.*
import java.math.BigDecimal
import java.time.LocalDate

@Entity
@Table(name = "invoices")
data class InvoiceEntity(
    @Id
    val id: String,

    @Column(nullable = false, unique = true)
    val invoiceNumber: String,

    @Column(nullable = false)
    val customerId: String,

    @Column(nullable = false, precision = 19, scale = 2)
    val amount: BigDecimal,

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    val status: InvoiceStatus,

    @Column(nullable = false)
    val issueDate: LocalDate,

    @Column(nullable = false)
    val dueDate: LocalDate,

    @Column(length = 1000)
    val description: String? = null
) {
    fun toDomain(): Invoice = Invoice(
        id = id,
        invoiceNumber = invoiceNumber,
        customerId = customerId,
        amount = amount,
        status = status,
        issueDate = issueDate,
        dueDate = dueDate,
        description = description
    )

    companion object {
        fun fromDomain(invoice: Invoice): InvoiceEntity = InvoiceEntity(
            id = invoice.id,
            invoiceNumber = invoice.invoiceNumber,
            customerId = invoice.customerId,
            amount = invoice.amount,
            status = invoice.status,
            issueDate = invoice.issueDate,
            dueDate = invoice.dueDate,
            description = invoice.description
        )
    }
}
