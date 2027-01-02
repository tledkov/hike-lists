package io.github.tledkov.hikelists.ui.food

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Intent
import android.graphics.Color
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.content.res.AppCompatResources
import androidx.fragment.app.Fragment
import androidx.fragment.app.activityViewModels
import androidx.lifecycle.lifecycleScope
import androidx.navigation.findNavController
import androidx.navigation.fragment.navArgs
import com.google.android.material.tabs.TabLayout
import io.github.tledkov.hikelists.App
import io.github.tledkov.hikelists.R
import io.github.tledkov.hikelists.databinding.FragmentFoodPlanReportBinding
import io.github.tledkov.hikelists.domain.food.FoodMath
import io.github.tledkov.hikelists.domain.food.FoodPlanExport
import io.github.tledkov.hikelists.domain.food.FoodPlan
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import kotlinx.coroutines.launch

/**
 * Отчёт раскладки: таб «Закупка и сводка» (KPI, донат, закупка) и таб
 * «Таблица по дням»; экспорт — TSV в буфер, CSV (UTF-8 BOM) через SAF,
 * Markdown через Share. Читает сохранённую раскладку по id (MVP).
 */
class FoodPlanReportFragment : Fragment() {

    private var _binding: FragmentFoodPlanReportBinding? = null
    private val binding get() = _binding!!

    private val args: FoodPlanReportFragmentArgs by navArgs()

    private val foodVm: FoodViewModel by activityViewModels {
        val app = requireActivity().application as App
        FoodViewModelFactory(app, app.foodCatalogRepository, app.mealRepository, app.foodPlanRepository)
    }

    private var plan: FoodPlan? = null

    /** Текст CSV, ожидающий выбора файла (SAF CreateDocument). */
    private var pendingCsv: String? = null

    private val createCsvLauncher =
        registerForActivityResult(ActivityResultContracts.CreateDocument("text/csv")) { uri ->
            val csv = pendingCsv
            pendingCsv = null
            if (uri != null && csv != null) {
                val context = requireContext()
                lifecycleScope.launch {
                    runCatching {
                        context.contentResolver.openOutputStream(uri)?.use { out ->
                            // UTF-8 BOM — чтобы кириллица не ломалась в Excel/Google Таблицах
                            out.write(byteArrayOf(0xEF.toByte(), 0xBB.toByte(), 0xBF.toByte()))
                            out.write(csv.toByteArray(Charsets.UTF_8))
                        } ?: error("Cannot open output stream")
                    }.onSuccess {
                        Toast.makeText(context, R.string.saved, Toast.LENGTH_SHORT).show()
                    }.onFailure {
                        Toast.makeText(context, R.string.backup_error_prefix, Toast.LENGTH_SHORT).show()
                    }
                }
            }
        }

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?,
    ): View {
        _binding = FragmentFoodPlanReportBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onDestroyView() {
        super.onDestroyView()
        _binding = null
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        val app = requireActivity().application as App

        binding.reportToolbar.setNavigationOnClickListener {
            binding.root.findNavController().popBackStack()
        }
        binding.reportToolbar.overflowIcon = AppCompatResources.getDrawable(
            requireContext(), R.drawable.baseline_more_vert_24
        )?.apply { setTint(Color.WHITE) }
        binding.reportToolbar.setOnMenuItemClickListener { menuItem ->
            if (menuItem.itemId == R.id.action_report_export) {
                showExportSheet()
                true
            } else {
                false
            }
        }

        binding.reportTabs.addTab(binding.reportTabs.newTab().setText(R.string.food_report_tab_shop))
        binding.reportTabs.addTab(binding.reportTabs.newTab().setText(R.string.food_report_tab_matrix))
        binding.reportTabs.addOnTabSelectedListener(object : TabLayout.OnTabSelectedListener {
            override fun onTabSelected(tab: TabLayout.Tab) {
                val shop = tab.position == 0
                binding.reportShopContainer.visibility = if (shop) View.VISIBLE else View.GONE
                binding.reportMatrixContainer.visibility = if (shop) View.GONE else View.VISIBLE
            }

            override fun onTabUnselected(tab: TabLayout.Tab) = Unit
            override fun onTabReselected(tab: TabLayout.Tab) = Unit
        })

        // Отчёт по сохранённой раскладке; снапшоты справочников уже собраны VM.
        lifecycleScope.launch {
            plan = app.foodPlanRepository.getById(args.foodPlanId)
            render()
        }
        foodVm.productsLd.observe(viewLifecycleOwner) { foodVm.products = it; render() }
        foodVm.groupsLd.observe(viewLifecycleOwner) { foodVm.groups = it; render() }
        foodVm.optionsLd.observe(viewLifecycleOwner) { foodVm.options = it; render() }
    }

    private fun render() {
        val currentPlan = plan ?: return
        FoodReportRenderer.bindShopTab(
            binding.reportContent,
            currentPlan,
            foodVm.optionsById,
            foodVm.productsById,
            foodVm.groupsById,
        )
        FoodReportRenderer.bindMatrixTab(
            binding.reportMatrixTable,
            currentPlan,
            foodVm.optionsById,
            foodVm.productsById,
        )
    }

    // --- Экспорт

    private fun showExportSheet() {
        val currentPlan = plan ?: return
        val sheet = FoodExportSheet()
        sheet.onAction = { tag -> runExport(tag, currentPlan) }
        sheet.show(childFragmentManager, FoodExportSheet::class.java.simpleName)
    }

    private fun runExport(tag: String, currentPlan: FoodPlan) {
        val context = requireContext()
        val dateText: (Long) -> String = { epochDay ->
            LocalDate.ofEpochDay(epochDay).format(DateTimeFormatter.ofLocalizedDate(FormatStyle.SHORT))
        }

        val shopping = FoodMath.shopping(currentPlan, foodVm.optionsById, foodVm.productsById, foodVm.groupsById)
        val days = FoodMath.matrix(currentPlan, foodVm.optionsById, foodVm.productsById)
        val extrasGr = FoodMath.extrasGroupGr(currentPlan, foodVm.productsById)

        val shoppingColumns = FoodPlanExport.ShoppingColumns(
            group = getString(R.string.food_groups_manage),
            product = getString(R.string.food_product_name_hint),
            weightGr = getString(R.string.food_report_total, 1).split("(").first().trim(),
            quantity = getString(R.string.food_meal_count, 0).split(" ").first().trim(),
            // Экспорт всегда в метрике (данные для таблиц) — колонка с «г».
            unitWeightGr = getString(R.string.food_product_unit_weight_hint, getString(R.string.weight_unit_gram)),
            bought = getString(R.string.checklist),
        )
        val scheduleColumns = FoodPlanExport.ScheduleColumns(
            day = getString(R.string.food_day_label, 1).split(" ").first(),
            date = getString(R.string.food_plan_start_date),
            mealTypes = FoodText.mealTypeLabels(context),
            dayWeight = getString(R.string.food_report_total, 1),
        )

        when (tag) {
            "tsv" -> {
                val tsv = FoodPlanExport.shoppingTsv(
                    shoppingColumns, getString(R.string.food_product_group_none),
                    getString(R.string.food_report_matrix_total), "", shopping,
                )
                copyToClipboard(tsv)
                Toast.makeText(context, R.string.food_export_copied, Toast.LENGTH_SHORT).show()
            }
            "csv_shop" -> {
                pendingCsv = FoodPlanExport.shoppingCsv(
                    shoppingColumns, getString(R.string.food_product_group_none),
                    getString(R.string.food_report_matrix_total),
                    "${currentPlan.daysCount} d, ${currentPlan.participantsCount} p",
                    shopping,
                )
                createCsvLauncher.launch("food-shopping.csv")
            }
            "csv_days" -> {
                pendingCsv = FoodPlanExport.scheduleCsv(
                    scheduleColumns, days, getString(R.string.food_plan_extras), extrasGr,
                    getString(R.string.food_report_matrix_total),
                    "${currentPlan.participantsCount} p", dateText,
                )
                createCsvLauncher.launch("food-schedule.csv")
            }
            "md" -> {
                val labels = FoodPlanExport.MarkdownLabels(
                    shoppingHeader = getString(R.string.food_report_tab_shop),
                    daysHeader = getString(R.string.food_plan_params_days, currentPlan.daysCount),
                    dayPrefix = getString(R.string.food_day_label, 1).split(" ").first(),
                    extrasTitle = getString(R.string.food_plan_extras),
                    mealTypes = FoodText.mealTypeLabels(context),
                )
                val stats = FoodMath.stats(currentPlan, foodVm.optionsById, foodVm.productsById)
                val md = FoodPlanExport.markdown(
                    planName = currentPlan.name,
                    paramsLine = "${currentPlan.daysCount} d · ${currentPlan.participantsCount} p · " +
                        FoodText.weight(context, stats.perPersonGr),
                    labels = labels,
                    groups = shopping,
                    days = days,
                    extrasGr = extrasGr,
                    ungroupedLabel = getString(R.string.food_product_group_none),
                    dateText = dateText,
                )
                val send = Intent(Intent.ACTION_SEND).apply {
                    type = "text/plain"
                    putExtra(Intent.EXTRA_TEXT, md)
                    putExtra(Intent.EXTRA_SUBJECT, currentPlan.name)
                }
                startActivity(Intent.createChooser(send, getString(R.string.share_via)))
            }
        }
    }

    private fun copyToClipboard(text: String) {
        val clipboard =
            requireContext().getSystemService(android.content.Context.CLIPBOARD_SERVICE) as ClipboardManager
        clipboard.setPrimaryClip(ClipData.newPlainText("hikelists-shopping", text))
    }
}
