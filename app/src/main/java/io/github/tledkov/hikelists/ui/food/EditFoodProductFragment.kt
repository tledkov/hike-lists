package io.github.tledkov.hikelists.ui.food

import android.os.Bundle
import android.text.InputType
import android.text.method.DigitsKeyListener
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.Toast
import androidx.core.content.ContextCompat
import androidx.core.widget.doAfterTextChanged
import androidx.fragment.app.Fragment
import androidx.fragment.app.activityViewModels
import androidx.lifecycle.MutableLiveData
import androidx.navigation.findNavController
import androidx.navigation.fragment.navArgs
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import io.github.tledkov.hikelists.App
import io.github.tledkov.hikelists.R
import io.github.tledkov.hikelists.data.SettingsRepository
import io.github.tledkov.hikelists.databinding.FragmentEditFoodProductBinding
import io.github.tledkov.hikelists.domain.Weight
import io.github.tledkov.hikelists.domain.WeightUnit
import io.github.tledkov.hikelists.domain.food.FoodProduct
import io.github.tledkov.hikelists.ui.common.ColorDotDropdownAdapter
import io.github.tledkov.hikelists.ui.common.WeightInput
import java.util.Locale

/**
 * Редактор продукта справочника «Раскладки»: форма (имя, тип, Навес/Штуки,
 * вес единицы + подпись, «Не нормируется на человека», заметки). Save — назад.
 */
class EditFoodProductFragment : Fragment() {

    private var _binding: FragmentEditFoodProductBinding? = null
    private val binding get() = _binding!!

    private val args: EditFoodProductFragmentArgs by navArgs()

    private val foodVm: FoodViewModel by activityViewModels {
        val app = requireActivity().application as App
        FoodViewModelFactory(app, app.foodCatalogRepository, app.mealRepository, app.foodPlanRepository)
    }

    /** Продукт под редактированием (null — новый). */
    private var original: FoodProduct? = null

    /** Выбранная группа (null — «без типа»); флаг для dropdown. */
    private var selectedGroupId: Int? = null

    private val rerender = MutableLiveData<Unit>(null)

    /** Локаль приложения (для форматирования/парсинга веса — как в EditItemFragment). */
    private val appLocale get() = binding.root.resources.configuration.locales[0]

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?,
    ): View {
        _binding = FragmentEditFoodProductBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onDestroyView() {
        super.onDestroyView()
        _binding = null
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        original = if (args.productId == -1) null else foodVm.productsById[args.productId]
        if (args.productId != -1 && original == null) {
            // Продукт могли удалить — выходим.
            binding.root.findNavController().popBackStack()
            return
        }

        if (args.productId == -1) {
            binding.editProductToolbar.title = getString(R.string.food_product_editor_new)
        } else {
            binding.editProductToolbar.title = getString(R.string.food_product_editor_edit)
            binding.editProductToolbar.menu.findItem(R.id.action_product_delete).isVisible = true
        }

        binding.editProductToolbar.setNavigationOnClickListener {
            binding.root.findNavController().popBackStack()
        }
        binding.editProductToolbar.setOnMenuItemClickListener { menuItem ->
            when (menuItem.itemId) {
                R.id.action_product_save -> {
                    save()
                    true
                }
                R.id.action_product_delete -> {
                    confirmDelete()
                    true
                }
                else -> false
            }
        }

        fillForm()
        setupGroupDropdown()
        setupUnitWeightField()
        // Подпись учёта и подсказка поля зависят от настройки единиц («Вес (г)» / «Вес (oz)»).
        val unitShort = FoodText.quantityUnitShort(requireContext())
        binding.editProductMeasureWeight.text = getString(R.string.food_measure_weight, unitShort)
        binding.editProductUnitWeightLayout.hint = getString(R.string.food_product_unit_weight_hint, unitShort)

        // Слушатель — на RadioGroup, не на кнопки: свой слушатель кнопки подменяет
        // внутренний трекер группы, и при смене выбора наш колбэк срабатывает ДО
        // того, как группа снимет прежнюю кнопку (piece.isChecked ещё true).
        binding.editProductMeasureGroup.setOnCheckedChangeListener { _, _ ->
            updateMeasureVisibility()
        }

        rerender.observe(viewLifecycleOwner) { refreshGroupSelection() }
        foodVm.groupsLd.observe(viewLifecycleOwner) {
            foodVm.groups = it
            rerender.value = Unit
        }
        refreshActionsEnabled()
        binding.editProductNameInput.doAfterTextChanged { refreshActionsEnabled() }
    }

    private fun fillForm() {
        val product = original ?: return
        binding.editProductNameInput.setText(product.name)
        selectedGroupId = product.foodGroupId
        if (product.measureType == FoodProduct.MeasureType.PIECE) {
            binding.editProductMeasurePiece.isChecked = true
            binding.editProductUnitWeightInput.setText(
                WeightInput.format(Weight(product.unitWeightGr), SettingsRepository.weightUnit, appLocale)
            )
            binding.editProductUnitLabelInput.setText(product.pieceUnitLabel)
        } else {
            binding.editProductMeasureWeight.isChecked = true
        }
        binding.editProductNotNormalizedCheck.isChecked = product.notNormalizedPerPerson
        binding.editProductDescInput.setText(product.description)
        updateMeasureVisibility()
    }

    private fun setupGroupDropdown() {
        refreshGroupSelection()
        binding.editProductGroupInput.setOnItemClickListener { _, _, position, _ ->
            // 0 — «без типа», далее — типы по порядку.
            selectedGroupId = if (position == 0) null else foodVm.groups[position - 1].id
        }
    }

    private fun refreshGroupSelection() {
        // Кружок цвета типа в раскрытом списке; «без типа» — серый (как строки
        // продуктов без типа — R.color.stripe_uncategorized).
        val rows = listOf(
            ColorDotDropdownAdapter.Row(
                getString(R.string.food_product_group_none),
                ContextCompat.getColor(requireContext(), R.color.stripe_uncategorized),
            )
        ) + foodVm.groups.map { ColorDotDropdownAdapter.Row(it.name, it.color) }
        val current = selectedGroupId?.let { id -> foodVm.groupsById[id]?.name }
            ?: getString(R.string.food_product_group_none)
        binding.editProductGroupInput.setAdapter(ColorDotDropdownAdapter(requireContext(), rows))
        if (binding.editProductGroupInput.text.toString() != current) {
            binding.editProductGroupInput.setText(current, false)
        }
    }

    /**
     * Поле «вес 1 шт» — в единицах настройки (как вес предмета в EditItemFragment,
     * грабля 17): суффикс g/oz, локальный разделитель, клавиатура с дробью при
     * имперской системе. Хранение — граммы.
     */
    private fun setupUnitWeightField() {
        val unit = SettingsRepository.weightUnit
        binding.editProductUnitWeightLayout.suffixText = getString(
            when (unit) {
                WeightUnit.GRAM -> R.string.weight_unit_gram
                WeightUnit.OUNCE -> R.string.weight_unit_ounce
                WeightUnit.POUND -> R.string.weight_unit_pound
            }
        )
        val decimal = WeightInput.isDecimal(unit)
        binding.editProductUnitWeightInput.keyListener =
            DigitsKeyListener.getInstance(appLocale, false, decimal)
        binding.editProductUnitWeightInput.setRawInputType(
            InputType.TYPE_CLASS_NUMBER or
                if (decimal) InputType.TYPE_NUMBER_FLAG_DECIMAL else 0
        )
    }

    private fun updateMeasureVisibility() {
        val piece = binding.editProductMeasurePiece.isChecked
        binding.editProductUnitWeightLayout.visibility = if (piece) View.VISIBLE else View.GONE
        binding.editProductUnitLabelLayout.visibility = if (piece) View.VISIBLE else View.GONE
    }

    private fun refreshActionsEnabled() {
        binding.editProductToolbar.menu.findItem(R.id.action_product_save).isEnabled =
            !binding.editProductNameInput.text.isNullOrBlank()
    }

    /**
     * «Вес 1 шт» из поля → граммы. Текст, который пользователь не менял, не
     * пересчитывается обратно (0.1 oz ≈ 2.83 г — обратный пересчёт молча сдвигал
     * бы вес, правило EditItemFragment.readWeight).
     */
    private fun readUnitWeightGr(): Int {
        val text = binding.editProductUnitWeightInput.text.toString().trim()
        val unit = SettingsRepository.weightUnit
        val originalProduct = original
        if (originalProduct != null &&
            text == WeightInput.format(Weight(originalProduct.unitWeightGr), unit, appLocale)
        ) {
            return originalProduct.unitWeightGr
        }
        return WeightInput.parse(text, unit)?.weightGr ?: 0
    }

    private fun save() {
        val name = binding.editProductNameInput.text.toString().trim()
        if (name.isBlank()) return
        val piece = binding.editProductMeasurePiece.isChecked
        // При учёте «Вес» кусочные поля скрыты и в БД не пишутся (0/пусто).
        val product = FoodProduct(
            id = original?.id ?: 0,
            foodGroupId = selectedGroupId,
            name = name,
            measureType = if (piece) FoodProduct.MeasureType.PIECE else FoodProduct.MeasureType.WEIGHT,
            unitWeightGr = if (piece) readUnitWeightGr() else 0,
            pieceUnitLabel = if (piece) binding.editProductUnitLabelInput.text.toString().trim() else "",
            notNormalizedPerPerson = binding.editProductNotNormalizedCheck.isChecked,
            description = binding.editProductDescInput.text.toString().trim(),
        )
        foodVm.upsertProduct(product)
        Toast.makeText(requireContext(), R.string.saved, Toast.LENGTH_SHORT).show()
        binding.root.findNavController().popBackStack()
    }

    private fun confirmDelete() {
        val product = original ?: return
        foodVm.productUsage(product.id) { usage ->
            MaterialAlertDialogBuilder(requireContext())
                .setTitle(product.name)
                .setMessage(
                    getString(R.string.food_delete_product_confirm, usage.ingredientCount, usage.plansWithExtra)
                )
                .setPositiveButton(R.string.delete) { _, _ ->
                    foodVm.deleteProduct(product.id)
                    binding.root.findNavController().popBackStack()
                }
                .setNegativeButton(R.string.cancel, null)
                .show()
        }
    }
}
