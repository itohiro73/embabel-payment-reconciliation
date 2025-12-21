package com.example.reconciliation.core

import com.example.reconciliation.domain.model.BankStatement
import com.example.reconciliation.domain.model.Invoice
import com.example.reconciliation.domain.model.InvoiceStatus
import com.example.reconciliation.domain.proposal.MatchProposal
import com.example.reconciliation.domain.snapshot.ReconciliationEvent
import com.example.reconciliation.domain.snapshot.ValidationFailureReason
import io.kotest.core.spec.style.DescribeSpec
import io.kotest.matchers.should
import io.kotest.matchers.shouldBe
import io.kotest.matchers.types.beInstanceOf
import java.math.BigDecimal
import java.time.Instant
import java.time.LocalDate

class ReconciliationCoreTest : DescribeSpec({

    val invoice = Invoice(
        id = "INV001",
        invoiceNumber = "2024-001",
        customerId = "CUST001",
        amount = BigDecimal("100000"),
        status = InvoiceStatus.UNPAID,
        issueDate = LocalDate.of(2024, 1, 1),
        dueDate = LocalDate.of(2024, 2, 1)
    )

    val bankStatement = BankStatement(
        id = "BANK001",
        amount = BigDecimal("100000"),
        payerName = "株式会社テスト",
        transferDate = LocalDate.of(2024, 1, 15),
        rawText = "2024/01/15 100,000円 株式会社テスト"
    )

    val matchProposal = MatchProposal(
        bankStatement = bankStatement,
        invoice = invoice,
        confidence = 0.95,
        reasoning = "請求額と振込額が一致"
    )

    val reconciledAt = Instant.parse("2024-01-15T10:00:00Z")
    val snapshotId = "SNAP001"

    describe("ReconciliationCore.validateMatch") {
        it("should validate successfully when invoice is UNPAID and amounts match") {
            val result = ReconciliationCore.validateMatch(matchProposal)

            result should beInstanceOf<arrow.core.Either.Right<MatchProposal>>()
        }

        it("should fail validation when invoice is not UNPAID") {
            val paidProposal = matchProposal.copy(
                invoice = invoice.copy(status = InvoiceStatus.PAID)
            )

            val result = ReconciliationCore.validateMatch(paidProposal)

            result should beInstanceOf<arrow.core.Either.Left<*>>()
        }

        it("should fail validation when amounts differ beyond tolerance") {
            val mismatchProposal = matchProposal.copy(
                bankStatement = bankStatement.copy(amount = BigDecimal("95000"))
            )

            val result = ReconciliationCore.validateMatch(mismatchProposal)

            result should beInstanceOf<arrow.core.Either.Left<*>>()
        }

        it("should validate successfully when amounts differ within tolerance") {
            val partialProposal = matchProposal.copy(
                bankStatement = bankStatement.copy(amount = BigDecimal("99500"))
            )

            val result = ReconciliationCore.validateMatch(partialProposal)

            result should beInstanceOf<arrow.core.Either.Right<MatchProposal>>()
        }
    }

    describe("ReconciliationCore.calculateReconciliation") {
        it("should create Reconciled event when amounts match exactly") {
            val event = ReconciliationCore.calculateReconciliation(
                proposal = matchProposal,
                snapshotId = snapshotId,
                reconciledAt = reconciledAt
            )

            event should beInstanceOf<ReconciliationEvent.Reconciled>()
            val reconciled = event as ReconciliationEvent.Reconciled
            reconciled.invoiceId shouldBe "INV001"
            reconciled.bankStatementId shouldBe "BANK001"
            reconciled.amount shouldBe BigDecimal("100000")
            reconciled.snapshotId shouldBe snapshotId
        }

        it("should create PartiallyReconciled event when amounts differ within tolerance") {
            val partialProposal = matchProposal.copy(
                bankStatement = bankStatement.copy(amount = BigDecimal("99500"))
            )

            val event = ReconciliationCore.calculateReconciliation(
                proposal = partialProposal,
                snapshotId = snapshotId,
                reconciledAt = reconciledAt
            )

            event should beInstanceOf<ReconciliationEvent.PartiallyReconciled>()
            val partial = event as ReconciliationEvent.PartiallyReconciled
            partial.expectedAmount shouldBe BigDecimal("100000")
            partial.actualAmount shouldBe BigDecimal("99500")
            partial.difference shouldBe BigDecimal("500")
        }

        it("should create ValidationFailed event when invoice is not UNPAID") {
            val paidProposal = matchProposal.copy(
                invoice = invoice.copy(status = InvoiceStatus.PAID)
            )

            val event = ReconciliationCore.calculateReconciliation(
                proposal = paidProposal,
                snapshotId = snapshotId,
                reconciledAt = reconciledAt
            )

            event should beInstanceOf<ReconciliationEvent.ValidationFailed>()
            val failed = event as ReconciliationEvent.ValidationFailed
            failed.reason shouldBe ValidationFailureReason.INVOICE_NOT_UNPAID
        }

        it("should create ValidationFailed event when amounts mismatch") {
            val mismatchProposal = matchProposal.copy(
                bankStatement = bankStatement.copy(amount = BigDecimal("50000"))
            )

            val event = ReconciliationCore.calculateReconciliation(
                proposal = mismatchProposal,
                snapshotId = snapshotId,
                reconciledAt = reconciledAt
            )

            event should beInstanceOf<ReconciliationEvent.ValidationFailed>()
            val failed = event as ReconciliationEvent.ValidationFailed
            failed.reason shouldBe ValidationFailureReason.AMOUNT_MISMATCH
        }

        it("should be deterministic - same input produces same output") {
            val event1 = ReconciliationCore.calculateReconciliation(
                proposal = matchProposal,
                snapshotId = snapshotId,
                reconciledAt = reconciledAt
            )

            val event2 = ReconciliationCore.calculateReconciliation(
                proposal = matchProposal,
                snapshotId = snapshotId,
                reconciledAt = reconciledAt
            )

            event1 shouldBe event2
        }
    }
})
