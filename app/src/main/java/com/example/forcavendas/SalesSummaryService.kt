package com.example.forcavendas

import org.json.JSONArray
import org.json.JSONObject
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Locale

object SalesSummaryService {
    data class OrderSale(
        val clientId: String,
        val clientName: String,
        val date: String,
        val total: Double,
        val items: List<ProductSale>
    )

    data class ProductSale(
        val groupId: String,
        val weight: Double,
        val value: Double,
        val isBonus: Boolean = false
    )

    data class MonthSummary(
        val key: String,
        val label: String,
        val weight: Double,
        val value: Double
    )

    data class Result(
        val totalWeight: Double,
        val totalValue: Double,
        val months: List<MonthSummary>
    )

    fun fromOrders(orders: List<ERPOrderLocalRepository.ERPOrder>): List<OrderSale> =
        orders.map { order ->
            val json = order.json.optJSONObject("sdtPedidoAppVenda") ?: order.json
            val items = json.optJSONArray("ItemPedido")
                ?: json.optJSONArray("PedidoProdutos")
                ?: json.optJSONArray("PedidoItens")
                ?: JSONArray()
            OrderSale(
                clientId = order.clientId,
                clientName = order.clientName,
                date = firstString(json, "PedidoDtEmissao", "PedidoDtCadastro"),
                total = order.total,
                items = (0 until items.length()).mapNotNull { index ->
                    items.optJSONObject(index)?.let { item ->
                        val quantity = number(item, "ItemPedidoQtde", "ProdutoQuantidade", "Quantidade")
                        val explicitValue = number(
                            item,
                            "ItemPedidoVlrTotal",
                            "ItemPedidoVlrBruto",
                            "ItemPedidoValorTotal"
                        )
                        val unitValue = number(item, "ItemPedidoVlrOriginal")
                        ProductSale(
                            groupId = firstString(
                                item,
                                "ItemPedidoProdutoGrupoId",
                                "ProdutoGrupoId"
                            ),
                            weight = number(
                                item,
                                "ItemPedidoProdutoPesoLiq",
                                "ProdutoPeso",
                                "ItemPedidoProdutoPeso"
                            ) * quantity,
                            value = if (explicitValue > 0.0) explicitValue else unitValue * quantity,
                            isBonus = number(
                                item,
                                "ItemPedidoAceite",
                                "ItemPedidoAluminioAceite"
                            ) > 0.0
                        )
                    }
                }
            )
        }

    fun summarize(
        sales: List<OrderSale>,
        allowedClientIds: Set<String>,
        clientId: String? = null,
        groupId: String? = null,
        periodMonths: Int = 3,
        now: Calendar = Calendar.getInstance()
    ): Result {
        val monthKeys = (periodMonths - 1 downTo 0).map { offset ->
            (now.clone() as Calendar).apply {
                add(Calendar.MONTH, -offset)
                set(Calendar.DAY_OF_MONTH, 1)
            }.let {
                SimpleDateFormat("yyyy-MM", Locale.US).format(it.time)
            }
        }
        val allowedMonths = monthKeys.toSet()
        val totals = LinkedHashMap<String, MutablePair>().apply {
            monthKeys.forEach { put(it, MutablePair()) }
        }
        var totalWeight = 0.0
        var totalValue = 0.0

        sales.forEach { sale ->
            if (allowedClientIds.isNotEmpty() && sale.clientId !in allowedClientIds) return@forEach
            if (!clientId.isNullOrBlank() && sale.clientId != clientId) return@forEach
            val month = parseMonth(sale.date) ?: return@forEach
            if (month !in allowedMonths) return@forEach

            val selectedItems = sale.items.filter {
                groupId.isNullOrBlank() || it.groupId == groupId
            }
            val weight = selectedItems.sumOf { it.weight }
            val value = selectedItems.filterNot { it.isBonus }.sumOf { it.value }
            totals[month]?.let {
                it.weight += weight
                it.value += value
            }
            totalWeight += weight
            totalValue += value
        }

        val labelFormat = SimpleDateFormat("MMM/yy", Locale("pt", "BR"))
        val parser = SimpleDateFormat("yyyy-MM", Locale.US)
        return Result(
            totalWeight = totalWeight,
            totalValue = totalValue,
            months = monthKeys.map { key ->
                val amount = totals.getValue(key)
                MonthSummary(
                    key = key,
                    label = labelFormat.format(parser.parse(key)!!).replaceFirstChar { it.uppercase() },
                    weight = amount.weight,
                    value = amount.value
                )
            }
        )
    }

    fun summarizePeriod(
        sales: List<OrderSale>,
        allowedClientIds: Set<String>,
        startDate: String,
        endDate: String,
        clientId: String? = null,
        groupId: String? = null
    ): Result {
        val start = parseDate(startDate)
        val end = parseDate(endDate)
        if (start == null || end == null || start.after(end)) {
            return Result(0.0, 0.0, emptyList())
        }

        var totalWeight = 0.0
        var totalValue = 0.0
        sales.forEach { sale ->
            if (allowedClientIds.isNotEmpty() && sale.clientId !in allowedClientIds) return@forEach
            if (!clientId.isNullOrBlank() && sale.clientId != clientId) return@forEach
            val saleDate = parseDate(sale.date) ?: return@forEach
            if (saleDate.before(start) || saleDate.after(end)) return@forEach

            val selectedItems = sale.items.filter {
                groupId.isNullOrBlank() || it.groupId == groupId
            }
            totalWeight += selectedItems.sumOf { it.weight }
            totalValue += selectedItems.filterNot { it.isBonus }.sumOf { it.value }
        }
        return Result(totalWeight, totalValue, emptyList())
    }

    private data class MutablePair(
        var weight: Double = 0.0,
        var value: Double = 0.0
    )

    private fun parseMonth(value: String): String? {
        val date = parseDate(value) ?: return null
        return SimpleDateFormat("yyyy-MM", Locale.US).format(date)
    }

    private fun parseDate(value: String): java.util.Date? =
        listOf(
            "yyyy-MM-dd'T'HH:mm:ss.SSS",
            "yyyy-MM-dd'T'HH:mm:ss",
            "yyyy-MM-dd",
            "dd/MM/yyyy"
        ).firstNotNullOfOrNull { pattern ->
            runCatching { SimpleDateFormat(pattern, Locale.US).parse(value) }.getOrNull()
        }

    private fun firstString(json: JSONObject, vararg names: String): String =
        names.firstNotNullOfOrNull { name ->
            json.optString(name).trim().takeIf { it.isNotBlank() && it != "null" }
        }.orEmpty()

    private fun number(json: JSONObject, vararg names: String): Double =
        names.firstNotNullOfOrNull { name ->
            parseNumber(json.optString(name))
        } ?: 0.0

    internal fun parseNumber(rawValue: String): Double {
        val value = rawValue.trim()
        if (value.isBlank() || value == "null") return 0.0
        return if (value.contains(',')) {
            value.replace(".", "").replace(',', '.').toDoubleOrNull() ?: 0.0
        } else {
            value.toDoubleOrNull() ?: 0.0
        }
    }

    fun inclusiveDays(startDate: String, endDate: String): Int {
        val start = parseDate(startDate) ?: return 0
        val end = parseDate(endDate) ?: return 0
        val difference = end.time - start.time
        if (difference < 0) return 0
        return (difference / 86_400_000L).toInt() + 1
    }
}
