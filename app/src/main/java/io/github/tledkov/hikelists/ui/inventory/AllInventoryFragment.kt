package io.github.tledkov.hikelists.ui.inventory

import android.app.AlertDialog
import android.graphics.Color
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.activity.OnBackPressedCallback
import androidx.appcompat.content.res.AppCompatResources
import androidx.fragment.app.Fragment
import androidx.fragment.app.activityViewModels
import androidx.navigation.findNavController
import com.google.android.material.tabs.TabLayout
import com.google.android.material.tabs.TabLayoutMediator
import io.github.tledkov.hikelists.App
import io.github.tledkov.hikelists.R
import io.github.tledkov.hikelists.databinding.FragmentAllInventoryBinding

/**
 * Экран инвентаря: тулбар (поиск, сортировка, «+») и вкладки категорий.
 * Долгий тап по предмету включает мультиселект — тулбар становится
 * шапкой-«CAB» (перекатегоризация и удаление выбранных).
 */
class AllInventoryFragment : Fragment() {

    private val inventoryVm: InventoryViewModel by activityViewModels {
        InventoryViewModelFactory(
            requireActivity().application,
            (requireActivity().application as App).categoryRepository,
            (requireActivity().application as App).inventoryItemRepository,
        )
    }

    private var _binding: FragmentAllInventoryBinding? = null

    private val binding get() = _binding!!

    private lateinit var pagerAdapter: CategoryTabsPagerAdapter

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View {
        _binding = FragmentAllInventoryBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)

        binding.categoryTabs.viewpager.offscreenPageLimit = 5

        pagerAdapter = CategoryTabsPagerAdapter(
            this,
            inventoryVm,
            CategoryItemsFragment.MODE_EDIT,
        )

        binding.categoryTabs.viewpager.setAdapter(pagerAdapter)
        TabLayoutMediator(
            binding.categoryTabs.tabs,
            binding.categoryTabs.viewpager,
            true
        ) { tab, position ->
            tab.text = inventoryVm.tabs[position].name()
        }.attach()

        // Смена вкладки (тап по табу или свайп страницы — медиатор синхронизирует
        // выделение таба) сбрасывает выбор: действия CAB относятся к одной вкладке.
        binding.categoryTabs.tabs.addOnTabSelectedListener(object : TabLayout.OnTabSelectedListener {
            override fun onTabSelected(tab: TabLayout.Tab) {
                inventoryVm.clearSelection()
            }

            override fun onTabUnselected(tab: TabLayout.Tab) = Unit

            override fun onTabReselected(tab: TabLayout.Tab) = Unit
        })

        inventoryVm.categoriesLd.observe(viewLifecycleOwner) { categories ->
            inventoryVm.updateCategories(categories)
            pagerAdapter.notifyDataSetChanged()
        }

        inventoryVm.allItemsLd.observe(viewLifecycleOwner) { allItems ->
            inventoryVm.updateAllItems(allItems)
            pagerAdapter.notifyDataSetChanged()
        }

        // Тулбар следует за выбором: пусто — обычный, есть выбранные — CAB.
        // LiveData доставляет начальное (пустое) значение сразу.
        inventoryVm.selectedIdsLd.observe(viewLifecycleOwner) { selected ->
            if (selected.isEmpty()) setupToolbar() else setupSelectionToolbar(selected.size)
        }

        setupSelectionBack()
    }

    private fun setupToolbar() {
        val toolbar = binding.inventoryToolbar
        toolbar.title = null
        toolbar.navigationIcon = null
        toolbar.menu.clear()
        toolbar.inflateMenu(R.menu.menu_inventory)
        InventoryMenus.setupSearchAndSort(toolbar.menu, toolbar, inventoryVm)

        toolbar.setOnMenuItemClickListener { menuItem ->
            when (menuItem.itemId) {
                R.id.action_add -> {
                    inventoryVm.editingItem = null
                    view?.findNavController()
                        ?.navigate(R.id.action_navigation_inventory_to_editItemFragment)
                    true
                }
                else -> false
            }
        }
    }

    /**
     * Шапка-«CAB» режима выбора: счётчик вместо заголовка, ✕ закрывает
     * выбор, действия — перекатегоризация и удаление выбранных предметов.
     * ✕ тинтим явно белым: программный setNavigationIcon не получает тему
     * тулбара (Dark.ActionBar), вектор остался бы чёрным — как XML-иконки
     * меню (app:iconTint="@android:color/white").
     */
    private fun setupSelectionToolbar(count: Int) {
        val toolbar = binding.inventoryToolbar
        toolbar.title = getString(R.string.selection_count, count)
        toolbar.navigationIcon =
            AppCompatResources.getDrawable(requireContext(), R.drawable.baseline_close_24)
                ?.apply { setTint(Color.WHITE) }
        toolbar.setNavigationOnClickListener { inventoryVm.clearSelection() }
        toolbar.menu.clear()
        toolbar.inflateMenu(R.menu.menu_inventory_selection)

        toolbar.setOnMenuItemClickListener { menuItem ->
            when (menuItem.itemId) {
                R.id.action_recategorize -> {
                    showRecategorizeDialog()
                    true
                }
                R.id.action_delete_selected -> {
                    confirmDeleteSelected()
                    true
                }
                else -> false
            }
        }
    }

    /**
     * Перекатегоризация: категории + «Без категории» (последним);
     * выбор применяется сразу по тапу.
     */
    private fun showRecategorizeDialog() {
        val categories = inventoryVm.categories
        val targetIds: List<Int?> = categories.map { it.id } + listOf(null)
        val names = categories.map { it.name } + listOf(getString(R.string.stats_no_category))
        AlertDialog.Builder(requireContext())
            .setTitle(R.string.change_category)
            .setItems(names.toTypedArray()) { _, which ->
                inventoryVm.recategorizeSelectedItems(targetIds[which])
            }
            .setNegativeButton(R.string.cancel, null)
            .show()
    }

    /** Удаление выбранных — с подтверждением: предметы уйдут и из всех списков. */
    private fun confirmDeleteSelected() {
        AlertDialog.Builder(requireContext())
            .setMessage(R.string.delete_items_confirm)
            .setPositiveButton(R.string.delete) { _, _ -> inventoryVm.deleteSelectedItems() }
            .setNegativeButton(R.string.cancel, null)
            .show()
    }

    /** Системный back в режиме выбора закрывает выбор, а не экран. */
    private fun setupSelectionBack() {
        requireActivity().onBackPressedDispatcher.addCallback(
            viewLifecycleOwner,
            object : OnBackPressedCallback(true) {
                override fun handleOnBackPressed() {
                    if (inventoryVm.selectedIdsLd.value.isNullOrEmpty()) {
                        isEnabled = false
                        requireActivity().onBackPressed()
                    } else {
                        inventoryVm.clearSelection()
                    }
                }
            }
        )
    }

    override fun onDestroyView() {
        super.onDestroyView()
        _binding = null
    }
}
