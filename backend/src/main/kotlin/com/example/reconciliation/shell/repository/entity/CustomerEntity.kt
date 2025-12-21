package com.example.reconciliation.shell.repository.entity

import com.example.reconciliation.domain.model.Customer
import jakarta.persistence.*

@Entity
@Table(name = "customers")
data class CustomerEntity(
    @Id
    val id: String,

    @Column(nullable = false)
    val name: String,

    @ElementCollection(fetch = FetchType.EAGER)
    @CollectionTable(name = "customer_aliases", joinColumns = [JoinColumn(name = "customer_id")])
    @Column(name = "alias")
    val aliases: List<String> = emptyList(),

    @Column
    val email: String? = null,

    @Column
    val phone: String? = null
) {
    fun toDomain(): Customer = Customer(
        id = id,
        name = name,
        aliases = aliases,
        email = email,
        phone = phone
    )

    companion object {
        fun fromDomain(customer: Customer): CustomerEntity = CustomerEntity(
            id = customer.id,
            name = customer.name,
            aliases = customer.aliases,
            email = customer.email,
            phone = customer.phone
        )
    }
}
