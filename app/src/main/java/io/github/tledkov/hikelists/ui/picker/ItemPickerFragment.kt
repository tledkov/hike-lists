package io.github.tledkov.hikelists.ui.picker

import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.fragment.app.Fragment
import androidx.fragment.app.activityViewModels
import androidx.navigation.findNavController
import com.google.android.material.tabs.TabLayoutMediator
import io.github.tledkov.hikelists.App
import io.github.tledkov.hikelists.R
import io.github.tledkov.hikelists.databinding.FragmentItemPickerBinding
import io.github.tledkov.hikelists.ui.inventory.CategoryItemsFragment
import io.github.tledkov.hikelists.ui.inventory.CategoryTabsPagerAdapter
import io.github.tledkov.hikelists.ui.inventory.InventoryMenus
import io.github.tledkov.hikelists.ui.inventory.InventoryViewModel
import io.github.tledkov.hikelists.ui.inventory.InventoryViewModelFactory
import io.github.tledkov.hikelists.ui.lists.ListsViewModel
import io.github.tledkov.hikelists.ui.lists.ListsViewModelFactory

/**
 * Экран добавления предметов в редактируемый список: каталог инвентаря
 * с табами по категориям, мультивыбор, кнопка Add внизу.
 * Отмена = обычный возврат (стрелка в тулбаре / системный back).
 */
class ItemPickerFragment : Fragment() {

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

    private val listsVm: ListsViewModel by activityViewModels {
        ListsViewModelFactory(
            requireActivity().application,
            (requireActivity().application as App).inventoryListRepository,
            (requireActivity().application as App).inventoryItemRepository,
        )
    }

    private var _binding: FragmentItemPickerBinding? = null
    private val binding get() = _binding!!

    private lateinit var pagerAdapter: CategoryTabsPagerAdapter

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View {
        _binding = FragmentItemPickerBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)

        // Предметы, уже лежащие в списке, показываются отмеченными (Q1 -> вариант A):
        // экран работает как "синхронизация состава": галочка = предмет в списке,
        // снял галочку = удаление, поставил = добавление. Применяется кнопкой Save.
        pickerVm.setSelected(
            listsVm.draftLd.value?.items?.map { it.item.id }?.toSet().orEmpty()
        )

        binding.itemPickerToolbar.setNavigationOnClickListener {
            it.findNavController().popBackStack()
        }

        // Поиск/сортировка каталога (фаза 5.5, Q7) — общие с инвентарём.
        InventoryMenus.setupSearchAndSort(
            binding.itemPickerToolbar.menu,
            binding.itemPickerToolbar,
            inventoryVm,
        )

        binding.categoryTabs.viewpager.offscreenPageLimit = 5

        pagerAdapter = CategoryTabsPagerAdapter(
            this,
            inventoryVm,
            CategoryItemsFragment.MODE_SELECT,
        )
        binding.categoryTabs.viewpager.setAdapter(pagerAdapter)
        TabLayoutMediator(
            binding.categoryTabs.tabs,
            binding.categoryTabs.viewpager,
            true
        ) { tab, position ->
            tab.text = inventoryVm.tabs[position].name()
        }.attach()

        inventoryVm.categoriesLd.observe(viewLifecycleOwner) { categories ->
            inventoryVm.updateCategories(categories)
            pagerAdapter.notifyDataSetChanged()
        }

        inventoryVm.allItemsLd.observe(viewLifecycleOwner) { allItems ->
            inventoryVm.updateAllItems(allItems)
            pagerAdapter.notifyDataSetChanged()
        }

        pickerVm.selectedIdsLd.observe(viewLifecycleOwner) { selectedIds ->
            binding.itemPickerSaveBtn.isEnabled = selectedIds.isNotEmpty()
        }

        binding.itemPickerSaveBtn.setOnClickListener {
            val selectedIds = pickerVm.selectedIdsLd.value ?: emptySet()
            val selectedItems = inventoryVm.allItems.filter { it.id in selectedIds }
            listsVm.applyItemSelection(selectedItems)
            pickerVm.clear()
            it.findNavController().popBackStack()
        }
    }

    override fun onDestroyView() {
        super.onDestroyView()
        _binding = null
    }
}
