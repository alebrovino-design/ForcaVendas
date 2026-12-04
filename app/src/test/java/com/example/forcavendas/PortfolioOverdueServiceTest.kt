package com.example.forcavendas

import org.junit.Assert.assertEquals
import org.junit.Test

class PortfolioOverdueServiceTest {
    @Test
    fun summarizesOverdueClientsAndPortfolioImpact() {
        val summary = PortfolioOverdueService.summarizeBalances(
            listOf(
                PortfolioOverdueService.ClientBalance("1", 1000.0, 250.0),
                PortfolioOverdueService.ClientBalance("2", 2000.0, 0.0),
                PortfolioOverdueService.ClientBalance("3", 500.0, 250.0)
            )
        )

        assertEquals(3, summary.totalClients)
        assertEquals(2, summary.overdueClients)
        assertEquals(500.0, summary.overdueAmount, 0.001)
        assertEquals(3500.0, summary.openAmount, 0.001)
        assertEquals(67, summary.overdueClientPercent)
        assertEquals(14, summary.impactPercent)
    }

    @Test
    fun ignoresDuplicateClientIdsAndHandlesEmptyAmounts() {
        val summary = PortfolioOverdueService.summarizeBalances(
            listOf(
                PortfolioOverdueService.ClientBalance("1", 0.0, 10.0),
                PortfolioOverdueService.ClientBalance("1", 999.0, 999.0),
                PortfolioOverdueService.ClientBalance("", 50.0, 5.0)
            )
        )

        assertEquals(2, summary.totalClients)
        assertEquals(2, summary.overdueClients)
        assertEquals(15.0, summary.overdueAmount, 0.001)
        assertEquals(50.0, summary.openAmount, 0.001)
    }

    @Test
    fun parsesCurrencyFormatsReceivedFromErp() {
        assertEquals(2000.0, PortfolioOverdueService.parseAmount("R$ 2.000,00"), 0.001)
        assertEquals(500.0, PortfolioOverdueService.parseAmount("500.00"), 0.001)
    }
}
