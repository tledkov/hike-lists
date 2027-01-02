package io.github.tledkov.hikelists.ui.food

import android.graphics.Color
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.ArrayAdapter
import android.widget.Toast
import androidx.activity.addCallback
import androidx.appcompat.content.res.AppCompatResources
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
import io.github.tledkov.hikelists.databinding.FragmentEditMealOptionBinding
import io.github.tledkov.hikelists.domain.food.FoodMath
import io.github.tledkov.hikelists.domain.food.MealType

/**
 * Редактор варианта меню: форма (имя/тип/рецепт) + ингредиенты с кластерами ±
 * и CAB-выбором. Паттерн EditListFragment: черновик в VM, Save сохраняет и
 * остаётся, Back без Save — отмена.
 */
class EditMealOptionFragment : Fragment() {

    private var _binding: FragmentEditMealOptionBinding? = null
    private val binding get() = _binding!!

    private val args: EditMealOptionFragmentArgs by navArgs()

    private val mealVm: MealEditorViewModel by activityViewModels {
        val app = requireActivity().application as App
        MealEditorViewModelFactory(app, app.mealRepository, app.foodCatalogRepository)
    }

    private val foodVm: FoodViewModel by activityViewModels {
        val app = requireActivity().application as App
        FoodViewModelFactory(app, app.foodCatalogRepository, app.mealRepository, app.foodPlanRepository)
    }

    private lateinit var adapter: MealIngredientsAdapter

    /** CAB-выбор ингредиентов (позиции черновика); пустое множество — режим выключен. */
    private val selectedIndices = mutableSetOf<Int>()

    /** Перерисовка строк при обновлении снапшотов справочников. */
    private val rerender = MutableLiveData<Unit>(null)

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?,
    ): View {
        _binding = FragmentEditMealOptionBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onDestroyView() {
        super.onDestroyView()
        _binding = null
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        mealVm.loadDraft(args.mealOptionId)

        adapter = MealIngredientsAdapter(
            onRowClick = { updateToolbar() },
            onQuantityChange = { index, delta -> changeQuantity(index, delta) },
            onLongClick = { index -> startSelection(index) },
            onToggleSelect = { index -> toggleSelection(index) },
        )
        binding.editMealIngredientsRv.adapter = adapter

        setupTypeDropdown()
        setupToolbar()
        setupBackHandler()

        binding.editMealNameInput.doAfterTextChanged { text ->
            mealVm.setDraftName(text?.toString() ?: "")
            refreshActionsEnabled()
        }
        binding.editMealDescInput.doAfterTextChanged { text ->
            mealVm.setDraftDescription(text?.toString() ?: "")
        }

        rerender.observe(viewLifecycleOwner) { render() }
        mealVm.draftLd.observe(viewLifecycleOwner) { onDraftChanged() }
        foodVm.groupsLd.observe(viewLifecycleOwner) {
            foodVm.groups = it
            rerender.value = Unit
        }
        foodVm.productsLd.observe(viewLifecycleOwner) {
            foodVm.products = it
            rerender.value = Unit
        }
    }

    private fun onDraftChanged() {
        val draft = mealVm.draftLd.value ?: return

        // Поля не трогаем, пока в них фокус (иначе курсор перескакивает).
        if (binding.editMealNameInput.hasFocus() == false &&
            binding.editMealNameInput.text.toString() != draft.name
        ) {
            binding.editMealNameInput.setText(draft.name)
            binding.editMealNameInput.setSelection(draft.name.length)
        }
        if (binding.editMealDescInput.hasFocus() == false &&
            binding.editMealDescInput.text.toString() != draft.description
        ) {
            binding.editMealDescInput.setText(draft.description)
        }
        refreshTypeDropdownSelection(draft.mealType)

        binding.editMealToolbar.menu.findItem(R.id.action_meal_delete)?.isVisible = draft.id != 0

        refreshActionsEnabled()
        render()
    }

    private fun render() {
        val draft = mealVm.draftLd.value ?: return
        val rows = draft.ingredients.mapIndexed { index, ingredient ->
            val product = foodVm.productsById[ingredient.foodProductId]
            MealIngredientsAdapter.IngredientRow(
                index = index,
                ingredient = ingredient,
                product = product,
                group = product?.foodGroupId?.let { foodVm.groupsById[it] },
                qtyText = FoodText.ingredientQuantityText(requireContext(), ingredient, product),
            )
        }
        adapter.setRows(rows)
        adapter.setSelectedIndices(selectedIndices)

        binding.editMealSummaryWeight.text = getString(
            R.string.food_meal_serving_weight,
            FoodText.weight(requireContext(), FoodMath.mealWeightGr(draft, foodVm.productsById)),
        )
        binding.editMealSummaryCount.text =
            getString(R.string.food_meal_products_count, draft.ingredients.size)
    }

    private fun setupTypeDropdown() {
        val labels = FoodText.mealTypeLabels(requireContext())
        val items = listOf(labels[MealType.BREAKFAST.ordinal], labels[MealType.SNACK.ordinal],
            labels[MealType.LUNCH.ordinal], labels[MealType.DINNER.ordinal])
        binding.editMealTypeInput.setAdapter(
            ArrayAdapter(requireContext(), android.R.layout.simple_list_item_1, items)
        )
        binding.editMealTypeInput.setOnItemClickListener { _, _, position, _ ->
            mealVm.setDraftMealType(MealType.entries[position])
        }
    }

    private fun refreshTypeDropdownSelection(type: MealType) {
        val expected = FoodText.mealTypeLabels(requireContext())[type.ordinal]
        if (binding.editMealTypeInput.text.toString() != expected) {
            binding.editMealTypeInput.setText(expected, false)
        }
    }

    private fun changeQuantity(index: Int, delta: Int) {
        val draft = mealVm.draftLd.value ?: return
        val ingredient = draft.ingredients.getOrNull(index) ?: return
        val product = foodVm.productsById[ingredient.foodProductId]
        val floor = FoodQuantity.floor(product, SettingsRepository.weightUnit, ingredient.quantity)
        mealVm.setIngredientQuantity(index, (ingredient.quantity + delta).coerceAtLeast(floor))
    }

    private fun refreshActionsEnabled() {
        binding.editMealToolbar.menu.findItem(R.id.action_meal_save)?.isEnabled =
            !binding.editMealNameInput.text.isNullOrBlank()
    }

    // --- Тулбар: обычный / CAB

    private fun setupToolbar() {
        binding.editMealToolbar.setNavigationOnClickListener {
            if (selectedIndices.isNotEmpty()) {
                clearSelection()
            } else {
                collapseAndExit()
            }
        }
        binding.editMealToolbar.setOnMenuItemClickListener { menuItem ->
            when (menuItem.itemId) {
                R.id.action_meal_save -> {
                    adapter.collapseCountEditing()
                    mealVm.saveDraft(binding.editMealNameInput.text.toString().trim())
                    Toast.makeText(requireContext(), R.string.saved, Toast.LENGTH_SHORT).show()
                    true
                }
                R.id.action_meal_add_product -> {
                    adapter.collapseCountEditing()
                    binding.root.findNavController()
                        .navigate(R.id.action_editMealOptionFragment_to_foodProductPickerFragment)
                    true
                }
                R.id.action_meal_delete -> {
                    confirmDeleteDraft()
                    true
                }
                R.id.action_meal_remove_selected -> {
                    removeSelected()
                    true
                }
                else -> false
            }
        }
        updateToolbar()
    }

    private fun updateToolbar() {
        val toolbar = binding.editMealToolbar
        if (selectedIndices.isEmpty()) {
            toolbar.title = getString(
                if (args.mealOptionId == -1) R.string.food_meal_editor_new else R.string.food_meal_editor_edit
            )
            toolbar.navigationIcon = AppCompatResources.getDrawable(
                requireContext(), R.drawable.baseline_arrow_back_24
            )?.apply { setTint(Color.WHITE) }
            toolbar.menu.clear()
            toolbar.inflateMenu(R.menu.menu_edit_meal_option)
            toolbar.overflowIcon = AppCompatResources.getDrawable(
                requireContext(), R.drawable.baseline_more_vert_24
            )?.apply { setTint(Color.WHITE) }
            refreshActionsEnabled()
        } else {
            toolbar.title = getString(R.string.selection_count, selectedIndices.size)
            toolbar.navigationIcon = AppCompatResources.getDrawable(
                requireContext(), R.drawable.baseline_close_24
            )?.apply { setTint(Color.WHITE) }
            toolbar.menu.clear()
            toolbar.inflateMenu(R.menu.menu_edit_meal_selection)
        }
    }

    private fun startSelection(index: Int) {
        selectedIndices.add(index)
        adapter.setSelectedIndices(selectedIndices)
        updateToolbar()
    }

    /** Тап по строке в режиме выбора — toggle (CAB-счётчик и удаление ведёт фрагмент). */
    private fun toggleSelection(index: Int) {
        if (index in selectedIndices) selectedIndices.remove(index) else selectedIndices.add(index)
        adapter.setSelectedIndices(selectedIndices)
        updateToolbar()
    }

    private fun clearSelection() {
        selectedIndices.clear()
        adapter.setSelectedIndices(selectedIndices)
        updateToolbar()
    }

    private fun removeSelected() {
        mealVm.removeIngredients(selectedIndices.toList())
        clearSelection()
    }

    private fun collapseAndExit() {
        adapter.collapseCountEditing()
        mealVm.resetDraft()
        binding.root.findNavController().popBackStack()
    }

    private fun confirmDeleteDraft() {
        val draft = mealVm.draftLd.value ?: return
        foodVm.slotUsage(draft.id) { slots ->
            MaterialAlertDialogBuilder(requireContext())
                .setTitle(draft.name)
                .setMessage(getString(R.string.food_delete_meal_confirm, slots))
                .setPositiveButton(R.string.delete) { _, _ ->
                    mealVm.deleteDraft()
                    binding.root.findNavController().popBackStack()
                }
                .setNegativeButton(R.string.cancel, null)
                .show()
        }
    }

    private fun setupBackHandler() {
        requireActivity().onBackPressedDispatcher.addCallback(viewLifecycleOwner) {
            when {
                selectedIndices.isNotEmpty() -> clearSelection()
                adapter.isCountEditing() -> adapter.collapseCountEditing()
                else -> {
                    mealVm.resetDraft()
                    isEnabled = false
                    requireActivity().onBackPressed()
                }
            }
        }
    }
}
