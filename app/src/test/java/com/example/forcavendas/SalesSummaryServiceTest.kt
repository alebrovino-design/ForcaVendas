package com.example.forcavendas

import org.junit.Assert.assertEquals
import org.junit.Test
import java.util.Calendar

class SalesSummaryServiceTest {
    @Test
    fun filtersSalesByLoggedUserClientsGroupAndPeriod() {
        val sales = listOf(
            SalesSummaryService.OrderSale(
                clientId = "client-1",
                clientName = "Cliente 1",
                date = "2026-12-02",
                total = 300.0,
                items = listOf(
                    SalesSummaryService.ProductSale("group-1", 20.0, 200.0),
                    SalesSummaryService.ProductSale("group-2", 10.0, 100.0)
                )
            ),
            SalesSummaryService.OrderSale(
                clientId = "other-user-client",
                clientName = "Outro usuário",
                date = "2026-12-03",
                total = 900.0,
                items = listOf(SalesSummaryService.ProductSale("group-1", 90.0, 900.0))
            ),
            SalesSummaryService.OrderSale(
                clientId = "client-1",
                clientName = "Cliente 1",
                date = "2026-10-01",
                total = 100.0,
                items = listOf(SalesSummaryService.ProductSale("group-1", 8.0, 100.0))
            )
        )
        val now = Calendar.getInstance().apply {
            clear()
            set(2026, Calendar.DECEMBER, 15)
        }

        val result = SalesSummaryService.summarize(
            sales,
            allowedClientIds = setOf("client-1"),
            clientId = "client-1",
            groupId = "group-1",
            periodMonths = 3,
            now = now
        )

        assertEquals(28.0, result.totalWeight, 0.001)
        assertEquals(300.0, result.totalValue, 0.001)
        assertEquals(3, result.months.size)
        assertEquals(100.0, result.months.first().value, 0.001)
        assertEquals(200.0, result.months.last().value, 0.001)
    }

    @Test
    fun parsesBrazilianAndDecimalErpNumbers() {
        assertEquals(2500.75, SalesSummaryService.parseNumber("2.500,75"), 0.001)
        assertEquals(2500.75, SalesSummaryService.parseNumber("2500.75"), 0.001)
    }

    @Test
    fun includesBonusInWeightButExcludesItFromSalesValue() {
        val sales = listOf(
            SalesSummaryService.OrderSale(
                clientId = "client-1",
                clientName = "Cliente 1",
                date = "2026-12-02",
                total = 200.0,
                items = listOf(
                    SalesSummaryService.ProductSale("group-1", 20.0, 200.0),
                    SalesSummaryService.ProductSale("group-1", 5.0, 0.0, isBonus = true)
                )
            )
        )
        val now = Calendar.getInstance().apply {
            clear()
            set(2026, Calendar.DECEMBER, 15)
        }

        val result = SalesSummaryService.summarize(
            sales,
            allowedClientIds = setOf("client-1"),
            now = now
        )

        assertEquals(25.0, result.totalWeight, 0.001)
        assertEquals(200.0, result.totalValue, 0.001)
    }

    @Test
    fun filtersTotalsByInclusiveDateRange() {
        val sales = listOf(
            SalesSummaryService.OrderSale(
                "client-1", "Cliente 1", "2026-10-31", 100.0,
                listOf(SalesSummaryService.ProductSale("group-1", 10.0, 100.0))
            ),
            SalesSummaryService.OrderSale(
                "client-1", "Cliente 1", "2026-11-01", 200.0,
                listOf(SalesSummaryService.ProductSale("group-1", 20.0, 200.0))
            ),
            SalesSummaryService.OrderSale(
                "client-1", "Cliente 1", "2026-11-15", 300.0,
                listOf(SalesSummaryService.ProductSale("group-1", 30.0, 300.0))
            )
        )

        val result = SalesSummaryService.summarizePeriod(
            sales,
            setOf("client-1"),
            "2026-11-01",
            "2026-11-15"
        )

        assertEquals(50.0, result.totalWeight, 0.001)
        assertEquals(500.0, result.totalValue, 0.001)
    }

    @Test
    fun countsStartAndEndDateForDailyAverage() {
        assertEquals(
            31,
            SalesSummaryService.inclusiveDays("2026-12-01", "2026-12-31")
        )
    }
}
