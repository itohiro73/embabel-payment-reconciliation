package com.example.reconciliation.api.dto

import com.fasterxml.jackson.annotation.JsonProperty

/**
 * 消込リクエストDTO
 */
data class ReconciliationRequestDto(
    @JsonProperty("rawBankStatements")
    val rawBankStatements: String
)
