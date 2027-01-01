package io.github.tledkov.hikelists.ui.food

import android.os.Bundle
import android.view.LayoutInflater
import android.view.Menu
import android.view.View
import android.view.ViewGroup
import android.widget.PopupMenu
import android.widget.Toast
import androidx.appcompat.content.res.AppCompatResources
import androidx.fragment.app.Fragment
import androidx.fragment.app.activityViewModels
import androidx.lifecycle.MutableLiveData
import androidx.navigation.findNavController
import com.google.android.material.color.MaterialColors
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import io.github.tledkov.hikelists.App
import io.github.tledkov.hikelists.R
import io.github.tledkov.hikelists.databinding.FragmentFoodPlansBinding
import io.github.tledkov.hikelists.domain.food.FoodMath
import io.github.tledkov.hikelists.domain.food.FoodPlan
import io.github.tledkov.hikelists.ui.common.MenuIcons

/** Таб «Раскладки»: карточки раскладок, долгий тап — Отчёт / Копировать / Удалить. */
class FoodPlansListFragment : Fragment() {

    private var _binding: FragmentFoodPlansBinding? = null
    private val binding get() = _binding!!

    private val foodVm: FoodViewModel by activityViewModels {
        val app = requireActivity().application as App
        FoodViewModelFactory(app, app.foodCatalogRepository, app.mealRepository, app.foodPlanRepository)
    }

    private lateinit var adapter: FoodPlansAdapter

    /** Перерисовка при изменении любого из трёх источников (веса зависят от справочников). */
    private val rerender = MutableLiveData<Unit>(null)

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?,
    ): View {
        _binding = FragmentFoodPlansBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onDestroyView() {
        super.onDestroyView()
        _binding = null
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        adapter = FoodPlansAdapter(
            onClick = { plan -> openPlan(plan.id) },
            onLongClick = { anchor, plan -> showPlanMenu(anchor, plan) },
        )
        binding.foodPlansRv.adapter = adapter

        rerender.observe(viewLifecycleOwner) { render() }
        foodVm.plansLd.observe(viewLifecycleOwner) { rerender.value = Unit }
        foodVm.productsLd.observe(viewLifecycleOwner) {
            foodVm.products = it
            rerender.value = Unit
        }
        foodVm.optionsLd.observe(viewLifecycleOwner) {
            foodVm.options = it
            rerender.value = Unit
        }
        foodVm.groupsLd.observe(viewLifecycleOwner) { foodVm.groups = it }
    }

    private fun render() {
        val plans = foodVm.plansLd.value ?: return
        val rows = plans.map { plan ->
            val stats = FoodMath.stats(plan, foodVm.optionsById, foodVm.productsById)
            FoodPlanRow(plan, stats.perPersonGr, stats.avgPerDayPerPerson)
        }
        adapter.setItems(rows)
        binding.foodPlansEmpty.visibility = if (rows.isEmpty()) View.VISIBLE else View.GONE
    }

    private fun openPlan(planId: Int) {
        binding.root.findNavController().navigate(
            FoodHubFragmentDirections.actionNavigationFoodToEditFoodPlanFragment(planId)
        )
    }

    private companion object {
        val MENU_REPORT = Menu.FIRST
        val MENU_COPY = Menu.FIRST + 1
        val MENU_DELETE = Menu.FIRST + 2
    }

    /** Контекстное меню карточки (паттерн ListsFragment: иконки + тинт темы). */
    private fun showPlanMenu(anchor: View, plan: FoodPlan) {
        val popup = PopupMenu(requireContext(), anchor)
        MenuIcons.show(popup.menu)
        val iconTint = MaterialColors.getColor(anchor, android.R.attr.colorControlNormal)

        fun menuItem(id: Int, titleRes: Int, iconRes: Int) {
            popup.menu.add(Menu.NONE, id, Menu.NONE, titleRes).icon =
                AppCompatResources.getDrawable(requireContext(), iconRes)
                    ?.apply { setTint(iconTint) }
        }
        menuItem(MENU_REPORT, R.string.food_plan_menu_report, R.drawable.baseline_bar_chart_24)
        menuItem(MENU_COPY, R.string.copy, R.drawable.baseline_content_copy_24)
        menuItem(MENU_DELETE, R.string.delete, R.drawable.baseline_delete_24)

        popup.setOnMenuItemClickListener { item ->
            when (item.itemId) {
                MENU_REPORT -> {
                    binding.root.findNavController().navigate(
                        FoodHubFragmentDirections.actionNavigationFoodToFoodPlanReportFragment(plan.id)
                    )
                    true
                }
                MENU_COPY -> {
                    foodVm.duplicatePlan(plan.id)
                    Toast.makeText(requireContext(), R.string.saved, Toast.LENGTH_SHORT).show()
                    true
                }
                MENU_DELETE -> {
                    confirmDelete(plan)
                    true
                }
                else -> false
            }
        }
        popup.show()
    }

    private fun confirmDelete(plan: FoodPlan) {
        MaterialAlertDialogBuilder(requireContext())
            .setTitle(plan.name)
            .setMessage(R.string.food_delete_plan_confirm)
            .setPositiveButton(R.string.delete) { _, _ -> foodVm.deletePlan(plan.id) }
            .setNegativeButton(R.string.cancel, null)
            .show()
    }
}
