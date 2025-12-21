package com.example.reconciliation.shell.repository

import com.example.reconciliation.domain.model.Customer
import com.example.reconciliation.shell.repository.entity.CustomerEntity
import org.springframework.data.jpa.repository.JpaRepository
import org.springframework.stereotype.Repository

@Repository
interface CustomerJpaRepository : JpaRepository<CustomerEntity, String>

/**
 * 顧客リポジトリ（Shell層）
 */
@Repository
class CustomerRepository(
    private val jpaRepository: CustomerJpaRepository
) {
    fun findById(id: String): Customer? {
        return jpaRepository.findById(id).map { it.toDomain() }.orElse(null)
    }

    fun findAll(): List<Customer> {
        return jpaRepository.findAll().map { it.toDomain() }
    }

    fun save(customer: Customer): Customer {
        val entity = CustomerEntity.fromDomain(customer)
        return jpaRepository.save(entity).toDomain()
    }
}
