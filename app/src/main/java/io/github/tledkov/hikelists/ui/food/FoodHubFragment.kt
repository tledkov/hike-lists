package io.github.tledkov.hikelists.ui.food

import android.os.Bundle
import android.view.LayoutInflater
import android.view.Menu
import android.view.View
import android.view.ViewGroup
import android.widget.PopupMenu
import androidx.appcompat.content.res.AppCompatResources
import androidx.fragment.app.Fragment
import androidx.fragment.app.activityViewModels
import androidx.navigation.findNavController
import androidx.viewpager2.adapter.FragmentStateAdapter
import com.google.android.material.tabs.TabLayoutMediator
import io.github.tledkov.hikelists.App
import io.github.tledkov.hikelists.R
import io.github.tledkov.hikelists.databinding.FragmentFoodHubBinding
import io.github.tledkov.hikelists.domain.food.FoodPlanSort
import io.github.tledkov.hikelists.ui.common.MenuIcons

/**
 * Вкладка «Раскладка»: тулбар + 3 таба (Раскладки | Меню | Продукты) через
 * TabLayout + ViewPager2 — по образцу AllInventoryFragment.
 */
class FoodHubFragment : Fragment() {

    private var _binding: FragmentFoodHubBinding? = null
    private val binding get() = _binding!!

    private val foodVm: FoodViewModel by activityViewModels {
        val app = requireActivity().application as App
        FoodViewModelFactory(app, app.foodCatalogRepository, app.mealRepository, app.foodPlanRepository)
    }

    /** Текущий таб: 0 = раскладки, 1 = меню, 2 = продукты. */
    private var currentTab = 0

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?,
    ): View {
        _binding = FragmentFoodHubBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onDestroyView() {
        super.onDestroyView()
        _binding = null
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        binding.foodToolbar.title = getString(R.string.navigation_food)

        // Иконка overflow задаётся в коде (грабля 22): сортировка — never-пункт.
        binding.foodToolbar.overflowIcon = AppCompatResources.getDrawable(
            requireContext(), R.drawable.baseline_more_vert_24
        )?.apply { setTint(android.graphics.Color.WHITE) }

        val pagerAdapter = FoodTabsPagerAdapter(this)
        binding.foodTabs.viewpager.adapter = pagerAdapter
        binding.foodTabs.viewpager.offscreenPageLimit = 2
        TabLayoutMediator(
            binding.foodTabs.tabs,
            binding.foodTabs.viewpager,
            true,
        ) { tab, position ->
            tab.text = when (position) {
                0 -> getString(R.string.food_tab_plans)
                1 -> getString(R.string.food_tab_meals)
                else -> getString(R.string.food_tab_products)
            }
        }.attach()

        binding.foodTabs.tabs.addOnTabSelectedListener(object :
            com.google.android.material.tabs.TabLayout.OnTabSelectedListener {
            override fun onTabSelected(tab: com.google.android.material.tabs.TabLayout.Tab) {
                currentTab = tab.position
                updateMenuVisibility()
            }

            override fun onTabUnselected(tab: com.google.android.material.tabs.TabLayout.Tab) = Unit

            override fun onTabReselected(tab: com.google.android.material.tabs.TabLayout.Tab) = Unit
        })
        updateMenuVisibility()

        binding.foodToolbar.setOnMenuItemClickListener { menuItem ->
            when (menuItem.itemId) {
                R.id.action_food_add -> {
                    when (currentTab) {
                        0 -> navigateToPlan(-1)
                        1 -> navigateToMeal(-1)
                        else -> navigateToProduct(-1)
                    }
                    true
                }
                R.id.action_food_groups -> {
                    binding.root.findNavController()
                        .navigate(R.id.action_navigation_food_to_foodGroupsFragment)
                    true
                }
                R.id.action_food_sort -> {
                    showSortMenu()
                    true
                }
                else -> false
            }
        }
    }

    private fun updateMenuVisibility() {
        binding.foodToolbar.menu.findItem(R.id.action_food_sort).isVisible = currentTab == 0
        binding.foodToolbar.menu.findItem(R.id.action_food_groups).isVisible = currentTab == 2
    }

    private fun navigateToPlan(planId: Int) {
        binding.root.findNavController().navigate(
            FoodHubFragmentDirections.actionNavigationFoodToEditFoodPlanFragment(planId)
        )
    }

    private fun navigateToMeal(mealOptionId: Int) {
        binding.root.findNavController().navigate(
            FoodHubFragmentDirections.actionNavigationFoodToEditMealOptionFragment(mealOptionId)
        )
    }

    private fun navigateToProduct(productId: Int) {
        binding.root.findNavController().navigate(
            FoodHubFragmentDirections.actionNavigationFoodToEditFoodProductFragment(productId)
        )
    }

    /** Сортировка вкладки «Раскладки» — радио-меню, как во «Списках». */
    private fun showSortMenu() {
        val popup = PopupMenu(requireContext(), binding.foodToolbar)
        MenuIcons.show(popup.menu)
        val menu = popup.menu
        val modes = listOf(
            FoodPlanSort.SAVED_AT_DESC to R.string.sort_lists_date_desc,
            FoodPlanSort.SAVED_AT_ASC to R.string.sort_lists_date_asc,
            FoodPlanSort.NAME_ASC to R.string.sort_name_asc,
            FoodPlanSort.WEIGHT_DESC to R.string.sort_weight_desc,
            FoodPlanSort.WEIGHT_ASC to R.string.sort_weight_asc,
        )
        modes.forEachIndexed { index, (mode, titleRes) ->
            menu.add(Menu.NONE, Menu.FIRST + index, Menu.NONE, titleRes).apply {
                isCheckable = true
                isChecked = mode == foodVm.plansSortLd.value
            }
        }
        menu.setGroupCheckable(Menu.NONE, true, true)
        popup.setOnMenuItemClickListener { item ->
            val index = item.itemId - Menu.FIRST
            if (index in modes.indices) {
                foodVm.setPlansSort(modes[index].first)
                true
            } else {
                false
            }
        }
        popup.show()
    }
}

/** 3 таба хаба «Раскладка» (позиционно-ключевой, как CategoryTabsPagerAdapter). */
class FoodTabsPagerAdapter(fragment: Fragment) : FragmentStateAdapter(fragment) {

    override fun getItemCount(): Int = 3

    override fun createFragment(position: Int): Fragment = when (position) {
        0 -> FoodPlansListFragment()
        1 -> FoodMealsListFragment()
        else -> FoodProductsListFragment()
    }
}
