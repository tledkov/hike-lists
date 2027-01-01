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
import androidx.navigation.findNavController
import com.google.android.material.chip.Chip
import com.google.android.material.color.MaterialColors
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import io.github.tledkov.hikelists.App
import io.github.tledkov.hikelists.R
import io.github.tledkov.hikelists.databinding.FragmentFoodMealsBinding
import io.github.tledkov.hikelists.domain.food.FoodMath
import io.github.tledkov.hikelists.domain.food.MealOption
import io.github.tledkov.hikelists.domain.food.MealType
import io.github.tledkov.hikelists.ui.common.MenuIcons

/** Таб «Меню»: чипы-фильтры по типу приёма + строки вариантов (тап — редактор). */
class FoodMealsListFragment : Fragment() {

    private var _binding: FragmentFoodMealsBinding? = null
    private val binding get() = _binding!!

    private val foodVm: FoodViewModel by activityViewModels {
        val app = requireActivity().application as App
        FoodViewModelFactory(app, app.foodCatalogRepository, app.mealRepository, app.foodPlanRepository)
    }

    private lateinit var adapter: FoodMealsAdapter

    /** Чипы: (тип приёма, null = «Все»). */
    private val chipTypes = listOf<MealType?>(null, MealType.BREAKFAST, MealType.SNACK, MealType.LUNCH, MealType.DINNER)

    /** Гард от каскада: программная расстановка isChecked не должна дёргать фильтр. */
    private var syncingChips = false

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?,
    ): View {
        _binding = FragmentFoodMealsBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onDestroyView() {
        super.onDestroyView()
        _binding = null
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        adapter = FoodMealsAdapter(
            onClick = { option ->
                binding.root.findNavController().navigate(
                    FoodHubFragmentDirections.actionNavigationFoodToEditMealOptionFragment(option.id)
                )
            },
            onLongClick = { anchor, option -> showMealMenu(anchor, option) },
        )
        binding.foodMealsRv.adapter = adapter

        setupChips()

        foodVm.mealFilter.observe(viewLifecycleOwner) { syncChips(); render() }
        foodVm.optionsLd.observe(viewLifecycleOwner) {
            foodVm.options = it
            render()
        }
        foodVm.productsLd.observe(viewLifecycleOwner) {
            foodVm.products = it
            render()
        }
    }

    private fun setupChips() {
        val titles = listOf(
            R.string.food_filter_all,
            R.string.meal_breakfast,
            R.string.meal_snack,
            R.string.meal_lunch,
            R.string.meal_dinner,
        )
        chipTypes.forEachIndexed { index, type ->
            val chip = Chip(requireContext()).apply {
                text = getString(titles[index])
                isCheckable = true
                setOnCheckedChangeListener { _, checked ->
                    if (checked && !syncingChips) foodVm.setMealFilter(type)
                }
            }
            binding.foodMealsChips.addView(chip)
        }
        syncChips()
    }

    private fun syncChips() {
        syncingChips = true
        val current = foodVm.mealFilter.value
        for (i in 0 until binding.foodMealsChips.childCount) {
            (binding.foodMealsChips.getChildAt(i) as Chip).isChecked = chipTypes[i] == current
        }
        syncingChips = false
    }

    private fun render() {
        val filter = foodVm.mealFilter.value
        val rows = (foodVm.optionsLd.value ?: emptyList())
            .filter { filter == null || it.mealType == filter }
            .map { option ->
                FoodMealsAdapter.MealRow(
                    option = option,
                    weightGr = FoodMath.mealWeightGr(option, foodVm.productsById),
                    preview = FoodMealsAdapter.previewOf(option, foodVm.productsById),
                )
            }
        adapter.setItems(rows)
        binding.foodMealsEmpty.visibility = if (rows.isEmpty()) View.VISIBLE else View.GONE
    }

    private companion object {
        val MENU_COPY = Menu.FIRST
        val MENU_DELETE = Menu.FIRST + 1
    }

    private fun showMealMenu(anchor: View, option: MealOption) {
        val popup = PopupMenu(requireContext(), anchor)
        MenuIcons.show(popup.menu)
        val iconTint = MaterialColors.getColor(anchor, android.R.attr.colorControlNormal)

        fun menuItem(id: Int, titleRes: Int, iconRes: Int) {
            popup.menu.add(Menu.NONE, id, Menu.NONE, titleRes).icon =
                AppCompatResources.getDrawable(requireContext(), iconRes)
                    ?.apply { setTint(iconTint) }
        }
        menuItem(MENU_COPY, R.string.copy, R.drawable.baseline_content_copy_24)
        menuItem(MENU_DELETE, R.string.delete, R.drawable.baseline_delete_24)

        popup.setOnMenuItemClickListener { item ->
            when (item.itemId) {
                MENU_COPY -> {
                    foodVm.duplicateOption(option.id)
                    Toast.makeText(requireContext(), R.string.saved, Toast.LENGTH_SHORT).show()
                    true
                }
                MENU_DELETE -> {
                    foodVm.slotUsage(option.id) { slots ->
                        MaterialAlertDialogBuilder(requireContext())
                            .setTitle(option.name)
                            .setMessage(getString(R.string.food_delete_meal_confirm, slots))
                            .setPositiveButton(R.string.delete) { _, _ -> foodVm.deleteOption(option.id) }
                            .setNegativeButton(R.string.cancel, null)
                            .show()
                    }
                    true
                }
                else -> false
            }
        }
        popup.show()
    }
}
