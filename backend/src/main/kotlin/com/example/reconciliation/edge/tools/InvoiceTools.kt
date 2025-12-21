package com.example.reconciliation.edge.tools

import com.embabel.agent.Tool
import com.example.reconciliation.domain.model.Invoice
import com.example.reconciliation.domain.model.InvoiceStatus
import com.example.reconciliation.shell.repository.InvoiceRepository
import org.springframework.stereotype.Component

/**
 * 請求書操作ツール（Embabelツール）
 *
 * LLMやアクションから請求書データにアクセスするためのツール
 */
@Component
class InvoiceTools(
    private val invoiceRepository: InvoiceRepository
) {
    /**
     * 未払い請求書をすべて取得
     */
    @Tool(description = "Get all unpaid invoices")
    fun getUnpaidInvoices(): List<Invoice> {
        return invoiceRepository.findUnpaidInvoices()
    }

    /**
     * 顧客IDで請求書を検索
     */
    @Tool(description = "Find invoices by customer ID")
    fun findInvoicesByCustomer(customerId: String): List<Invoice> {
        return invoiceRepository.findByCustomerId(customerId)
    }

    /**
     * 請求書IDで取得
     */
    @Tool(description = "Get invoice by ID")
    fun getInvoiceById(invoiceId: String): Invoice? {
        return invoiceRepository.findById(invoiceId)
    }

    /**
     * ステータスで請求書をフィルタリング
     */
    @Tool(description = "Filter invoices by status")
    fun filterByStatus(invoices: List<Invoice>, status: InvoiceStatus): List<Invoice> {
        return invoices.filter { it.status == status }
    }
}
