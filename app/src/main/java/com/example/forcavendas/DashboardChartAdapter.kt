package com.example.forcavendas

import android.content.res.ColorStateList
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.ProgressBar
import android.widget.TextView
import java.text.NumberFormat
import java.util.Locale

class DashboardChartAdapter(
    private val onSalesFilterClick: () -> Unit
) {

    data class State(
        val targetText: String = "Consultando...",
        val achievedText: String = "Consultando...",
        val projectionText: String = "Consultando...",
        val projectionStatus: String = "Consultando dados da meta...",
        val achievedPercent: Int = 0,
        val achievedProgress: Int = 0,
        val projectionProgress: Int = 0,
        val projectionPositive: Boolean = true,
        val portfolioStatus: String = "Consultando clientes...",
        val overdueAmount: String = "Consultando...",
        val overdueClients: String = "Consultando...",
        val overdueClientPercent: Int = 0,
        val overdueClientProgress: Int = 0,
        val portfolioImpactPercent: Int = 0,
        val portfolioImpact: String = "Consultando...",
        val salesFilter: String = "Últimos 3 meses",
        val salesWeight: String = "Consultando...",
        val salesValue: String = "Consultando...",
        val salesMonths: List<SalesSummaryService.MonthSummary> = emptyList(),
        val salesMaxValue: Double = 0.0
    )

    var state: State = State()
        private set
    private var page: View? = null
    private var position: Int = PAGE_TARGET

    fun updateState(update: State.() -> State) {
        state = state.update()
        page?.let { bindPage(it, position) }
    }

    fun attach(container: ViewGroup, position: Int) {
        this.position = position
        val oldPage = page
        page = null
        container.removeAllViews()
        oldPage?.setOnClickListener(null)
        val layout = layout(position)
        val newPage = LayoutInflater.from(container.context).inflate(layout, container, false)
        page = newPage
        container.addView(newPage)
        bindPage(newPage, position)
    }

    private fun bindPage(view: View, position: Int) {
        when (position) {
            PAGE_TARGET -> bindTarget(view)
            PAGE_OVERVIEW -> bindOverview(view)
            else -> bindSales(view)
        }
    }

    private fun layout(position: Int): Int {
        return if (position == PAGE_TARGET) {
            R.layout.item_dashboard_target
        } else if (position == PAGE_OVERVIEW) {
            R.layout.item_dashboard_overview
        } else {
            R.layout.item_dashboard_sales
        }
    }

    private fun bindTarget(view: View) {
        view.findViewById<TextView>(R.id.target_value).text = state.targetText
        view.findViewById<TextView>(R.id.achieved_value).text = state.achievedText
        view.findViewById<TextView>(R.id.projection_value).text = state.projectionText
        view.findViewById<TextView>(R.id.projection_status).text = state.projectionStatus
        view.findViewById<ProgressBar>(R.id.target_progress).progress = 100
        view.findViewById<ProgressBar>(R.id.achieved_progress).progress =
            state.achievedProgress
        view.findViewById<ProgressBar>(R.id.projection_progress).apply {
            progress = state.projectionProgress
            progressTintList = ColorStateList.valueOf(
                view.context.getColor(
                    if (state.projectionPositive) R.color.achieved_blue else R.color.financial_red
                )
            )
        }
    }

    private fun bindOverview(view: View) {
        view.findViewById<ProgressBar>(R.id.overview_progress).progress =
            state.overdueClientProgress
        view.findViewById<TextView>(R.id.overview_percent).text =
            "${state.overdueClientPercent}% dos clientes"
        view.findViewById<TextView>(R.id.overview_overdue_amount).text =
            state.overdueAmount
        view.findViewById<TextView>(R.id.overview_overdue_clients).text =
            state.overdueClients
        view.findViewById<TextView>(R.id.overview_impact_percent).text =
            state.portfolioImpact
        view.findViewById<ProgressBar>(R.id.overview_impact_progress).progress =
            state.portfolioImpactPercent
        view.findViewById<TextView>(R.id.overview_status).text =
            state.portfolioStatus
    }

    private fun bindSales(view: View) {
        view.findViewById<TextView>(R.id.sales_filter_summary).text = state.salesFilter
        view.findViewById<TextView>(R.id.sales_total_weight).text = state.salesWeight
        view.findViewById<TextView>(R.id.sales_total_value).text = state.salesValue
        view.findViewById<View>(R.id.sales_filter_button)
            .setOnClickListener { onSalesFilterClick() }
        for (index in 0 until 3) {
            val month = state.salesMonths.getOrNull(index)
            val number = index + 1
            val label = view.resources.getIdentifier(
                "sales_month_${number}_label", "id", view.context.packageName
            )
            val totals = view.resources.getIdentifier(
                "sales_month_${number}_totals", "id", view.context.packageName
            )
            val progress = view.resources.getIdentifier(
                "sales_month_${number}_progress", "id", view.context.packageName
            )
            view.findViewById<TextView>(label).text = month?.label ?: "-"
            view.findViewById<TextView>(totals).text =
                if (month == null) {
                    "0,00 kg • R$ 0,00"
                } else {
                    "${NumberFormat.getNumberInstance(Locale("pt", "BR")).apply {
                        minimumFractionDigits = 2
                        maximumFractionDigits = 2
                    }.format(month.weight)} kg • " +
                        NumberFormat.getCurrencyInstance(Locale("pt", "BR")).format(month.value)
                }
            view.findViewById<ProgressBar>(progress).progress =
                if (month != null && state.salesMaxValue > 0.0) {
                    kotlin.math.round(month.value * 100.0 / state.salesMaxValue).toInt()
                } else 0
        }
    }

    companion object {
        const val PAGE_TARGET = 0
        const val PAGE_OVERVIEW = 1
        const val PAGE_SALES = 2
        const val PAGE_COUNT = 3
    }
}
