package io.github.tledkov.hikelists.ui.lists

import android.app.AlertDialog
import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.text.InputType
import android.text.method.DigitsKeyListener
import android.view.LayoutInflater
import android.view.Menu
import android.view.View
import android.view.ViewGroup
import android.view.inputmethod.InputMethodManager
import android.widget.PopupMenu
import android.widget.Toast
import androidx.activity.OnBackPressedCallback
import androidx.appcompat.content.res.AppCompatResources
import androidx.core.content.ContextCompat
import androidx.core.view.isVisible
import androidx.core.widget.doAfterTextChanged
import androidx.fragment.app.Fragment
import androidx.fragment.app.activityViewModels
import androidx.fragment.app.setFragmentResultListener
import androidx.navigation.findNavController
import androidx.navigation.fragment.navArgs
import androidx.recyclerview.widget.LinearLayoutManager
import com.google.android.material.color.MaterialColors
import io.github.tledkov.hikelists.App
import io.github.tledkov.hikelists.R
import io.github.tledkov.hikelists.data.SettingsRepository
import io.github.tledkov.hikelists.databinding.DialogTargetWeightBinding
import io.github.tledkov.hikelists.databinding.ListMainEditBinding
import io.github.tledkov.hikelists.domain.InventoryList
import io.github.tledkov.hikelists.domain.ListNode
import io.github.tledkov.hikelists.domain.Weight
import io.github.tledkov.hikelists.domain.WeightUnit
import io.github.tledkov.hikelists.ui.common.ColorPickerDialogFragment
import io.github.tledkov.hikelists.ui.common.ListColorPalette
import io.github.tledkov.hikelists.ui.common.MenuIcons
import io.github.tledkov.hikelists.ui.common.SwatchRow
import io.github.tledkov.hikelists.ui.common.WeightFormatter
import io.github.tledkov.hikelists.ui.common.WeightInput
import io.github.tledkov.hikelists.ui.inventory.InventoryViewModel
import io.github.tledkov.hikelists.ui.inventory.InventoryViewModelFactory

/**
 * Редактор списка: имя, цвет, состав и количество. Отметки «собрано» живут
 * на отдельном экране чеклиста (пункт меню, Q1 → вариант a: открытие чеклиста
 * сохраняет список). Ниже своих предметов — секции подсписков (фаза 9):
 * долгий тап на предмете — контекстное меню (редактировать / переложить /
 * удалить).
 */
class EditListFragment : Fragment(), ListItemsAdapter.OnItemClickListener {

    private val args: EditListFragmentArgs by navArgs()

    private val listsVm: ListsViewModel by activityViewModels {
        ListsViewModelFactory(
            requireActivity().application,
            (requireActivity().application as App).inventoryListRepository,
            (requireActivity().application as App).inventoryItemRepository,
        )
    }

    /** Предмет из контекстного меню правится в инвентаре через editingItem. */
    private val inventoryVm: InventoryViewModel by activityViewModels {
        InventoryViewModelFactory(
            requireActivity().application,
            (requireActivity().application as App).categoryRepository,
            (requireActivity().application as App).inventoryItemRepository,
        )
    }

    private var _binding: ListMainEditBinding? = null
    private val binding get() = _binding!!

    private lateinit var itemsAdapter: ListItemsAdapter

    /** Ряд свотчей цвета (палитра + «ромашка»), вид задаёт layout. */
    private var swatchRow: SwatchRow? = null

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View {
        _binding = ListMainEditBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)

        setupToolbar()
        setupNameField()
        setupRecyclerView()
        setupColorRow()
        setupStatsRow()
        setupCountEditingDismiss()

        // Черновик живёт в ViewModel: пересоздание фрагмента (поворот, процесс)
        // не теряет введённые данные.
        listsVm.loadDraft(args.listId)

        listsVm.draftLd.observe(viewLifecycleOwner) { draft ->
            draft ?: return@observe
            if (binding.listMainEditNameInput.text.toString() != draft.name) {
                binding.listMainEditNameInput.setText(draft.name)
            }
            swatchRow?.highlight(draft.color)
            refreshActionsEnabled(draft.name)
            // Удалять можно только сохранённый список — в том числе тот, что был
            // создан в этом визите (аргумент навигации всё ещё «новый список»).
            binding.listMainEditToolbar.menu.findItem(R.id.action_delete).isVisible = draft.id != 0
            updateRows()
        }

        // Переносы предметов между списком и подсписками меняют оба черновика.
        listsVm.sublistsLd.observe(viewLifecycleOwner) { updateRows() }

        // Новый список: сразу открываем клавиатуру на имени в тулбаре. После того
        // как список сохранён (Save или открытие чеклиста), возврат в редактор
        // клавиатуру уже не поднимает.
        if (args.listId == -1 && (listsVm.draftLd.value?.id ?: 0) == 0) {
            focusNameInput()
        }
    }

    override fun onStart() {
        super.onStart()
        // Возврат из правки предмета в инвентаре: обновляем снимки предметов
        // (имя, вес, категорию); количество и отметки не трогаются.
        listsVm.refreshItemSnapshots()
    }

    /** Строки редактора: свои предметы из черновика + секции подсписков. */
    private fun updateRows() {
        val draft = listsVm.draftLd.value ?: return
        itemsAdapter.setRows(draft, listsVm.sublistsLd.value.orEmpty())
    }

    private fun setupColorRow() {
        swatchRow = SwatchRow.populate(
            binding.listMainEditSwatches,
            binding.listMainEditColorCustom,
            listsVm.draftLd.value?.color,
            onSwatch = { color -> listsVm.setDraftColor(color) },
            onCustom = {
                ColorPickerDialogFragment.show(
                    parentFragmentManager,
                    listsVm.draftLd.value?.color ?: ListColorPalette.random(),
                )
            },
        )
        // «Палитра» произвольного цвета отдаёт результат через Fragment Result API.
        setFragmentResultListener(ColorPickerDialogFragment.RESULT_KEY) { _, bundle ->
            listsVm.setDraftColor(bundle.getInt(ColorPickerDialogFragment.RESULT_COLOR))
        }
    }

    /** Панель цвета показывается/скрывается пунктом «цвет списка» в overflow-меню. */
    private fun toggleColorRow() {
        binding.listMainEditColorRow.visibility =
            if (binding.listMainEditColorRow.isVisible) View.GONE else View.VISIBLE
    }

    /**
     * Строка статистики над списком: вес всего багажа (свои предметы + поддерево,
     * Q4 → a), обновляется по ходу редактирования. Если задан целевой вес (лимит
     * багажа) — «Итого: 10 kg / 20 kg»; при превышении лимита — красным (шрифт
     * и так жирный).
     */
    private fun updateStats(tree: List<ListNode>?) {
        val root = tree?.firstOrNull() ?: run {
            binding.listMainEditStatsRow.isVisible = false
            return
        }
        val target = root.list.targetGr
        binding.listMainEditStatsRow.isVisible = root.subtreeItemCount > 0 || target != null

        val context = requireContext()
        binding.listMainEditStatsTotalWeight.text = if (target != null) {
            getString(
                R.string.list_stats_total_with_target,
                WeightFormatter.formatListWeight(context, root.subtreeWeightGr),
                WeightFormatter.formatListWeight(context, target),
            )
        } else {
            getString(
                R.string.list_stats_total_weight,
                WeightFormatter.formatListWeight(context, root.subtreeWeightGr),
            )
        }

        val over = target != null && root.subtreeWeightGr > target
        binding.listMainEditStatsTotalWeight.setTextColor(
            if (over) {
                ContextCompat.getColor(context, R.color.stats_over_target)
            } else {
                // Обычный цвет — из темы (после красного возвращаем его же).
                MaterialColors.getColor(
                    binding.listMainEditStatsTotalWeight, android.R.attr.textColorPrimary
                )
            }
        )
    }

    /** Наблюдение дерева редактора + тап по строке статистики (без Save). */
    private fun setupStatsRow() {
        listsVm.editorTreeLd.observe(viewLifecycleOwner) { tree ->
            updateStats(tree)
        }

        binding.listMainEditStatsRow.setOnClickListener {
            // Незакрытый редактор количества применяем — черновик станет актуальным.
            itemsAdapter.collapseCountEditing()
            requireView().findNavController().navigate(
                EditListFragmentDirections.actionEditListFragmentToListStatsFragment(args.listId)
            )
        }
    }

    private fun focusNameInput() {
        binding.listMainEditNameInput.requestFocus()
        binding.listMainEditNameInput.post {
            val imm =
                requireContext().getSystemService(Context.INPUT_METHOD_SERVICE) as InputMethodManager
            imm.showSoftInput(binding.listMainEditNameInput, InputMethodManager.SHOW_IMPLICIT)
        }
    }

    /**
     * Делится багажом текстом в Markdown (чек-лист `- [x]`, итог жирным) —
     * читается как plain text и красиво рендерится в Telegram/мессенджерах.
     * Отметки — по всему дереву редактора (Q4 → a): свои предметы, ниже —
     * секции подсписков с их весом.
     */
    private fun shareDraft() {
        val tree = listsVm.editorTreeLd.value ?: return
        val root = tree.firstOrNull() ?: return
        val context = requireContext()

        val text = buildString {
            append("# ").append(
                root.list.name.ifBlank { context.getString(R.string.edit_list_title) }
            )
            append("\n\n")
            append("**")
            append(
                context.getString(
                    R.string.share_total,
                    WeightFormatter.formatListWeight(context, root.subtreeWeightGr)
                )
            )
            append(" — ")
            append(
                context.resources.getQuantityString(
                    R.plurals.items_count_plural, root.subtreeItemCount, root.subtreeItemCount
                )
            )
            append("**")
            append("\n\n")
            tree.forEach { node ->
                if (node.depth > 0) {
                    append("## ").append(node.list.name)
                    append(" — ")
                    append(WeightFormatter.formatListWeight(context, node.subtreeWeightGr))
                    append("\n\n")
                }
                node.list.items.forEach { item ->
                    append("- ").append(if (item.checked) "[x]" else "[ ]").append(" ")
                    append(item.item.name)
                    if (item.count > 1) append(" ×").append(item.count)
                    append(" — ")
                    append(WeightFormatter.formatItemWeight(context, item.item.weight.weightGr))
                    append("\n")
                }
            }
        }

        val intent = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_SUBJECT, root.list.name)
            putExtra(Intent.EXTRA_TEXT, text)
        }
        startActivity(Intent.createChooser(intent, getString(R.string.share_via)))
    }

    private fun setupToolbar() {
        // Кнопка overflow — явно белая, как иконки меню (app:iconTint): штатная
        // в светлой теме тёмная на фиолетовом тулбаре.
        binding.listMainEditToolbar.overflowIcon =
            AppCompatResources.getDrawable(requireContext(), R.drawable.baseline_more_vert_24)

        // Пункты overflow — с иконками (правило интерфейса): MenuBuilder прячет
        // их по умолчанию, поэтому включаем через MenuIcons.
        MenuIcons.show(binding.listMainEditToolbar.menu)

        binding.listMainEditToolbar.setNavigationOnClickListener { view ->
            // Уходя с экрана, применяем возможно незакрытый редактор количества
            // (изменение остаётся в черновике и попадёт в Save).
            itemsAdapter.collapseCountEditing()
            listsVm.resetDraft()
            view.findNavController().popBackStack()
        }

        binding.listMainEditToolbar.setOnMenuItemClickListener { menuItem ->
            when (menuItem.itemId) {
                R.id.action_save -> {
                    // Сохраняем и остаёмся на экране (без навигации назад).
                    itemsAdapter.collapseCountEditing()
                    listsVm.saveDraft(binding.listMainEditNameInput.text.toString().trim())
                    Toast.makeText(requireContext(), R.string.saved, Toast.LENGTH_SHORT).show()
                    true
                }
                R.id.action_add_item -> {
                    itemsAdapter.collapseCountEditing()
                    requireView().findNavController()
                        .navigate(R.id.action_editListFragment_to_itemPickerFragment)
                    true
                }
                R.id.action_checklist -> {
                    itemsAdapter.collapseCountEditing()
                    openChecklist()
                    true
                }
                R.id.action_change_color -> {
                    toggleColorRow()
                    true
                }
                R.id.action_target_weight -> {
                    showTargetWeightDialog()
                    true
                }
                R.id.action_share -> {
                    itemsAdapter.collapseCountEditing()
                    shareDraft()
                    true
                }
                R.id.action_delete -> {
                    listsVm.deleteDraft()
                    listsVm.resetDraft()
                    requireView().findNavController().popBackStack()
                    true
                }
                else -> false
            }
        }
    }

    /**
     * Чеклист работает с сохранённым списком: открытие сохраняет черновик
     * (как Save) и переходит к отметкам. Новый список получает id при вставке.
     */
    private fun openChecklist() {
        val name = binding.listMainEditNameInput.text.toString().trim()
        listsVm.saveDraft(name) { listId ->
            val navController = _binding?.root?.findNavController() ?: return@saveDraft
            navController.navigate(
                EditListFragmentDirections.actionEditListFragmentToChecklistFragment(listId)
            )
        }
    }

    private fun setupNameField() {
        binding.listMainEditNameInput.doAfterTextChanged { text ->
            listsVm.setDraftName(text?.toString().orEmpty())
        }
    }

    /**
     * Диалог «Целевой вес» (лимит багажа): ввод в «итоговых» единицах — кг/lb
     * с одним знаком (WeightInput.parseList). «Снять» убирает лимит (null).
     */
    private fun showTargetWeightDialog() {
        val dialogBinding = DialogTargetWeightBinding.inflate(layoutInflater)
        val weightUnit = SettingsRepository.weightUnit
        val appLocale = binding.root.resources.configuration.locales[0]

        dialogBinding.targetWeightLayout.suffixText = getString(
            when (weightUnit) {
                WeightUnit.GRAM -> R.string.weight_unit_kilogram
                WeightUnit.OUNCE, WeightUnit.POUND -> R.string.weight_unit_pound
            }
        )
        // Те же два свойства поля, что у веса предмета (грабля 17): фильтр цифр
        // с локальным разделителем + тип поля для клавиатуры, по порядку.
        dialogBinding.targetWeightInput.keyListener =
            DigitsKeyListener.getInstance(appLocale, false, true)
        dialogBinding.targetWeightInput.setRawInputType(
            InputType.TYPE_CLASS_NUMBER or InputType.TYPE_NUMBER_FLAG_DECIMAL
        )
        listsVm.draftLd.value?.targetGr?.let { target ->
            dialogBinding.targetWeightInput.setText(
                WeightInput.formatList(Weight(target), weightUnit, appLocale)
            )
        }

        val dialog = AlertDialog.Builder(requireContext())
            .setTitle(R.string.target_weight_title)
            .setView(dialogBinding.root)
            .setPositiveButton(R.string.save, null)
            .setNeutralButton(R.string.target_weight_clear, null)
            .setNegativeButton(R.string.cancel, null)
            .create()

        dialog.setOnShowListener {
            dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener {
                val text = dialogBinding.targetWeightInput.text?.toString().orEmpty()
                val weight = WeightInput.parseList(text, weightUnit)
                if (weight == null) {
                    dialogBinding.targetWeightLayout.error =
                        getString(R.string.error_weight_invalid)
                    return@setOnClickListener
                }
                listsVm.setDraftTargetWeight(weight.weightGr)
                dialog.dismiss()
            }
            dialog.getButton(AlertDialog.BUTTON_NEUTRAL).setOnClickListener {
                listsVm.setDraftTargetWeight(null)
                dialog.dismiss()
            }
        }
        dialog.show()
    }

    /** Save и «Чеклист» (он тоже сохраняет список) доступны при непустом имени. */
    private fun refreshActionsEnabled(name: String) {
        val enabled = name.isNotBlank()
        binding.listMainEditToolbar.menu.findItem(R.id.action_save).isEnabled = enabled
        binding.listMainEditToolbar.menu.findItem(R.id.action_checklist).isEnabled = enabled
    }

    private fun setupRecyclerView() {
        itemsAdapter = ListItemsAdapter(this)
        binding.listMainEditItemsRecyclerView.apply {
            layoutManager = LinearLayoutManager(requireContext())
            adapter = itemsAdapter
        }
    }

    private fun setupCountEditingDismiss() {
        // Системный back: если открыт редактор количества — закрыть его с применением,
        // иначе обычный выход с экрана.
        requireActivity().onBackPressedDispatcher.addCallback(
            viewLifecycleOwner,
            object : OnBackPressedCallback(true) {
                override fun handleOnBackPressed() {
                    if (itemsAdapter.isCountEditing()) {
                        itemsAdapter.collapseCountEditing()
                    } else {
                        listsVm.resetDraft()
                        requireView().findNavController().popBackStack()
                    }
                }
            }
        )

        // Клик по пустому месту экрана (вне строки) — закрыть редактор количества.
        binding.root.setOnClickListener {
            itemsAdapter.collapseCountEditing()
        }
    }

    override fun onItemRemoveClicked(position: Int) {
        listsVm.removeDraftItemAt(position)
    }

    override fun onItemCountChanged(position: Int, count: Int) {
        listsVm.setDraftItemCount(position, count)
    }

    override fun onItemLongClicked(
        position: Int,
        sublistId: Int?,
        usedItem: InventoryList.UsedItem,
        anchor: View,
    ) {
        showItemMenu(position, sublistId, usedItem, anchor)
    }

    /**
     * Контекстное меню предмета (долгий тап): редактировать (→ инвентарь),
     * переложить (в сам список или другой подсписок), удалить. Иконки слева
     * от названий — правило интерфейса (MenuIcons + тинт темы).
     */
    private fun showItemMenu(
        position: Int,
        sublistId: Int?,
        usedItem: InventoryList.UsedItem,
        anchor: View,
    ) {
        val targets = moveTargets(sublistId)
        val popup = PopupMenu(requireContext(), anchor)
        MenuIcons.show(popup.menu)
        val iconTint = MaterialColors.getColor(anchor, android.R.attr.colorControlNormal)

        fun menuItem(id: Int, titleRes: Int, iconRes: Int) {
            popup.menu.add(Menu.NONE, id, Menu.NONE, titleRes).icon =
                AppCompatResources.getDrawable(requireContext(), iconRes)
                    ?.apply { setTint(iconTint) }
        }
        menuItem(MENU_EDIT, R.string.menu_edit, R.drawable.baseline_edit_24)
        if (targets.isNotEmpty()) {
            menuItem(MENU_MOVE, R.string.move_item_to, R.drawable.baseline_move_24)
        }
        menuItem(MENU_DELETE, R.string.delete, R.drawable.baseline_delete_24)

        popup.setOnMenuItemClickListener { item ->
            when (item.itemId) {
                MENU_EDIT -> {
                    inventoryVm.editingItem = usedItem.item
                    requireView().findNavController()
                        .navigate(EditListFragmentDirections.actionEditListFragmentToEditItemFragment())
                    true
                }
                MENU_MOVE -> {
                    showMoveDialog(usedItem, sublistId, targets)
                    true
                }
                MENU_DELETE -> {
                    if (sublistId == null) {
                        listsVm.removeDraftItemAt(position)
                    } else {
                        listsVm.removeSublistItem(sublistId, usedItem.item.id)
                    }
                    true
                }
                else -> false
            }
        }
        popup.show()
    }

    /** Куда можно переложить предмет: сам список (null) + подсписки, кроме исходного. */
    private fun moveTargets(fromSublistId: Int?): List<Pair<Int?, String>> {
        val draft = listsVm.draftLd.value ?: return emptyList()
        val targets = mutableListOf<Pair<Int?, String>>()
        if (fromSublistId != null) {
            targets.add(null to draft.name.ifBlank { getString(R.string.edit_list_title) })
        }
        listsVm.sublistsLd.value.orEmpty()
            .filter { it.list.id != fromSublistId }
            .forEach { targets.add(it.list.id to it.list.name) }
        return targets
    }

    /** «Переложить в…»: один тап по цели — перенос и закрытие диалога. */
    private fun showMoveDialog(
        usedItem: InventoryList.UsedItem,
        fromSublistId: Int?,
        targets: List<Pair<Int?, String>>,
    ) {
        AlertDialog.Builder(requireContext())
            .setTitle(R.string.move_item)
            .setSingleChoiceItems(targets.map { it.second }.toTypedArray(), -1) { dialog, which ->
                listsVm.moveItem(fromSublistId, usedItem.item.id, targets[which].first)
                dialog.dismiss()
            }
            .setNegativeButton(R.string.cancel, null)
            .show()
    }

    override fun onDestroyView() {
        super.onDestroyView()
        _binding = null
    }

    private companion object {
        const val MENU_EDIT = Menu.FIRST
        const val MENU_MOVE = Menu.FIRST + 1
        const val MENU_DELETE = Menu.FIRST + 2
    }
}
