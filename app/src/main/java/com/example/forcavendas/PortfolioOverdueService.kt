package com.example.forcavendas

import org.json.JSONArray

object PortfolioOverdueService {
    internal data class ClientBalance(
        val id: String,
        val openAmount: Double,
        val overdueAmount: Double
    )

    data class Summary(
        val totalClients: Int,
        val overdueClients: Int,
        val overdueAmount: Double,
        val openAmount: Double
    ) {
        val overdueClientPercent: Int
            get() = if (totalClients > 0) {
                kotlin.math.round(overdueClients * 100.0 / totalClients).toInt()
            } else {
                0
            }

        val impactPercent: Int
            get() = if (openAmount > 0.0) {
                kotlin.math.round(overdueAmount * 100.0 / openAmount).toInt()
                    .coerceIn(0, 100)
            } else {
                0
            }
    }

    fun summarize(response: String?): Summary {
        if (response.isNullOrBlank()) return Summary(0, 0, 0.0, 0.0)

        val clients = JSONArray(response)
        val balances = (0 until clients.length()).mapNotNull { index ->
            val client = clients.optJSONObject(index) ?: return@mapNotNull null
            ClientBalance(
                id = client.optString("EntidadeId").trim(),
                openAmount = parseAmount(client.optString("EntidadeVlrTituloAberto")),
                overdueAmount = parseAmount(client.optString("EntidadeVlrTituloAtraso"))
            )
        }
        return summarizeBalances(balances)
    }

    internal fun summarizeBalances(balances: List<ClientBalance>): Summary {
        val uniqueClientIds = mutableSetOf<String>()
        var totalClients = 0
        var overdueClients = 0
        var overdueAmount = 0.0
        var openAmount = 0.0

        balances.forEach { balance ->
            if (balance.id.isNotBlank()) {
                if (!uniqueClientIds.add(balance.id)) return@forEach
            }
            totalClients++

            val overdue = balance.overdueAmount
            val open = balance.openAmount
            overdueAmount += overdue.coerceAtLeast(0.0)
            openAmount += open.coerceAtLeast(0.0)
            if (overdue > 0.0) overdueClients++
        }

        return Summary(
            totalClients = totalClients,
            overdueClients = overdueClients,
            overdueAmount = overdueAmount,
            openAmount = openAmount
        )
    }

    internal fun parseAmount(rawValue: String): Double {
        val value = rawValue.trim().replace("R$", "").replace(" ", "")
        if (value.isBlank() || value == "null") return 0.0

        val normalized = if (value.contains(',')) {
            value.replace(".", "").replace(',', '.')
        } else {
            value
        }
        return normalized.toDoubleOrNull() ?: 0.0
    }
}
