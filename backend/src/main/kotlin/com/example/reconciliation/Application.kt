package com.example.reconciliation

import com.embabel.agent.config.annotation.EnableAgents
import org.springframework.boot.autoconfigure.SpringBootApplication
import org.springframework.boot.runApplication

@SpringBootApplication
@EnableAgents
class ReconciliationApplication

fun main(args: Array<String>) {
    runApplication<ReconciliationApplication>(*args)
}
