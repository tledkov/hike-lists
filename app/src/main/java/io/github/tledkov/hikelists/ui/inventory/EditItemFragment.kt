package io.github.tledkov.hikelists.ui.inventory

import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.ArrayAdapter
import androidx.core.widget.doAfterTextChanged
import androidx.fragment.app.Fragment
import androidx.fragment.app.activityViewModels
import androidx.navigation.findNavController
import io.github.tledkov.hikelists.App
import io.github.tledkov.hikelists.R
import io.github.tledkov.hikelists.databinding.FragmentItemEditBinding
import io.github.tledkov.hikelists.domain.Category
import io.github.tledkov.hikelists.domain.InventoryItem
import io.github.tledkov.hikelists.domain.Weight

class EditItemFragment : Fragment() {

    private val inventoryVm: InventoryViewModel by activityViewModels {
        InventoryViewModelFactory(
            requireActivity().application,
            (requireActivity().application as App).categoryRepository,
            (requireActivity().application as App).inventoryItemRepository,
        )
    }

    private var _binding: FragmentItemEditBinding? = null

    // This property is only valid between onCreateView and
    // onDestroyView.
    private val binding get() = _binding!!

    private var selectedCategory: Category? = null

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View {
        _binding = FragmentItemEditBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)

        setupToolbar()
        setupCategoryDropdown()
        setupFieldErrorReset()
        fillFormWithItem(inventoryVm.editingItem)
    }

    private fun setupToolbar() {
        binding.itemEditToolbar.setNavigationOnClickListener { view ->
            view.findNavController().popBackStack()
        }

        binding.itemEditToolbar.setOnMenuItemClickListener { menuItem ->
            when (menuItem.itemId) {
                R.id.action_save -> {
                    save()
                    true
                }
                R.id.action_delete -> {
                    delete()
                    true
                }
                else -> false
            }
        }
    }

    private fun setupCategoryDropdown() {
        val categories = inventoryVm.categories
        val adapter = ArrayAdapter(requireContext(), android.R.layout.simple_list_item_1, categories)
        binding.editItemCategorySpin.setAdapter(adapter)
        binding.editItemCategorySpin.setOnItemClickListener { _, _, position, _ ->
            selectedCategory = categories.getOrNull(position)
            binding.editItemCategoryLayout.error = null
        }
    }

    private fun setupFieldErrorReset() {
        binding.editItemEditItemName.doAfterTextChanged {
            binding.editItemNameLayout.error = null
        }
        binding.editItemEditWeight.doAfterTextChanged {
            binding.editItemWeightLayout.error = null
        }
    }

    private fun fillFormWithItem(item: InventoryItem?) {
        if (item == null) {
            binding.itemEditToolbar.title = requireContext().resources.getString(R.string.edit_item_title_new)
            binding.itemEditToolbar.menu.findItem(R.id.action_delete).isVisible = false
        } else {
            binding.itemEditToolbar.title = requireContext().resources.getString(R.string.edit_item_title_edit)
            binding.itemEditToolbar.menu.findItem(R.id.action_delete).isVisible = true

            binding.editItemEditItemName.setText(item.name)
            binding.editItemEditNotes.setText(item.description)
            binding.editItemEditWeight.setText(item.weight.value().toString())

            selectedCategory = item.category
            if (item.category != null) {
                binding.editItemCategorySpin.setText(item.category.name, false)
            }
        }
    }

    private fun delete() {
        val item = inventoryVm.editingItem ?: return
        inventoryVm.deleteItem(item.id)
        requireView().findNavController().popBackStack()
    }

    private fun save() {
        val name = binding.editItemEditItemName.text?.toString()?.trim().orEmpty()
        val notes = binding.editItemEditNotes.text?.toString()?.trim().orEmpty()
        val weightGr = binding.editItemEditWeight.text?.toString()?.trim()?.toIntOrNull()

        var valid = true
        if (name.isBlank()) {
            binding.editItemNameLayout.error = requireContext().resources.getString(R.string.error_item_name_required)
            valid = false
        }
        if (weightGr == null) {
            binding.editItemWeightLayout.error = requireContext().resources.getString(R.string.error_weight_invalid)
            valid = false
        }
        if (selectedCategory == null) {
            binding.editItemCategoryLayout.error = requireContext().resources.getString(R.string.error_category_required)
            valid = false
        }
        if (!valid || weightGr == null) return

        val item = InventoryItem(
            id = inventoryVm.editingItem?.id ?: 0,
            category = selectedCategory,
            weight = Weight.from(weightGr),
            name = name,
            description = notes,
            img = ""
        )
        inventoryVm.upsertItem(item)
        requireView().findNavController().popBackStack()
    }

    override fun onDestroyView() {
        super.onDestroyView()
        _binding = null
    }
}
