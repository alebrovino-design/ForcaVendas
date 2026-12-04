package com.example.forcavendas

import android.os.Bundle
import androidx.fragment.app.Fragment
import androidx.appcompat.app.AppCompatDelegate
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import java.util.Calendar
import androidx.navigation.fragment.findNavController
import com.example.forcavendas.databinding.FragmentSecondBinding
import java.text.SimpleDateFormat
import java.util.Locale
import kotlin.concurrent.thread
import java.text.NumberFormat
import android.net.Uri
import androidx.activity.result.contract.ActivityResultContracts
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import com.google.android.material.card.MaterialCardView
import android.widget.ImageView
import android.widget.TextView
import android.widget.ArrayAdapter
import android.widget.Spinner
import android.widget.LinearLayout
import android.app.DatePickerDialog
import org.json.JSONArray

/**
 * A simple [Fragment] subclass as the second destination in the navigation.
 */
class SecondFragment : Fragment() {

    private var _binding: FragmentSecondBinding? = null
    private lateinit var chartAdapter: DashboardChartAdapter
    private var selectedDashboardPage = DashboardChartAdapter.PAGE_TARGET
    private var salesClientFilter = ""
    private var salesGroupFilter = ""
    private var salesStartDate = ""
    private var salesEndDate = ""

    // This property is only valid between onCreateView and
    // onDestroyView.
    private val binding get() = _binding!!
    private fun avatarPreferenceKey(userId: String?, license: String): String =
        "avatar_uri_${userId.orEmpty()}_${license}"

    private val avatarPicker = registerForActivityResult(
        ActivityResultContracts.GetContent()
    ) { uri ->
        if (uri != null && isAdded) {
            try {
                requireContext().contentResolver.takePersistableUriPermission(
                    uri,
                    android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION
                )
            } catch (_: Exception) {
            }
            val preferences = requireContext().getSharedPreferences("forca_vendas", 0)
            val userId = preferences.getString("user_id", null)
            val license = preferences.getString("license", "") ?: ""
            preferences.edit()
                .putString(avatarPreferenceKey(userId, license), uri.toString())
                .apply()
            showAvatar(uri)
        }
    }

    override fun onCreateView(
        inflater: LayoutInflater, container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View {

        _binding = FragmentSecondBinding.inflate(inflater, container, false)
        return binding.root

    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)

        val preferences = requireContext().getSharedPreferences("forca_vendas", 0)
        chartAdapter = DashboardChartAdapter(onSalesFilterClick = ::showSalesFilters)
        binding.dashboardHomeButton.setOnClickListener {
            showDashboardPage(DashboardChartAdapter.PAGE_TARGET)
            val periodCalendar = Calendar.getInstance()
            salesEndDate = SimpleDateFormat("yyyy-MM-dd", Locale.US).format(periodCalendar.time)
            periodCalendar.set(Calendar.DAY_OF_MONTH, 1)
            salesStartDate = SimpleDateFormat("yyyy-MM-dd", Locale.US).format(periodCalendar.time)
        }
        binding.dashboardFinancialButton.setOnClickListener {
            showDashboardPage(DashboardChartAdapter.PAGE_OVERVIEW)
        }
        binding.dashboardSalesButton.setOnClickListener {
            showDashboardPage(DashboardChartAdapter.PAGE_SALES)
        }
        showDashboardPage(DashboardChartAdapter.PAGE_TARGET)

        var darkMenu = preferences.getBoolean("dashboard_dark_mode", false)
        applyMenuAppearance(darkMenu)
        binding.menuThemeButton.setOnClickListener {
            darkMenu = !darkMenu
            preferences.edit().putBoolean("dashboard_dark_mode", darkMenu).apply()
            applyMenuAppearance(darkMenu)
            AppCompatDelegate.setDefaultNightMode(
                if (darkMenu) AppCompatDelegate.MODE_NIGHT_YES else AppCompatDelegate.MODE_NIGHT_NO
            )
        }
        val username = preferences.getString("username", "Usuário")
        val userId = preferences.getString("user_id", null)
        val license = preferences.getString("license", "") ?: ""

        AutoSyncManager.syncOncePerDay(requireContext())

        binding.menuUserName.text = username
        binding.menuUserDetails.text = buildString {
            append("Licença: ").append(license)
            if (!userId.isNullOrBlank()) append("  •  ID: ").append(userId)
            append("  •  ").append(getString(R.string.app_version, BuildConfig.VERSION_NAME))
        }
        binding.menuAvatarInitials.text = username
            ?.trim()
            ?.split("\\s+".toRegex())
            ?.take(2)
            ?.mapNotNull { part -> part.firstOrNull()?.uppercaseChar()?.toString() }
            ?.joinToString("")
            ?: "UV"

        var savedAvatar = preferences.getString(avatarPreferenceKey(userId, license), null)
        if (savedAvatar.isNullOrBlank()) {
            val legacyAvatar = preferences.getString("avatar_uri", null)
            if (!legacyAvatar.isNullOrBlank()) {
                savedAvatar = legacyAvatar
                preferences.edit()
                    .putString(avatarPreferenceKey(userId, license), legacyAvatar)
                    .remove("avatar_uri")
                    .apply()
            }
        }
        if (!savedAvatar.isNullOrBlank()) {
            showAvatar(Uri.parse(savedAvatar))
        } else {
            binding.menuAvatarPhoto.visibility = View.GONE
            binding.menuAvatarInitials.visibility = View.VISIBLE
        }

        binding.menuAvatarCard.setOnClickListener {
            avatarPicker.launch("image/*")
        }

        binding.menuExitButton.setOnClickListener {
            MaterialAlertDialogBuilder(requireContext())
                .setTitle("Encerrar sessão")
                .setMessage("Deseja sair da conta ou finalizar o aplicativo?")
                .setNegativeButton("Cancelar", null)
                .setNeutralButton("Deslogar") { _, _ ->
                    SessionManager.logout(requireContext())
                    ProductLocalRepository(requireContext()).replaceAll(emptyList())
                    findNavController().popBackStack(R.id.FirstFragment, false)
                }
                .setPositiveButton("Fechar app") { _, _ ->
                    requireActivity().finishAffinity()
                }
                .show()
        }

        val calendar = Calendar.getInstance()
        val elapsedDays = calendar.get(Calendar.DAY_OF_MONTH)
        val daysInMonth = calendar.getActualMaximum(Calendar.DAY_OF_MONTH)
        val month = SimpleDateFormat("yyyyMM", Locale.US).format(calendar.time)

        if (userId.isNullOrBlank()) {
            showUnavailable("Código do representante não disponível.")
        } else {
            TargetService.loadCached(requireContext(), userId, month)?.let { cached ->
                showTarget(cached, elapsedDays, daysInMonth, isLocal = true)
            }

            thread {
                try {
                    val targetData = TargetService.load(userId, month)
                    TargetService.save(requireContext(), userId, month, targetData)
                    activity?.runOnUiThread {
                        if (!isAdded) return@runOnUiThread
                        showTarget(targetData, elapsedDays, daysInMonth, isLocal = false)
                    }
                } catch (_: Exception) {
                    activity?.runOnUiThread {
                        if (!isAdded) return@runOnUiThread
                        val cached = TargetService.loadCached(requireContext(), userId, month)
                        if (cached == null) {
                            showUnavailable("Não foi possível consultar os dados da meta.")
                        } else {
                            showTarget(cached, elapsedDays, daysInMonth, isLocal = true)
                        }
                    }
                }
            }
        }

        binding.menuOrders.setOnClickListener {
            findNavController().navigate(R.id.action_SecondFragment_to_OrdersFragment)
        }
        binding.menuProducts.setOnClickListener {
            findNavController().navigate(R.id.action_SecondFragment_to_ProductsFragment)
        }
        binding.menuClients.setOnClickListener {
            findNavController().navigate(R.id.action_SecondFragment_to_ClientsFragment)
        }
        binding.menuLoads.setOnClickListener {
            findNavController().navigate(R.id.action_SecondFragment_to_LoadsFragment)
        }
        binding.menuSync.setOnClickListener {
            findNavController().navigate(R.id.action_SecondFragment_to_SyncFragment)
        }
    }

    private fun applyMenuAppearance(dark: Boolean) {
        fun color(light: Int, darkColor: Int): Int =
            resources.getColor(if (dark) darkColor else light, requireContext().theme)

        val background = color(R.color.dashboard_background_light, R.color.dashboard_background_dark)
        val surface = color(R.color.dashboard_surface_light, R.color.dashboard_surface_dark)
        val primary = color(R.color.dashboard_text_light, R.color.dashboard_text_dark)
        val secondary = color(R.color.dashboard_secondary_light, R.color.dashboard_secondary_dark)
        val accent = color(R.color.dashboard_accent_light, R.color.dashboard_accent_dark)
        val stroke = color(R.color.dashboard_stroke_light, R.color.dashboard_stroke_dark)

        binding.root.setBackgroundColor(background)
        binding.menuThemeButton.text = if (dark) "Claro" else "Escuro"
        binding.menuThemeButton.contentDescription =
            if (dark) "Ativar aparência clara do aplicativo" else "Ativar aparência escura do aplicativo"

        fun applyTo(view: View) {
            when (view.tag) {
                "dashboard_surface" -> (view as MaterialCardView).apply {
                    setCardBackgroundColor(surface)
                    strokeColor = stroke
                }
                "dashboard_primary" -> (view as TextView).setTextColor(primary)
                "dashboard_secondary" -> (view as TextView).setTextColor(secondary)
                "dashboard_accent" -> when (view) {
                    is TextView -> view.setTextColor(accent)
                    is ImageView -> view.imageTintList = android.content.res.ColorStateList.valueOf(accent)
                }
            }
            if (view is ViewGroup) {
                for (index in 0 until view.childCount) applyTo(view.getChildAt(index))
            }
        }
        applyTo(binding.root)
    }

    private fun showDashboardPage(position: Int) {
        selectedDashboardPage = position
        chartAdapter.attach(binding.dashboardContent, position)
        binding.dashboardHomeButton.alpha =
            if (position == DashboardChartAdapter.PAGE_TARGET) 1f else 0.65f
        binding.dashboardFinancialButton.alpha =
            if (position == DashboardChartAdapter.PAGE_OVERVIEW) 1f else 0.65f
        binding.dashboardSalesButton.alpha =
            if (position == DashboardChartAdapter.PAGE_SALES) 1f else 0.65f
        when (position) {
            DashboardChartAdapter.PAGE_OVERVIEW -> loadPortfolioOverview()
            DashboardChartAdapter.PAGE_SALES -> loadSalesOverview()
        }
        applyMenuAppearance(preferencesDarkMode())
    }

    private fun loadPortfolioOverview() {
        val preferences = requireContext().getSharedPreferences("forca_vendas", 0)
        val userId = preferences.getString("user_id", "").orEmpty()
        val owner = preferences.getString("clients_synced_user_id", "").orEmpty()
        val cached = if (owner == userId) {
            preferences.getString("clients_synced_json", null)
        } else {
            null
        }
        if (userId.isBlank() || cached.isNullOrBlank()) {
            chartAdapter.updateState {
                copy(
                    portfolioStatus = "Sincronize os clientes para consultar os atrasos.",
                    overdueAmount = "Indisponível",
                    overdueClients = "Indisponível",
                    portfolioImpact = "Indisponível"
                )
            }
            return
        }
        thread {
            try {
                val summary = PortfolioOverdueService.summarize(cached)
                activity?.runOnUiThread {
                    if (!isAdded || selectedDashboardPage != DashboardChartAdapter.PAGE_OVERVIEW) {
                        return@runOnUiThread
                    }
                    val money = NumberFormat.getCurrencyInstance(Locale("pt", "BR"))
                    chartAdapter.updateState {
                        copy(
                            portfolioStatus =
                                "Base: ${summary.totalClients} clientes sincronizados.",
                            overdueAmount = money.format(summary.overdueAmount),
                            overdueClients =
                                "${summary.overdueClients} de ${summary.totalClients}",
                            overdueClientPercent = summary.overdueClientPercent,
                            overdueClientProgress = summary.overdueClientPercent,
                            portfolioImpactPercent = summary.impactPercent,
                            portfolioImpact =
                                "${summary.impactPercent}% de ${money.format(summary.openAmount)}"
                        )
                    }
                }
            } catch (_: Exception) {
                activity?.runOnUiThread {
                    if (!isAdded) return@runOnUiThread
                    chartAdapter.updateState {
                        copy(
                            portfolioStatus = "Não foi possível calcular os atrasos.",
                            overdueAmount = "Indisponível",
                            overdueClients = "Indisponível",
                            portfolioImpact = "Indisponível"
                        )
                    }
                }
            }
        }
    }

    private fun loadSalesOverview() {
        val preferences = requireContext().getSharedPreferences("forca_vendas", 0)
        val userId = preferences.getString("user_id", "").orEmpty()
        val owner = preferences.getString("clients_synced_user_id", "").orEmpty()
        val clientsJson = if (owner == userId) {
            preferences.getString("clients_synced_json", "[]").orEmpty()
        } else {
            "[]"
        }
        val clients = parseClients(clientsJson)
        val allowedIds = clients.mapTo(mutableSetOf()) { it.first }
        val appContext = requireContext().applicationContext
        thread {
            try {
                val sales = SalesSummaryService.fromOrders(
                    ERPOrderLocalRepository(appContext).loadAll()
                )
                val periodResult = SalesSummaryService.summarizePeriod(
                    sales,
                    allowedIds,
                    salesStartDate,
                    salesEndDate,
                    salesClientFilter.ifBlank { null },
                    salesGroupFilter.ifBlank { null }
                )
                val chartResult = SalesSummaryService.summarize(
                    sales,
                    allowedIds,
                    salesClientFilter.ifBlank { null },
                    salesGroupFilter.ifBlank { null },
                    3
                )
                activity?.runOnUiThread {
                    if (!isAdded || selectedDashboardPage != DashboardChartAdapter.PAGE_SALES) {
                        return@runOnUiThread
                    }
                    val money = NumberFormat.getCurrencyInstance(Locale("pt", "BR"))
                    val weight = NumberFormat.getNumberInstance(Locale("pt", "BR")).apply {
                        minimumFractionDigits = 2
                        maximumFractionDigits = 2
                    }
                    val days = SalesSummaryService.inclusiveDays(
                        salesStartDate,
                        salesEndDate
                    ).coerceAtLeast(1)
                    val averageWeight = periodResult.totalWeight / days
                    val averageValue = periodResult.totalValue / days
                    val clientName = clients.firstOrNull { it.first == salesClientFilter }?.second
                        ?: if (salesClientFilter.isBlank()) "Todos os clientes" else "Cliente filtrado"
                    val groupName = parseGroups()
                        .firstOrNull { it.first == salesGroupFilter }?.second
                        ?: if (salesGroupFilter.isBlank()) "Todos os grupos" else "Grupo filtrado"
                    chartAdapter.updateState {
                        copy(
                            salesFilter =
                                "$groupName • $clientName • " +
                                    "${formatFilterDate(salesStartDate)} a ${formatFilterDate(salesEndDate)}",
                            salesWeight =
                                "${weight.format(periodResult.totalWeight)} kg • " +
                                    "${weight.format(averageWeight)} kg/dia",
                            salesValue =
                                "${money.format(periodResult.totalValue)} • " +
                                    "${money.format(averageValue)}/dia",
                            salesMonths = chartResult.months,
                            salesMaxValue =
                                chartResult.months.maxOfOrNull { it.value } ?: 0.0
                        )
                    }
                    applyMenuAppearance(preferencesDarkMode())
                }
            } catch (_: Exception) {
                activity?.runOnUiThread {
                    if (!isAdded) return@runOnUiThread
                    chartAdapter.updateState {
                        copy(
                            salesWeight = "Indisponível",
                            salesValue = "Indisponível",
                            salesFilter = "Não foi possível consultar as vendas."
                        )
                    }
                }
            }
        }
    }

    private fun showSalesFilters() {
        val preferences = requireContext().getSharedPreferences("forca_vendas", 0)
        val userId = preferences.getString("user_id", "").orEmpty()
        val owner = preferences.getString("clients_synced_user_id", "").orEmpty()
        val clients = if (owner == userId) {
            parseClients(preferences.getString("clients_synced_json", "[]").orEmpty())
        } else {
            emptyList()
        }
        val groups = parseGroups()
        val groupItems = listOf("" to "Todos os grupos") + groups
        val clientItems = listOf("" to "Todos os clientes") + clients
        val groupSpinner = filterSpinner(groupItems, salesGroupFilter)
        val clientSpinner = filterSpinner(clientItems, salesClientFilter)
        var selectedStart = salesStartDate
        var selectedEnd = salesEndDate
        val periodButton = com.google.android.material.button.MaterialButton(requireContext()).apply {
            text = "Selecionar período\n${formatFilterDate(selectedStart)} a ${formatFilterDate(selectedEnd)}"
            isAllCaps = false
            cornerRadius = (10 * resources.displayMetrics.density).toInt()
            setOnClickListener {
                pickDate(selectedStart) { selected ->
                    selectedStart = selected
                    pickDate(selectedEnd) { end ->
                        selectedEnd = end
                        text = "Selecionar período\n" +
                            "${formatFilterDate(selectedStart)} a ${formatFilterDate(selectedEnd)}"
                    }
                }
            }
        }
        val content = LinearLayout(requireContext()).apply {
            orientation = LinearLayout.VERTICAL
            val padding = (16 * resources.displayMetrics.density).toInt()
            setPadding(padding, padding, padding, 0)
            addView(filterLabel("Grupo de produto"))
            addView(groupSpinner)
            addView(filterLabel("Cliente"))
            addView(clientSpinner)
            addView(filterLabel("Período"))
            addView(periodButton)
        }
        MaterialAlertDialogBuilder(requireContext())
            .setTitle("Filtrar faturamento")
            .setView(content)
            .setNegativeButton("Cancelar", null)
            .setNeutralButton("Limpar") { _, _ ->
                salesGroupFilter = ""
                salesClientFilter = ""
                val calendar = Calendar.getInstance()
                salesEndDate = SimpleDateFormat("yyyy-MM-dd", Locale.US).format(calendar.time)
                calendar.set(Calendar.DAY_OF_MONTH, 1)
                salesStartDate = SimpleDateFormat("yyyy-MM-dd", Locale.US).format(calendar.time)
                loadSalesOverview()
            }
            .setPositiveButton("Aplicar") { _, _ ->
                salesGroupFilter = groupItems[groupSpinner.selectedItemPosition].first
                salesClientFilter = clientItems[clientSpinner.selectedItemPosition].first
                if (selectedStart > selectedEnd) {
                    android.widget.Toast.makeText(
                        requireContext(),
                        "A data inicial deve ser anterior à data final.",
                        android.widget.Toast.LENGTH_SHORT
                    ).show()
                    return@setPositiveButton
                }
                salesStartDate = selectedStart
                salesEndDate = selectedEnd
                loadSalesOverview()
            }
            .show()
    }

    private fun pickDate(selected: String, onSelected: (String) -> Unit) {
        val calendar = Calendar.getInstance()
        runCatching {
            SimpleDateFormat("yyyy-MM-dd", Locale.US).parse(selected)?.let { calendar.time = it }
        }
        DatePickerDialog(
            requireContext(),
            { _, year, month, day ->
                calendar.set(year, month, day)
                onSelected(SimpleDateFormat("yyyy-MM-dd", Locale.US).format(calendar.time))
            },
            calendar.get(Calendar.YEAR),
            calendar.get(Calendar.MONTH),
            calendar.get(Calendar.DAY_OF_MONTH)
        ).show()
    }

    private fun formatFilterDate(value: String): String = runCatching {
        val parsed = SimpleDateFormat("yyyy-MM-dd", Locale.US).parse(value)!!
        SimpleDateFormat("dd/MM/yyyy", Locale("pt", "BR")).format(parsed)
    }.getOrDefault(value)

    private fun filterSpinner(items: List<Pair<String, String>>, selected: String): Spinner =
        Spinner(requireContext()).apply {
            adapter = ArrayAdapter(
                requireContext(),
                android.R.layout.simple_spinner_dropdown_item,
                items.map { it.second }
            )
            setSelection(items.indexOfFirst { it.first == selected }.coerceAtLeast(0))
        }

    private fun filterLabel(label: String): TextView = TextView(requireContext()).apply {
        text = label
        textSize = 12f
        setPadding(0, (10 * resources.displayMetrics.density).toInt(), 0, 0)
    }

    private fun parseClients(json: String): List<Pair<String, String>> = try {
        val array = JSONArray(json)
        (0 until array.length()).mapNotNull { index ->
            array.optJSONObject(index)?.let { client ->
                val id = client.optString("EntidadeId").trim()
                val name = client.optString("EntidadeNomeFantasia").trim()
                    .ifBlank { client.optString("EntidadeNomeRazao").trim() }
                if (id.isBlank()) null else id to name.ifBlank { id }
            }
        }.distinctBy { it.first }.sortedBy { it.second }
    } catch (_: Exception) {
        emptyList()
    }

    private fun parseGroups(): List<Pair<String, String>> {
        val groups = ProductGroupService.load(requireContext())
        return (0 until groups.length()).mapNotNull { index ->
            groups.optJSONObject(index)?.let { group ->
                val id = group.optString("GrupoProdutoId").trim()
                val name = group.optString("GrupoProdutoDescricao").trim()
                if (id.isBlank()) null else id to name.ifBlank { id }
            }
        }.sortedBy { it.second }
    }

    private fun showAvatar(uri: Uri) {
        try {
            binding.menuAvatarPhoto.setImageURI(uri)
            binding.menuAvatarPhoto.visibility = View.VISIBLE
            binding.menuAvatarInitials.visibility = View.GONE
        } catch (_: Exception) {
            binding.menuAvatarPhoto.visibility = View.GONE
            binding.menuAvatarInitials.visibility = View.VISIBLE
        }
    }

    private fun openPlaceholder(title: String) {
        val arguments = Bundle().apply { putString("screen_title", title) }
        findNavController().navigate(R.id.action_SecondFragment_to_PlaceholderFragment, arguments)
    }

    private fun showTarget(
        targetData: TargetService.TargetData,
        elapsedDays: Int,
        daysInMonth: Int,
        isLocal: Boolean
    ) {
        val achievedPercent = if (targetData.target > 0.0) {
            kotlin.math.round(targetData.achieved * 100.0 / targetData.target).toInt()
        } else {
            0
        }
        val projectedPercent = if (elapsedDays > 0) {
            kotlin.math.round(achievedPercent.toDouble() * daysInMonth / elapsedDays).toInt()
        } else {
            achievedPercent
        }
        val formatter = NumberFormat.getInstance(Locale("pt", "BR")).apply {
            minimumFractionDigits = 2
            maximumFractionDigits = 3
            isGroupingUsed = true
        }
        val projectionPositive = projectedPercent >= 100
        val status = if (projectionPositive) {
            "Previsão positiva: o ritmo atual pode atingir ou superar a meta."
        } else {
            "Previsão de não atingir a meta pelo ritmo atual " +
                "(${elapsedDays}/${daysInMonth} dias do mês)."
        } + if (isLocal) " Dados sincronizados localmente." else ""
        val achievedProgress = achievedPercent.coerceIn(0, 100)

        chartAdapter.updateState {
            copy(
                targetText = "${formatter.format(targetData.target)} kg",
                achievedText =
                    "$achievedPercent%  •  ${formatter.format(targetData.achieved)} kg",
                projectionText = "$projectedPercent%",
                projectionStatus = status,
                achievedPercent = achievedPercent,
                achievedProgress = achievedProgress,
                projectionProgress = projectedPercent.coerceIn(0, 100),
                projectionPositive = projectionPositive
            )
        }
        view?.post { applyMenuAppearance(preferencesDarkMode()) }
    }

    private fun showUnavailable(message: String) {
        chartAdapter.updateState {
            copy(
                targetText = "Indisponível",
                achievedText = "Indisponível",
                projectionText = "Indisponível",
                projectionStatus = message,
                achievedProgress = 0,
                projectionProgress = 0,
                projectionPositive = false
            )
        }
    }

    private fun preferencesDarkMode(): Boolean =
        requireContext().getSharedPreferences("forca_vendas", 0)
            .getBoolean("dashboard_dark_mode", false)

    override fun onDestroyView() {
        super.onDestroyView()
        _binding = null
    }
}