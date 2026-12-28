package io.github.tledkov.hikelists.ui.inventory

import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.core.view.isVisible
import androidx.core.os.bundleOf
import androidx.fragment.app.Fragment
import androidx.fragment.app.activityViewModels
import androidx.lifecycle.lifecycleScope
import androidx.navigation.findNavController
import androidx.recyclerview.widget.LinearLayoutManager
import io.github.tledkov.hikelists.App
import io.github.tledkov.hikelists.R
import io.github.tledkov.hikelists.databinding.FragmentInventoryBinding
import io.github.tledkov.hikelists.domain.InventoryItem
import io.github.tledkov.hikelists.ui.picker.ItemPickerViewModel
import io.github.tledkov.hikelists.ui.picker.ItemPickerViewModelFactory

/**
 * Содержимое одной вкладки каталога инвентаря (список предметов категории).
 * Общий для экрана инвентаря и экрана выбора предметов в список:
 * поведение задаётся [MODE_EDIT] / [MODE_SELECT] в аргументах.
 */
class CategoryItemsFragment : Fragment(), ItemAdapter.OnItemClickListener {

    private val inventoryVm: InventoryViewModel by activityViewModels {
        InventoryViewModelFactory(
            requireActivity().application,
            (requireActivity().application as App).categoryRepository,
            (requireActivity().application as App).inventoryItemRepository,
        )
    }
    private val pickerVm: ItemPickerViewModel by activityViewModels {
        ItemPickerViewModelFactory(
            requireActivity().application,
        )
    }

    private var _binding: FragmentInventoryBinding? = null

    // This property is only valid between onCreateView and
    // onDestroyView.
    private val binding get() = _binding!!

    private lateinit var itemAdapter: ItemAdapter

    private val mode: Int
        get() = requireArguments().getInt(ARG_MODE)

    private val tabPosition: Int
        get() = requireArguments().getInt(ITEMS_KEY)

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View {
        _binding = FragmentInventoryBinding.inflate(inflater, container, false)
        val root: View = binding.root

        initRecyclerView()

        inventoryVm.allItemsLd.observe(viewLifecycleOwner) {
            refreshItems()
        }

        // Фильтр/сортировка (фаза 5): любое изменение — перерисовка текущей вкладки.
        inventoryVm.searchQueryLd.observe(viewLifecycleOwner) { refreshItems() }
        inventoryVm.sortModeLd.observe(viewLifecycleOwner) { refreshItems() }

        if (mode == MODE_SELECT) {
            pickerVm.selectedIdsLd.observe(viewLifecycleOwner) { selectedIds ->
                itemAdapter.setSelectedIds(selectedIds)
            }
        } else {
            // Мультиселект инвентаря: подсветка выбранных — общая для всех вкладок.
            inventoryVm.selectedIdsLd.observe(viewLifecycleOwner) { selectedIds ->
                itemAdapter.setSelectedIds(selectedIds)
            }
        }

        return root
    }

    private fun refreshItems() {
        val tabs = inventoryVm.tabs
        if (tabPosition >= tabs.size) return

        val items = tabs[tabPosition].items
        itemAdapter.setItems(items)
        binding.inventoryIdleText.isVisible = items.isEmpty()
    }

    override fun onDestroyView() {
        super.onDestroyView()
        _binding = null
    }

    private fun initRecyclerView() {
        itemAdapter = ItemAdapter(this)

        with(binding.inventoryItemList) {
            this.layoutManager = LinearLayoutManager(context)
            this.adapter = itemAdapter
            this.setHasFixedSize(true)
        }
    }

    override fun onItemClicked(view: View, item: InventoryItem) {
        when (mode) {
            MODE_SELECT -> pickerVm.toggle(item.id)
            else -> {
                if (inventoryVm.selectedIdsLd.value.isNullOrEmpty()) {
                    inventoryVm.editingItem = item
                    view.findNavController()
                        .navigate(R.id.action_navigation_inventory_to_editItemFragment)
                } else {
                    // Мультиселект: тап не открывает редактор, а переключает выбор.
                    inventoryVm.toggleSelection(item.id)
                }
            }
        }
    }

    override fun onItemLongClicked(view: View, item: InventoryItem): Boolean {
        if (mode == MODE_SELECT) return false
        inventoryVm.startSelection(item.id)
        return true
    }

    companion object {
        const val ITEMS_KEY: String = "items"
        const val ARG_MODE: String = "mode"

        const val MODE_EDIT: Int = 0
        const val MODE_SELECT: Int = 1

        fun newInstance(tabPosition: Int, mode: Int): CategoryItemsFragment {
            val fragment = CategoryItemsFragment()
            fragment.arguments = bundleOf(
                ITEMS_KEY to tabPosition,
                ARG_MODE to mode,
            )
            return fragment
        }
    }
}
