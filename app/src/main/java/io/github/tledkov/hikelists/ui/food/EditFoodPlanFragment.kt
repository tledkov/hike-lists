package io.github.tledkov.hikelists.ui.food

import android.graphics.Color
import android.os.Bundle
import android.view.LayoutInflater
import android.view.Menu
import android.view.View
import android.view.ViewGroup
import android.widget.ArrayAdapter
import android.widget.PopupMenu
import android.widget.Toast
import androidx.activity.addCallback
import androidx.appcompat.content.res.AppCompatResources
import androidx.core.content.ContextCompat
import androidx.fragment.app.Fragment
import androidx.fragment.app.activityViewModels
import androidx.lifecycle.MutableLiveData
import androidx.navigation.findNavController
import androidx.navigation.fragment.navArgs
import androidx.lifecycle.lifecycleScope
import com.google.android.material.color.MaterialColors
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import io.github.tledkov.hikelists.App
import io.github.tledkov.hikelists.R
import io.github.tledkov.hikelists.data.SettingsRepository
import io.github.tledkov.hikelists.databinding.DialogFoodTemplateBinding
import io.github.tledkov.hikelists.databinding.FragmentEditFoodPlanBinding
import io.github.tledkov.hikelists.domain.food.FoodMath
import io.github.tledkov.hikelists.domain.food.MealType
import io.github.tledkov.hikelists.domain.food.PlanExtra
import io.github.tledkov.hikelists.ui.common.MenuIcons
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle

/**
 * Планировщик раскладки по дням: «Итого» → отчёт, параметры (дни/даты,
 * участники), «Общее на поход» и секции дней со слотами. Паттерн
 * EditListFragment: черновик в VM, Save сохраняет и остаётся.
 */
class EditFoodPlanFragment : Fragment() {

    private var _binding: FragmentEditFoodPlanBinding? = null
    private val binding get() = _binding!!

    private val args: EditFoodPlanFragmentArgs by navArgs()

    private val planVm: FoodPlanEditorViewModel by activityViewModels {
        val app = requireActivity().application as App
        FoodPlanEditorViewModelFactory(app, app.foodPlanRepository, app.foodCatalogRepository)
    }

    private val foodVm: FoodViewModel by activityViewModels {
        val app = requireActivity().application as App
        FoodViewModelFactory(app, app.foodCatalogRepository, app.mealRepository, app.foodPlanRepository)
    }

    private lateinit var adapter: FoodPlanRowsAdapter

    private val rerender = MutableLiveData<Unit>(null)

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?,
    ): View {
        _binding = FragmentEditFoodPlanBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onDestroyView() {
        super.onDestroyView()
        _binding = null
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        planVm.loadDraft(args.foodPlanId)

        adapter = FoodPlanRowsAdapter(
            onSlotClick = { flatIndex -> showSlotPicker(flatIndex) },
            onSlotLongClick = { flatIndex, anchor -> showSlotMenu(flatIndex, anchor) },
            onAddMeal = { day -> showAddMealDialog(day) },
            onAddDay = { planVm.addDay() },
            onExtraClick = { index -> adapter.toggleExtraEditing(index) },
            onExtraLongClick = { index, anchor -> showExtraMenu(index, anchor) },
            onExtraQuantityChange = { index, delta -> changeExtraQuantity(index, delta) },
        )
        binding.editPlanRv.adapter = adapter

        setupToolbar()
        setupBars()
        setupBackHandler()

        rerender.observe(viewLifecycleOwner) { render() }
        planVm.draftLd.observe(viewLifecycleOwner) {
            refreshMenuVisibility()
            updateToolbarTitle()
            render()
        }
        foodVm.groupsLd.observe(viewLifecycleOwner) { foodVm.groups = it; rerender.value = Unit }
        foodVm.productsLd.observe(viewLifecycleOwner) { foodVm.products = it; rerender.value = Unit }
        foodVm.optionsLd.observe(viewLifecycleOwner) { foodVm.options = it; rerender.value = Unit }
    }

    // --- Тулбар

    private fun updateToolbarTitle() {
        val draft = planVm.draftLd.value ?: return
        val title = if (draft.name.isNotBlank()) draft.name else getString(R.string.food_new_plan)
        if (binding.editPlanToolbar.title.toString() != title) {
            binding.editPlanToolbar.title = title
        }
    }

    private fun refreshMenuVisibility() {
        val draft = planVm.draftLd.value ?: return
        val menu = binding.editPlanToolbar.menu
        menu.findItem(R.id.action_plan_delete)?.isVisible = draft.id != 0
        menu.findItem(R.id.action_plan_add_to_list)?.isVisible = draft.id != 0
    }

    private fun setupToolbar() {
        binding.editPlanToolbar.overflowIcon = AppCompatResources.getDrawable(
            requireContext(), R.drawable.baseline_more_vert_24
        )?.apply { setTint(Color.WHITE) }
        // Иконки overflow-пунктов скрыты по умолчанию (грабля 27).
        MenuIcons.show(binding.editPlanToolbar.menu)
        binding.editPlanToolbar.setNavigationOnClickListener {
            if (adapter.isExtraEditing()) {
                adapter.collapseExtraEditing()
            } else {
                exitEditor()
            }
        }
        binding.editPlanToolbar.setOnMenuItemClickListener { menuItem ->
            when (menuItem.itemId) {
                R.id.action_plan_save -> {
                    adapter.collapseExtraEditing()
                    planVm.saveDraft()
                    Toast.makeText(requireContext(), R.string.saved, Toast.LENGTH_SHORT).show()
                    true
                }
                R.id.action_plan_report -> {
                    openReport()
                    true
                }
                R.id.action_plan_meta -> {
                    adapter.collapseExtraEditing()
                    binding.root.findNavController().navigate(
                        EditFoodPlanFragmentDirections
                            .actionEditFoodPlanFragmentToEditFoodPlanMetaFragment(args.foodPlanId)
                    )
                    true
                }
                R.id.action_plan_template -> {
                    showTemplateDialog()
                    true
                }
                R.id.action_plan_add_to_list -> {
                    addToGearList()
                    true
                }
                R.id.action_plan_delete -> {
                    confirmDeleteDraft()
                    true
                }
                else -> false
            }
        }
    }

    private fun openReport() {
        val draft = planVm.draftLd.value ?: return
        if (draft.id == 0) {
            // Сначала сохраняем (отчёт читает сохранённую раскладку).
            planVm.saveDraft { id ->
                binding.root.findNavController().navigate(
                    EditFoodPlanFragmentDirections.actionEditFoodPlanFragmentToFoodPlanReportFragment(id)
                )
            }
        } else {
            binding.root.findNavController().navigate(
                EditFoodPlanFragmentDirections.actionEditFoodPlanFragmentToFoodPlanReportFragment(draft.id)
            )
        }
    }

    private fun exitEditor() {
        adapter.collapseExtraEditing()
        planVm.resetDraft()
        binding.root.findNavController().popBackStack()
    }

    private fun confirmDeleteDraft() {
        val draft = planVm.draftLd.value ?: return
        MaterialAlertDialogBuilder(requireContext())
            .setTitle(draft.name)
            .setMessage(R.string.food_delete_plan_confirm)
            .setPositiveButton(R.string.delete) { _, _ ->
                planVm.deleteDraft()
                binding.root.findNavController().popBackStack()
            }
            .setNegativeButton(R.string.cancel, null)
            .show()
    }

    private fun setupBackHandler() {
        requireActivity().onBackPressedDispatcher.addCallback(viewLifecycleOwner) {
            when {
                adapter.isExtraEditing() -> adapter.collapseExtraEditing()
                else -> {
                    planVm.resetDraft()
                    isEnabled = false
                    requireActivity().onBackPressed()
                }
            }
        }
    }

    // --- Шапка

    private fun setupBars() {
        binding.editPlanSummary.setOnClickListener { openReport() }
        binding.editPlanParamsDays.setOnClickListener {
            binding.root.findNavController().navigate(
                EditFoodPlanFragmentDirections
                    .actionEditFoodPlanFragmentToEditFoodPlanMetaFragment(args.foodPlanId)
            )
        }
        binding.editPlanParamsParticipants.setOnClickListener { showParticipantsDialog() }
    }

    /** Диалог числа участников: − / значение / +. */
    private fun showParticipantsDialog() {
        val draft = planVm.draftLd.value ?: return
        var value = draft.participantsCount
        val label = { v: Int -> getString(R.string.food_plan_participants, v) }
        // Простой ввод через кастомный степпер на AlertDialog с setView:
        val container = android.widget.LinearLayout(requireContext()).apply {
            orientation = android.widget.LinearLayout.HORIZONTAL
            gravity = android.view.Gravity.CENTER
            setPadding(16.dp(), 8.dp(), 16.dp(), 8.dp())
        }
        val valueView = android.widget.TextView(requireContext()).apply {
            text = label(value)
            textSize = 18f
            setPadding(24.dp(), 0, 24.dp(), 0)
            setTextColor(ContextCompat.getColor(context, R.color.text_primary))
        }
        // Кружки-кнопки как в XML-степперах: жёсткий размер 32dp, иначе
        // овал-фон вытягивается в «пилюлю» на wrap-content.
        fun stepperBtn(iconRes: Int, bgRes: Int): android.widget.ImageButton =
            android.widget.ImageButton(requireContext()).apply {
                layoutParams = android.widget.LinearLayout.LayoutParams(32.dp(), 32.dp())
                setImageDrawable(AppCompatResources.getDrawable(context, iconRes))
                setBackgroundResource(bgRes)
                imageTintList = android.content.res.ColorStateList.valueOf(
                    MaterialColors.getColor(this, android.R.attr.textColorPrimary)
                )
            }

        val minus = stepperBtn(R.drawable.baseline_remove_24, R.drawable.bg_count_minus)
        val plus = stepperBtn(R.drawable.baseline_add_24, R.drawable.bg_count_plus)
        minus.setOnClickListener {
            if (value > 1) {
                value--
                valueView.text = label(value)
            }
        }
        plus.setOnClickListener {
            if (value < 99) {
                value++
                valueView.text = label(value)
            }
        }
        container.addView(minus)
        container.addView(valueView)
        container.addView(plus)

        MaterialAlertDialogBuilder(requireContext())
            .setTitle(R.string.food_plan_participants_hint)
            .setView(container)
            .setPositiveButton(R.string.save) { _, _ -> planVm.setDraftParticipantsCount(value) }
            .setNegativeButton(R.string.cancel, null)
            .show()
    }

    private fun Int.dp(): Int = (this * resources.displayMetrics.density).toInt()

    // --- Рендер

    private fun render() {
        val draft = planVm.draftLd.value ?: return
        val stats = FoodMath.stats(draft, foodVm.optionsById, foodVm.productsById)
        val context = requireContext()

        binding.editPlanSummaryTotal.text = listOf(
            getString(R.string.food_plan_total, FoodText.weight(context, stats.perPersonGr)),
            getString(R.string.food_plan_per_day, FoodText.weight(context, stats.avgPerDayPerPerson)),
        ).joinToString(" · ")

        val dates = if (draft.startDateEpochDay != null) {
            val formatter = DateTimeFormatter.ofLocalizedDate(FormatStyle.SHORT)
            val start = LocalDate.ofEpochDay(draft.startDateEpochDay)
            val end = LocalDate.ofEpochDay(draft.startDateEpochDay + draft.daysCount - 1L)
            "${start.format(formatter)} – ${end.format(formatter)}"
        } else {
            ""
        }
        val daysLabel = getString(R.string.food_plan_params_days, draft.daysCount)
        binding.editPlanParamsDays.text =
            if (dates.isEmpty()) daysLabel else "$daysLabel · $dates"
        binding.editPlanParamsParticipants.text =
            getString(R.string.food_plan_participants, draft.participantsCount)

        val rows = mutableListOf<FoodPlanRowsAdapter.Row>()
        if (draft.extras.isNotEmpty()) {
            rows.add(FoodPlanRowsAdapter.ExtrasHeaderRow(FoodText.weight(context, stats.extrasGr)))
            draft.extras.forEachIndexed { index, extra ->
                val product = foodVm.productsById[extra.foodProductId]
                rows.add(
                    FoodPlanRowsAdapter.ExtraRow(
                        index = index,
                        extra = extra,
                        product = product,
                        group = product?.foodGroupId?.let { foodVm.groupsById[it] },
                        qtyText = FoodText.ingredientQuantityText(context, extraToIngredient(extra), product),
                    )
                )
            }
            rows.add(FoodPlanRowsAdapter.AddMealRow(dayNumber = 0))
        }
        for (day in 1..draft.daysCount) {
            val dayWeight = FoodMath.dayWeightGr(
                draft.slots.filter { it.dayNumber == day },
                foodVm.optionsById, foodVm.productsById, draft.participantsCount,
            )
            val dateText = draft.startDateEpochDay?.let {
                LocalDate.ofEpochDay(it + day - 1L)
                    .format(DateTimeFormatter.ofLocalizedDate(FormatStyle.SHORT))
            } ?: ""
            rows.add(FoodPlanRowsAdapter.DayHeaderRow(day, dateText, FoodText.weight(context, dayWeight)))
            draft.slots
                .filter { it.dayNumber == day }
                .sortedBy { it.sortOrder }
                .forEach { slot ->
                    val flatIndex = draft.slots.indexOf(slot)
                    val option = slot.mealOptionId?.let { foodVm.optionsById[it] }
                    val weightText = option?.let {
                        FoodText.weight(
                            context,
                            FoodMath.effectiveMealWeightGr(it, foodVm.productsById, draft.participantsCount),
                        )
                    } ?: ""
                    rows.add(
                        FoodPlanRowsAdapter.SlotRow(
                            flatIndex = flatIndex,
                            mealType = slot.mealType,
                            optionName = option?.name,
                            weightText = weightText,
                        )
                    )
                }
            // «+ приём пищи» — пока в дне есть незадействованные типы.
            val dayTypes = draft.slots
                .filter { it.dayNumber == day }
                .map { it.mealType }
                .toSet()
            if (dayTypes.size < MealType.entries.size) {
                rows.add(FoodPlanRowsAdapter.AddMealRow(day))
            }
        }
        rows.add(FoodPlanRowsAdapter.AddDayRow)
        adapter.setRows(rows)
    }

    private fun extraToIngredient(extra: PlanExtra): io.github.tledkov.hikelists.domain.food.MealIngredient =
        io.github.tledkov.hikelists.domain.food.MealIngredient(
            foodProductId = extra.foodProductId,
            quantity = extra.quantity,
            sortOrder = extra.sortOrder,
        )

    // --- Слоты

    private fun showSlotPicker(flatIndex: Int) {
        val draft = planVm.draftLd.value ?: return
        val slot = draft.slots.getOrNull(flatIndex) ?: return
        MealSlotPickerFragment.newInstance(flatIndex, slot.dayNumber).let { sheet ->
            sheet.onCreateMealRequested = {
                binding.root.findNavController().navigate(
                    EditFoodPlanFragmentDirections.actionEditFoodPlanFragmentToEditMealOptionFragment(-1)
                )
            }
            sheet.show(childFragmentManager, MealSlotPickerFragment::class.java.simpleName)
        }
    }

    private fun showSlotMenu(flatIndex: Int, anchor: View) {
        val draft = planVm.draftLd.value ?: return
        val slot = draft.slots.getOrNull(flatIndex) ?: return
        val popup = PopupMenu(requireContext(), anchor)
        MenuIcons.show(popup.menu)
        val iconTint = MaterialColors.getColor(anchor, android.R.attr.colorControlNormal)
        val menu = popup.menu
        if (slot.mealOptionId != null) {
            menu.add(Menu.NONE, MENU_CLEAR, Menu.NONE, R.string.food_slot_clear).icon =
                AppCompatResources.getDrawable(requireContext(), R.drawable.baseline_close_24)
                    ?.apply { setTint(iconTint) }
        }
        menu.add(Menu.NONE, MENU_REMOVE_SLOT, Menu.NONE, R.string.delete).icon =
            AppCompatResources.getDrawable(requireContext(), R.drawable.baseline_delete_24)
                ?.apply { setTint(iconTint) }
        popup.setOnMenuItemClickListener { item ->
            when (item.itemId) {
                MENU_CLEAR -> {
                    planVm.assignOption(flatIndex, null)
                    true
                }
                MENU_REMOVE_SLOT -> {
                    planVm.removeSlot(flatIndex)
                    true
                }
                else -> false
            }
        }
        popup.show()
    }

    /** Диалог выбора типа приёма для нового слота. */
    private fun showAddMealDialog(day: Int) {
        if (day == 0) {
            // «+» в секции «Общее на поход» — добавить продукты в extras.
            binding.root.findNavController().navigate(
                EditFoodPlanFragmentDirections
                    .actionEditFoodPlanFragmentToFoodProductPickerFragment(target = "extras")
            )
            return
        }
        val types = MealType.entries.toList()
        val labels = FoodText.mealTypeLabels(requireContext())
        MaterialAlertDialogBuilder(requireContext())
            .setTitle(getString(R.string.food_day_label, day))
            .setItems(labels.toTypedArray()) { _, which ->
                planVm.addSlot(day, types[which])
            }
            .setNegativeButton(R.string.cancel, null)
            .show()
    }

    // --- «Общее на поход»

    private fun changeExtraQuantity(index: Int, delta: Int) {
        val draft = planVm.draftLd.value ?: return
        val extra = draft.extras.getOrNull(index) ?: return
        val product = foodVm.productsById[extra.foodProductId]
        val floor = FoodQuantity.floor(product, SettingsRepository.weightUnit, extra.quantity)
        planVm.setExtraQuantity(index, (extra.quantity + delta).coerceAtLeast(floor))
    }

    private fun showExtraMenu(index: Int, anchor: View) {
        val popup = PopupMenu(requireContext(), anchor)
        MenuIcons.show(popup.menu)
        val iconTint = MaterialColors.getColor(anchor, android.R.attr.colorControlNormal)
        popup.menu.add(Menu.NONE, MENU_REMOVE_EXTRA, Menu.NONE, R.string.delete).icon =
            AppCompatResources.getDrawable(requireContext(), R.drawable.baseline_delete_24)
                ?.apply { setTint(iconTint) }
        popup.setOnMenuItemClickListener { item ->
            if (item.itemId == MENU_REMOVE_EXTRA) {
                planVm.removeExtra(index)
                true
            } else {
                false
            }
        }
        popup.show()
    }

    // --- Шаблон

    private fun showTemplateDialog() {
        val none = getString(R.string.food_template_none)
        val byType = MealType.entries.associateWith { type ->
            foodVm.options.filter { it.mealType == type }.sortedBy { it.name.lowercase() }
        }
        val selected = mutableMapOf<MealType, Int?>(
            MealType.BREAKFAST to null, MealType.SNACK to null,
            MealType.LUNCH to null, MealType.DINNER to null,
        )

        val dialogBinding = DialogFoodTemplateBinding.inflate(layoutInflater)
        val inputs = mapOf(
            MealType.BREAKFAST to dialogBinding.foodTemplateBreakfastInput,
            MealType.SNACK to dialogBinding.foodTemplateSnackInput,
            MealType.LUNCH to dialogBinding.foodTemplateLunchInput,
            MealType.DINNER to dialogBinding.foodTemplateDinnerInput,
        )
        inputs.forEach { (type, input) ->
            val options = byType.getValue(type)
            val items = mutableListOf(none) + options.map { it.name }
            input.setAdapter(ArrayAdapter(requireContext(), android.R.layout.simple_list_item_1, items))
            input.setText(items.first(), false)
            input.setOnItemClickListener { _, _, position, _ ->
                selected[type] = if (position == 0) null else options[position - 1].id
            }
        }

        MaterialAlertDialogBuilder(requireContext())
            .setTitle(R.string.food_template_title)
            .setView(dialogBinding.root)
            .setPositiveButton(R.string.food_apply) { _, _ ->
                planVm.applyTemplate(
                    selected[MealType.BREAKFAST], selected[MealType.SNACK],
                    selected[MealType.LUNCH], selected[MealType.DINNER],
                )
            }
            .setNegativeButton(R.string.cancel, null)
            .show()
    }

    // --- Мост в список снаряжения (Ф7)

    /**
     * «Добавить в список снаряжения»: Save, выбор списка (дерево с отступами),
     * создание/обновление позиции «Раскладка: имя» в категории с флагом «Еда».
     */
    private fun addToGearList() {
        val app = requireActivity().application as App
        val planName = planVm.draftLd.value?.name ?: return
        adapter.collapseExtraEditing()
        planVm.saveDraft { planId ->
            viewLifecycleOwner.lifecycleScope.launch {
                val lists = app.inventoryListRepository.getAllInventoryLists().first()
                if (lists.isEmpty()) {
                    Toast.makeText(requireContext(), R.string.food_add_to_list_no_lists, Toast.LENGTH_SHORT).show()
                    return@launch
                }
                // Первая категория с флагом «Еда» — считается один раз до диалога.
                val foodCategoryId = app.categoryRepository.getAllCategories().first()
                    .firstOrNull { it.isFood }?.id
                val names = lists.map { "    ".repeat(pathDepth(it.path)) + it.name }
                MaterialAlertDialogBuilder(requireContext())
                    .setTitle(R.string.food_add_to_list_title)
                    .setItems(names.toTypedArray()) { _, which ->
                        val list = lists[which]
                        viewLifecycleOwner.lifecycleScope.launch {
                            runCatching {
                                val itemName = getString(R.string.food_inventory_item_name, planName)
                                val updated = app.foodPlanRepository.addToInventoryList(
                                    planId, list.id, itemName, foodCategoryId
                                )
                                val toastRes =
                                    if (updated) R.string.food_updated_in_list else R.string.food_added_to_list
                                Toast.makeText(requireContext(), getString(toastRes, list.name), Toast.LENGTH_SHORT).show()
                            }.onFailure {
                                Toast.makeText(requireContext(), R.string.backup_error_prefix, Toast.LENGTH_SHORT).show()
                            }
                        }
                    }
                    .setNegativeButton(R.string.cancel, null)
                    .show()
            }
        }
    }

    /** Глубина вложенности по materialized path ('' — корень, '3' — ребёнок). */
    private fun pathDepth(path: String): Int =
        if (path.isEmpty()) 0 else path.split("/").size

    private companion object {
        val MENU_CLEAR = Menu.FIRST
        val MENU_REMOVE_SLOT = Menu.FIRST + 1
        val MENU_REMOVE_EXTRA = Menu.FIRST + 2
    }
}
