package com.example.reconciliation.core.validation

import arrow.core.Either
import com.example.reconciliation.domain.model.Invoice
import com.example.reconciliation.domain.model.InvoiceStatus
import io.kotest.core.spec.style.DescribeSpec
import io.kotest.matchers.should
import io.kotest.matchers.shouldBe
import io.kotest.matchers.types.beInstanceOf
import java.math.BigDecimal
import java.time.LocalDate

class InvoiceValidatorTest : DescribeSpec({

    describe("InvoiceValidator.validateInvoiceForReconciliation") {
        val unpaidInvoice = Invoice(
            id = "INV001",
            invoiceNumber = "2024-001",
            customerId = "CUST001",
            amount = BigDecimal("100000"),
            status = InvoiceStatus.UNPAID,
            issueDate = LocalDate.of(2024, 1, 1),
            dueDate = LocalDate.of(2024, 2, 1)
        )

        it("should return Right when invoice is UNPAID") {
            val result = InvoiceValidator.validateInvoiceForReconciliation(unpaidInvoice)

            result shouldBe Either.Right(unpaidInvoice)
        }

        it("should return Left when invoice is PAID") {
            val paidInvoice = unpaidInvoice.copy(status = InvoiceStatus.PAID)
            val result = InvoiceValidator.validateInvoiceForReconciliation(paidInvoice)

            result should beInstanceOf<Either.Left<ValidationError.InvoiceNotUnpaid>>()
        }

        it("should return Left when invoice is CANCELLED") {
            val cancelledInvoice = unpaidInvoice.copy(status = InvoiceStatus.CANCELLED)
            val result = InvoiceValidator.validateInvoiceForReconciliation(cancelledInvoice)

            result should beInstanceOf<Either.Left<ValidationError.InvoiceNotUnpaid>>()
        }

        it("should return Left when invoice is OVERDUE") {
            val overdueInvoice = unpaidInvoice.copy(status = InvoiceStatus.OVERDUE)
            val result = InvoiceValidator.validateInvoiceForReconciliation(overdueInvoice)

            result should beInstanceOf<Either.Left<ValidationError.InvoiceNotUnpaid>>()
        }
    }

    describe("InvoiceValidator.validateInvoiceExists") {
        val invoice = Invoice(
            id = "INV001",
            invoiceNumber = "2024-001",
            customerId = "CUST001",
            amount = BigDecimal("100000"),
            status = InvoiceStatus.UNPAID,
            issueDate = LocalDate.of(2024, 1, 1),
            dueDate = LocalDate.of(2024, 2, 1)
        )

        it("should return Right when invoice exists") {
            val result = InvoiceValidator.validateInvoiceExists(invoice, "INV001")

            result shouldBe Either.Right(invoice)
        }

        it("should return Left when invoice is null") {
            val result = InvoiceValidator.validateInvoiceExists(null, "INV001")

            result should beInstanceOf<Either.Left<ValidationError.InvoiceNotFound>>()
        }
    }
})
