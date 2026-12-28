package io.github.tledkov.hikelists.ui.lists

import android.app.AlertDialog
import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.view.inputmethod.InputMethodManager
import android.widget.Toast
import androidx.activity.OnBackPressedCallback
import androidx.appcompat.content.res.AppCompatResources
import androidx.core.content.ContextCompat
import androidx.core.view.isVisible
import androidx.core.widget.doAfterTextChanged
import androidx.fragment.app.Fragment
import androidx.fragment.app.activityViewModels
import androidx.navigation.findNavController
import androidx.navigation.fragment.navArgs
import androidx.recyclerview.widget.LinearLayoutManager
import com.google.android.material.color.MaterialColors
import io.github.tledkov.hikelists.App
import io.github.tledkov.hikelists.R
import io.github.tledkov.hikelists.databinding.ListMainEditBinding
import io.github.tledkov.hikelists.domain.ListNode
import io.github.tledkov.hikelists.ui.common.MenuIcons
import io.github.tledkov.hikelists.ui.common.WeightFormatter
import io.github.tledkov.hikelists.ui.inventory.InventoryViewModel
import io.github.tledkov.hikelists.ui.inventory.InventoryViewModelFactory

/**
 * Редактор списка: имя, цвет, состав и количество. Отметки «собрано» живут
 * на отдельном экране чеклиста (пункт меню, Q1 → вариант a: открытие чеклиста
 * сохраняет список). Ниже своих предметов — секции подсписков (фаза 9).
 *
 * Долгий тап на предмете (своём или из подсписка) включает массовый выбор:
 * тулбар становится CAB-шапкой («Выбрано: N») с действиями — править
 * (при одном выбранном), переложить в подсписок, убрать из списка.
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

    /** Предмет из CAB правится в инвентаре через editingItem. */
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

    /**
     * Выбранные строки массового выбора (stableKey строк адаптера). Пустое
     * множество — режим выключен. Состояние UI-режима, а не черновика:
     * поворот экрана выбор сбрасывает, правки не теряются (они в ViewModel).
     */
    private var selectedKeys: Set<String> = emptySet()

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

        setupNormalToolbar()
        setupNameField()
        setupRecyclerView()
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
            refreshActionsEnabled(draft.name)
            // Удалять можно только сохранённый список — в том числе тот, что был
            // создан в этом визите (аргумент навигации всё ещё «новый список»).
            // Safe-call: в режиме выбора в меню нет этих пунктов.
            binding.listMainEditToolbar.menu.findItem(R.id.action_delete)?.isVisible = draft.id != 0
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

    // --- Тулбар: обычный режим и CAB массового выбора.

    /** Иконка тулбара белым: программные navigationIcon не тинтуются темой (грабля 34). */
    private fun whiteIcon(res: Int) =
        AppCompatResources.getDrawable(requireContext(), res)?.apply { setTint(Color.WHITE) }

    /** Переключает тулбар по состоянию выбора (LiveData-подобно: по факту смены). */
    private fun updateToolbar() {
        if (selectedKeys.isEmpty()) setupNormalToolbar() else setupSelectionToolbar()
    }

    private fun setupNormalToolbar() {
        val toolbar = binding.listMainEditToolbar
        toolbar.title = null
        toolbar.navigationIcon = whiteIcon(R.drawable.baseline_arrow_back_24)
        toolbar.setNavigationOnClickListener { view ->
            // Уходя с экрана, применяем возможно незакрытый редактор количества
            // (изменение остаётся в черновике и попадёт в Save).
            itemsAdapter.collapseCountEditing()
            listsVm.resetDraft()
            view.findNavController().popBackStack()
        }

        toolbar.menu.clear()
        toolbar.inflateMenu(R.menu.menu_edit_list)

        // Кнопка overflow — явно белая, как иконки меню (app:iconTint): штатная
        // в светлой теме тёмная на фиолетовом тулбаре.
        toolbar.overflowIcon =
            AppCompatResources.getDrawable(requireContext(), R.drawable.baseline_more_vert_24)

        // Пункты overflow — с иконками (правило интерфейса): MenuBuilder прячет
        // их по умолчанию, поэтому включаем через MenuIcons.
        MenuIcons.show(toolbar.menu)

        // Восстанавливаем состояние пунктов (наблюдатель draftLd не прилетит,
        // если черновик не менялся).
        refreshActionsEnabled(binding.listMainEditNameInput.text?.toString().orEmpty())
        binding.listMainEditToolbar.menu.findItem(R.id.action_delete)?.isVisible =
            (listsVm.draftLd.value?.id ?: 0) != 0

        toolbar.setOnMenuItemClickListener { menuItem ->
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
                R.id.action_edit_meta -> {
                    itemsAdapter.collapseCountEditing()
                    requireView().findNavController().navigate(
                        EditListFragmentDirections.actionEditListFragmentToEditListMetaFragment(args.listId)
                    )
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
     * CAB массового выбора: счётчик, ✕ (закрыть выбор), действия — править
     * (только при одном выбранном), переложить (только когда есть подсписки),
     * убрать из списка. «Править» и «переложить» прячутся условиями —
     * шапка всё равно перестраивается на каждое изменение счётчика.
     */
    private fun setupSelectionToolbar() {
        val toolbar = binding.listMainEditToolbar
        toolbar.title = getString(R.string.selection_count, selectedKeys.size)
        toolbar.navigationIcon = whiteIcon(R.drawable.baseline_close_24)
        toolbar.setNavigationOnClickListener { clearSelection() }

        toolbar.menu.clear()
        toolbar.inflateMenu(R.menu.menu_edit_list_selection)
        toolbar.menu.findItem(R.id.action_edit_selected)?.isVisible = selectedKeys.size == 1
        toolbar.menu.findItem(R.id.action_move_selected)?.isVisible =
            listsVm.sublistsLd.value.orEmpty().isNotEmpty()

        toolbar.setOnMenuItemClickListener { menuItem ->
            when (menuItem.itemId) {
                R.id.action_edit_selected -> {
                    editSelectedItem()
                    true
                }
                R.id.action_move_selected -> {
                    showMoveDialog()
                    true
                }
                R.id.action_remove_selected -> {
                    removeSelected()
                    true
                }
                else -> false
            }
        }
    }

    // --- Массовый выбор предметов.

    private fun startSelection(key: String) {
        itemsAdapter.collapseCountEditing()
        applySelection(setOf(key))
    }

    private fun toggleSelection(key: String) {
        applySelection(if (key in selectedKeys) selectedKeys - key else selectedKeys + key)
    }

    private fun clearSelection() {
        applySelection(emptySet())
    }

    private fun applySelection(keys: Set<String>) {
        selectedKeys = keys
        itemsAdapter.setSelectedKeys(keys)
        updateToolbar()
    }

    /** CAB → «Править»: ровно один предмет, открывается в инвентаре. */
    private fun editSelectedItem() {
        val row = itemsAdapter.selectedRows(selectedKeys).firstOrNull() ?: return
        val usedItem = when (row) {
            is ListItemsAdapter.EditorRow.OwnItem -> row.usedItem
            is ListItemsAdapter.EditorRow.SublistItem -> row.usedItem
            else -> return
        }
        clearSelection()
        inventoryVm.editingItem = usedItem.item
        requireView().findNavController()
            .navigate(EditListFragmentDirections.actionEditListFragmentToEditItemFragment())
    }

    /** «Переложить в…»: один тап по цели — перенос всех выбранных и закрытие. */
    private fun showMoveDialog() {
        val draft = listsVm.draftLd.value ?: return
        val targets = mutableListOf<Pair<Int?, String>>()
        targets.add(null to draft.name.ifBlank { getString(R.string.edit_list_title) })
        listsVm.sublistsLd.value.orEmpty()
            .forEach { targets.add(it.list.id to it.list.name) }

        AlertDialog.Builder(requireContext())
            .setTitle(R.string.move_item)
            .setItems(targets.map { it.second }.toTypedArray()) { dialog, which ->
                moveSelectedTo(targets[which].first)
                dialog.dismiss()
            }
            .setNegativeButton(R.string.cancel, null)
            .show()
    }

    /**
     * Перенос выбранных в цель (null — сам список). Предметы, уже лежащие
     * в цели, остаются на месте (moveItem для них — no-op). Количество
     * и отметка переходят с предметом.
     */
    private fun moveSelectedTo(toSublistId: Int?) {
        itemsAdapter.selectedRows(selectedKeys).forEach { row ->
            when (row) {
                is ListItemsAdapter.EditorRow.OwnItem ->
                    listsVm.moveItem(null, row.usedItem.item.id, toSublistId)
                is ListItemsAdapter.EditorRow.SublistItem ->
                    listsVm.moveItem(row.sublistId, row.usedItem.item.id, toSublistId)
                else -> Unit
            }
        }
        clearSelection()
    }

    /** «Убрать из списка»: правка черновика (запишется Save), без подтверждения. */
    private fun removeSelected() {
        val ownIds = mutableSetOf<Int>()
        val fromSublists = mutableMapOf<Int, MutableSet<Int>>()
        itemsAdapter.selectedRows(selectedKeys).forEach { row ->
            when (row) {
                is ListItemsAdapter.EditorRow.OwnItem -> ownIds.add(row.usedItem.item.id)
                is ListItemsAdapter.EditorRow.SublistItem ->
                    fromSublists.getOrPut(row.sublistId) { mutableSetOf() }
                        .add(row.usedItem.item.id)
                else -> Unit
            }
        }
        listsVm.removeItems(ownIds, fromSublists)
        clearSelection()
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


    /** Save и «Чеклист» (он тоже сохраняет список) доступны при непустом имени. */
    private fun refreshActionsEnabled(name: String) {
        val enabled = name.isNotBlank()
        // Safe-call: в режиме выбора (CAB) этих пунктов в меню нет.
        binding.listMainEditToolbar.menu.findItem(R.id.action_save)?.isEnabled = enabled
        binding.listMainEditToolbar.menu.findItem(R.id.action_checklist)?.isEnabled = enabled
    }

    private fun setupRecyclerView() {
        itemsAdapter = ListItemsAdapter(this)
        binding.listMainEditItemsRecyclerView.apply {
            layoutManager = LinearLayoutManager(requireContext())
            adapter = itemsAdapter
        }
    }

    private fun setupCountEditingDismiss() {
        // Системный back: закрыть выбор → редактор количества → выйти с экрана.
        requireActivity().onBackPressedDispatcher.addCallback(
            viewLifecycleOwner,
            object : OnBackPressedCallback(true) {
                override fun handleOnBackPressed() {
                    when {
                        selectedKeys.isNotEmpty() -> clearSelection()
                        itemsAdapter.isCountEditing() -> itemsAdapter.collapseCountEditing()
                        else -> {
                            listsVm.resetDraft()
                            requireView().findNavController().popBackStack()
                        }
                    }
                }
            }
        )

        // Клик по пустому месту экрана (вне строки) — закрыть редактор количества.
        binding.root.setOnClickListener {
            itemsAdapter.collapseCountEditing()
        }
    }

    override fun onItemClicked(position: Int) {
        val row = itemsAdapter.rowAt(position) ?: return
        if (row is ListItemsAdapter.EditorRow.SublistHeader) return
        toggleSelection(row.stableKey)
    }

    override fun onItemCountChanged(position: Int, count: Int) {
        listsVm.setDraftItemCount(position, count)
    }

    override fun onItemLongClicked(position: Int) {
        val row = itemsAdapter.rowAt(position) ?: return
        if (row is ListItemsAdapter.EditorRow.SublistHeader) return
        startSelection(row.stableKey)
    }

    override fun onDestroyView() {
        super.onDestroyView()
        _binding = null
    }
}
