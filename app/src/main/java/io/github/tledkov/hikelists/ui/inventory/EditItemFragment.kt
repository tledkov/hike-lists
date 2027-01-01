package io.github.tledkov.hikelists.ui.inventory

import android.os.Bundle
import android.text.InputType
import android.text.method.DigitsKeyListener
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.core.widget.doAfterTextChanged
import androidx.fragment.app.Fragment
import androidx.fragment.app.activityViewModels
import androidx.navigation.findNavController
import io.github.tledkov.hikelists.App
import io.github.tledkov.hikelists.R
import io.github.tledkov.hikelists.data.SettingsRepository
import io.github.tledkov.hikelists.databinding.FragmentItemEditBinding
import io.github.tledkov.hikelists.domain.Category
import io.github.tledkov.hikelists.domain.InventoryItem
import io.github.tledkov.hikelists.domain.Weight
import io.github.tledkov.hikelists.domain.WeightUnit
import io.github.tledkov.hikelists.ui.common.ColorDotDropdownAdapter
import io.github.tledkov.hikelists.ui.common.WeightInput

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

    /** Единицы поля веса — из настроек на момент открытия редактора. */
    private var weightUnit = WeightUnit.GRAM

    /** Локаль приложения: по ней пишется и читается разделитель дробной части. */
    private val appLocale get() = binding.root.resources.configuration.locales[0]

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
        setupWeightField()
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

    /**
     * Поле веса работает в единицах из настроек: граммы (целые) или унции с дробной
     * частью. Пересчёт в граммы и обратно — [WeightInput]; хранение всегда в граммах.
     */
    private fun setupWeightField() {
        weightUnit = SettingsRepository.weightUnit
        binding.editItemWeightLayout.suffixText = getString(
            when (weightUnit) {
                WeightUnit.GRAM -> R.string.weight_unit_gram
                WeightUnit.OUNCE -> R.string.weight_unit_ounce
                WeightUnit.POUND -> R.string.weight_unit_pound
            }
        )
        // Два независимых свойства поля, и задавать их надо по отдельности:
        // 1) какие символы принимает поле — фильтр цифр с локалью принимает её
        //    разделитель («,» в русском), а созданный через setInputType — только «.»;
        // 2) какая клавиатура покажется — тип поля. setKeyListener сбрасывает его
        //    в «текст» (клавиатура становится буквенной), поэтому тип задаём следом.
        val decimal = WeightInput.isDecimal(weightUnit)
        binding.editItemEditWeight.keyListener =
            DigitsKeyListener.getInstance(appLocale, false, decimal)
        binding.editItemEditWeight.setRawInputType(
            InputType.TYPE_CLASS_NUMBER or
                if (decimal) InputType.TYPE_NUMBER_FLAG_DECIMAL else 0
        )
    }

    private fun setupCategoryDropdown() {
        val categories = inventoryVm.categories
        // Кружок цвета категории в раскрытом списке (как в строках справочника).
        val adapter = ColorDotDropdownAdapter(
            requireContext(),
            categories.map { ColorDotDropdownAdapter.Row(it.name, it.color) },
        )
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
            binding.editItemEditWeight.setText(WeightInput.format(item.weight, weightUnit, appLocale))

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
        val weight = readWeight()

        var valid = true
        if (name.isBlank()) {
            binding.editItemNameLayout.error = requireContext().resources.getString(R.string.error_item_name_required)
            valid = false
        }
        if (weight == null) {
            binding.editItemWeightLayout.error = requireContext().resources.getString(R.string.error_weight_invalid)
            valid = false
        }
        if (selectedCategory == null) {
            binding.editItemCategoryLayout.error = requireContext().resources.getString(R.string.error_category_required)
            valid = false
        }
        if (!valid || weight == null) return

        val item = InventoryItem(
            id = inventoryVm.editingItem?.id ?: 0,
            category = selectedCategory,
            weight = weight,
            name = name,
            description = notes
        )
        inventoryVm.upsertItem(item)
        requireView().findNavController().popBackStack()
    }

    /**
     * Вес из поля. Если текст в поле тот же, что подставили при открытии, вес берётся
     * из предмета как есть: при имперских единицах поле показывает унции, округлённые
     * до 0.1, и повторный пересчёт сдвигал бы вес (330 г → «11.6» → 329 г).
     */
    private fun readWeight(): Weight? {
        val text = binding.editItemEditWeight.text?.toString() ?: return null
        val original = inventoryVm.editingItem?.weight
        if (original != null && text == WeightInput.format(original, weightUnit, appLocale)) {
            return original
        }
        return WeightInput.parse(text, weightUnit)
    }

    override fun onDestroyView() {
        super.onDestroyView()
        _binding = null
    }
}
