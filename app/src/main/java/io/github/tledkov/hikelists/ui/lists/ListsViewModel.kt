package io.github.tledkov.hikelists.ui.lists

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.LiveData
import androidx.lifecycle.MediatorLiveData
import androidx.lifecycle.MutableLiveData
import androidx.lifecycle.asLiveData
import androidx.lifecycle.viewModelScope
import io.github.tledkov.hikelists.R
import io.github.tledkov.hikelists.data.InventoryItemRepository
import io.github.tledkov.hikelists.data.InventoryListRepository
import io.github.tledkov.hikelists.data.SettingsRepository
import io.github.tledkov.hikelists.domain.InventoryItem
import io.github.tledkov.hikelists.domain.InventoryList
import io.github.tledkov.hikelists.domain.ListNode
import io.github.tledkov.hikelists.domain.ListSort
import io.github.tledkov.hikelists.domain.ListTree
import io.github.tledkov.hikelists.domain.TreeOrderPlan
import io.github.tledkov.hikelists.ui.common.Event
import io.github.tledkov.hikelists.ui.common.ListColorPalette
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

class ListsViewModel(
    private val app: Application,
    private val inventoryListRepository: InventoryListRepository,
    private val inventoryItemRepository: InventoryItemRepository,
) : AndroidViewModel(app) {

    val listLd: LiveData<List<InventoryList>> = inventoryListRepository.getAllInventoryLists().asLiveData()

    /** Режим сортировки вкладки «Списки» (сохраняется в настройках). */
    private val _sortLd = MutableLiveData(SettingsRepository.listsSort)
    val sortLd: LiveData<ListSort> = _sortLd

    fun currentSortMode(): ListSort = _sortLd.value ?: ListSort.SAVED_AT_DESC

    fun setSortMode(mode: ListSort) {
        if (_sortLd.value == mode) return
        SettingsRepository.listsSort = mode
        _sortLd.value = mode
    }

    /** Строки вкладки «Списки»: дерево в DFS-порядке, глубина — в узлах. */
    private val _treeRowsLd = MediatorLiveData<List<ListNode>>(emptyList())
    val treeRowsLd: LiveData<List<ListNode>> = _treeRowsLd

    init {
        _treeRowsLd.addSource(listLd) { rebuildTreeRows() }
        _treeRowsLd.addSource(_sortLd) { rebuildTreeRows() }
    }

    private fun rebuildTreeRows() {
        val lists = listLd.value.orEmpty()
        _treeRowsLd.value = ListTree.flatten(ListTree.of(lists, currentSortMode()))
    }

    /** Одноразовое событие: создан дубликат → id копии (открывается для правки). */
    private val _duplicateCreatedLd = MutableLiveData<Event<Int>>()
    val duplicateCreatedLd: LiveData<Event<Int>> = _duplicateCreatedLd

    /**
     * Черновик списка, который сейчас редактируется в EditListFragment.
     * Единственный источник правды: адаптер только отображает его.
     */
    private val _draftLd = MutableLiveData<InventoryList?>(null)
    val draftLd: LiveData<InventoryList?> = _draftLd

    /**
     * Черновики подсписков редактора (прямые дети): мини-черновики состава.
     * Правки материализуются тем же Save, что и сам список (saveTree).
     */
    private val _sublistsLd = MutableLiveData<List<SublistDraft>>(emptyList())
    val sublistsLd: LiveData<List<SublistDraft>> = _sublistsLd

    data class SublistDraft(val list: InventoryList, val dirty: Boolean)

    /**
     * Дерево редактора для строки «Итого», статистики и Share: сам список и
     * подсписки — из черновиков, глубокие потомки — из БД; DFS-порядок.
     * Корень — первый узел.
     */
    private val _editorTreeLd = MediatorLiveData<List<ListNode>?>(null)
    val editorTreeLd: LiveData<List<ListNode>?> = _editorTreeLd

    private var draftLoaded = false

    /** listId, для которого сейчас загружен черновик (null — черновик сброшен). */
    private var draftId: Int? = null

    init {
        _editorTreeLd.addSource(_draftLd) { rebuildEditorTree() }
        _editorTreeLd.addSource(_sublistsLd) { rebuildEditorTree() }
        _editorTreeLd.addSource(listLd) { rebuildEditorTree() }
    }

    /**
     * Загружает черновик для редактирования. Если черновик уже загружен для этого же
     * списка — ничего не делает: повторный вызов (возврат с экрана выбора, поворот
     * экрана) не должен затирать несохранённые правки состоянием из БД.
     */
    fun loadDraft(listId: Int) {
        if (draftLoaded && draftId == listId) return
        loadDraftFromDb(listId)
    }

    /**
     * Перечитывает черновик из БД, даже если он уже загружен: вызывается при выходе
     * из чеклиста — отметки менялись прямо в базе, и черновик с устаревшими
     * `checked` при следующем Save перезаписал бы их.
     */
    fun reloadDraft(listId: Int) {
        loadDraftFromDb(listId)
    }

    private fun loadDraftFromDb(listId: Int) {
        draftId = listId
        draftLoaded = false
        viewModelScope.launch {
            val all = inventoryListRepository.getAllInventoryLists().first()
            val list = all.firstOrNull { it.id == listId }
            _draftLd.value = list ?: InventoryList(
                id = 0,
                name = "",
                description = "",
                items = emptyList(),
                // Новый список получает случайный цвет из спокойной палитры (4.11)
                color = ListColorPalette.random(),
            )
            _sublistsLd.value = sublistsOf(list, all)
            draftLoaded = true
        }
    }

    /** Прямые дети списка в порядке отображения (savedAt по убыванию, затем id). */
    private fun sublistsOf(list: InventoryList?, all: List<InventoryList>): List<SublistDraft> {
        if (list == null) return emptyList()
        val chain = ListTree.chainOf(list)
        return all
            .filter { it.path == chain }
            .sortedWith(compareByDescending<InventoryList> { it.savedAt }.thenBy { it.id })
            .map { SublistDraft(it, dirty = false) }
    }

    private fun rebuildEditorTree() {
        val draft = _draftLd.value ?: run { _editorTreeLd.value = null; return }
        if (draft.id == 0) {
            _editorTreeLd.value = listOf(ListNode(draft, 0, emptyList()))
            return
        }
        val overlay = buildMap {
            put(draft.id, draft)
            _sublistsLd.value.orEmpty().forEach { put(it.list.id, it.list) }
        }
        val chain = ListTree.chainOf(draft)
        // БД даёт глубокие потомки; поверх — черновики самого списка и его детей.
        val dbLists = listLd.value.orEmpty()
            .filter { it.id == draft.id || it.path == chain || it.path.startsWith("$chain/") }
        val merged = (dbLists.map { overlay[it.id] ?: it })
            .ifEmpty { listOf(draft) }
        _editorTreeLd.value = ListTree.flatten(ListTree.of(merged))
    }

    fun setDraftColor(color: Int) {
        val draft = _draftLd.value ?: return
        _draftLd.value = draft.copy(color = color)
    }

    /** Целевой вес списка (лимит багажа); null — снять. */
    fun setDraftTargetWeight(targetGr: Int?) {
        val draft = _draftLd.value ?: return
        _draftLd.value = draft.copy(targetGr = targetGr)
    }

    /** Описание списка (заметки о списке). */
    fun setDraftDescription(description: String) {
        val draft = _draftLd.value ?: return
        _draftLd.value = draft.copy(description = description)
    }

    /**
     * Сбрасывает черновик: вызывается при выходе из редактора (отмена/удаление/после
     * сохранения), чтобы следующий вход показал состояние из БД, а не старые правки.
     */
    fun resetDraft() {
        draftId = null
        draftLoaded = false
        _draftLd.value = null
        _sublistsLd.value = emptyList()
    }

    fun setDraftName(name: String) {
        val draft = _draftLd.value ?: return
        _draftLd.value = draft.copy(name = name)
    }

    fun removeDraftItemAt(position: Int) {
        val draft = _draftLd.value ?: return
        val items = draft.items.toMutableList()
        if (position !in items.indices) return
        items.removeAt(position)
        _draftLd.value = draft.copy(items = items)
    }

    fun setDraftItemCount(position: Int, count: Int) {
        val draft = _draftLd.value ?: return
        val items = draft.items.toMutableList()
        if (position !in items.indices) return
        items[position] = items[position].copy(count = maxOf(1, count))
        _draftLd.value = draft.copy(items = items)
    }

    /**
     * Применяет выбор пикера: состав списка становится ровно выбранным.
     * Оставшиеся отмеченными предметы сохраняют количество и отметку,
     * новые добавляются с количеством 1.
     */
    fun applyItemSelection(selectedItems: List<InventoryItem>) {
        if (!draftLoaded) return
        val draft = _draftLd.value ?: return

        val selectedIds = selectedItems.map { it.id }.toSet()
        val keptItems = draft.items.filter { it.item.id in selectedIds }
        val keptIds = keptItems.map { it.item.id }.toSet()
        val addedItems = selectedItems
            .filter { it.id !in keptIds }
            .map { InventoryList.UsedItem(item = it, count = 1, checked = false) }

        _draftLd.value = draft.copy(items = keptItems + addedItems)
    }

    // --- Перенос предметов между редактируемым списком и его подсписками.
    //     Идёт через черновики: Save пишет и список, и «грязные» подсписки.

    /**
     * Перенос предмета: [fromSublistId]/[toSublistId] == null — сам редактируемый
     * список. Количество и отметка переходят с предметом.
     */
    fun moveItem(fromSublistId: Int?, itemId: Int, toSublistId: Int?) {
        if (fromSublistId == toSublistId) return
        val subs = _sublistsLd.value.orEmpty().toMutableList()

        fun itemsOf(sublistId: Int?) = when (sublistId) {
            null -> _draftLd.value?.items
            else -> subs.firstOrNull { it.list.id == sublistId }?.list?.items
        }
        val usedItem = itemsOf(fromSublistId)?.firstOrNull { it.item.id == itemId } ?: return

        fun without(source: Int?, items: List<InventoryList.UsedItem>) = when (source) {
            null -> _draftLd.value = _draftLd.value!!.copy(
                items = items.filterNot { it.item.id == itemId }
            )
            else -> {
                val i = subs.indexOfFirst { it.list.id == source }
                subs[i] = subs[i].copy(
                    list = subs[i].list.copy(items = items.filterNot { it.item.id == itemId }),
                    dirty = true,
                )
            }
        }
        without(fromSublistId, itemsOf(fromSublistId)!!)

        if (toSublistId == null) {
            _draftLd.value = _draftLd.value!!.copy(items = _draftLd.value!!.items + usedItem)
        } else {
            val i = subs.indexOfFirst { it.list.id == toSublistId }
            subs[i] = subs[i].copy(
                list = subs[i].list.copy(items = subs[i].list.items + usedItem),
                dirty = true,
            )
        }
        _sublistsLd.value = subs
    }

    /** Удаление предмета из подсписка (контекстное меню редактора). */
    fun removeSublistItem(sublistId: Int, itemId: Int) {
        val subs = _sublistsLd.value.orEmpty().toMutableList()
        val i = subs.indexOfFirst { it.list.id == sublistId }
        if (i < 0) return
        subs[i] = subs[i].copy(
            list = subs[i].list.copy(items = subs[i].list.items.filterNot { it.item.id == itemId }),
            dirty = true,
        )
        _sublistsLd.value = subs
    }

    /**
     * Массовое удаление (CAB редактора): свои предметы по id + предметы
     * подсписков картой sublistId → itemIds. Идём по id, а не по позициям —
     * позиции после каждого удаления сместились бы. Одно обновление на каждый
     * черновик, подсписки становятся «грязными» (их запишет Save).
     */
    fun removeItems(ownIds: Set<Int>, fromSublists: Map<Int, Set<Int>>) {
        if (ownIds.isNotEmpty()) {
            _draftLd.value?.let { draft ->
                _draftLd.value = draft.copy(
                    items = draft.items.filterNot { it.item.id in ownIds }
                )
            }
        }
        if (fromSublists.isEmpty()) return
        _sublistsLd.value = _sublistsLd.value.orEmpty().map { sub ->
            val removeIds = fromSublists[sub.list.id] ?: return@map sub
            sub.copy(
                list = sub.list.copy(items = sub.list.items.filterNot { it.item.id in removeIds }),
                dirty = true,
            )
        }
    }

    // --- Сохранение / перенос списков / дубликат

    /**
     * Сохраняет дерево редактора (кнопка Save и неявный Save при открытии
     * чеклиста): сам список + состав «грязных» подсписков, одной транзакцией.
     * Новый список получает id при первой вставке — обновляем черновик, чтобы
     * повторный Save обновил запись, а не создал дубликат. [onSaved] получает
     * id сохранённого списка.
     */
    fun saveDraft(name: String, onSaved: (Int) -> Unit = {}) {
        if (!draftLoaded) return
        val draft = _draftLd.value ?: return
        val dirtySublists = _sublistsLd.value.orEmpty().filter { it.dirty }

        viewModelScope.launch {
            val savedId = inventoryListRepository.saveTree(
                draft.copy(name = name),
                dirtySublists.map { it.list.id to it.list.items },
            )
            _draftLd.value = draft.copy(name = name, id = savedId.toInt())
            _sublistsLd.value = _sublistsLd.value.orEmpty().map { it.copy(dirty = false) }
            onSaved(savedId.toInt())
        }
    }

    fun deleteDraft() {
        if (!draftLoaded) return
        val draft = _draftLd.value ?: return
        if (draft.id == 0) return

        viewModelScope.launch {
            inventoryListRepository.deleteById(draft.id)
        }
    }

    /**
     * Удаление списка из контекстного меню карточки. Каскад — всё поддерево
     * вместе с подсписками и связями — делает репозиторий (deleteById).
     */
    fun deleteList(id: Int) {
        viewModelScope.launch {
            inventoryListRepository.deleteById(id)
        }
    }

    /**
     * Отпускание перетащенной карточки (все режимы сортировки): [rows] — текущие
     * плоские строки из адаптера (блок уже на месте), [span] — размер блока
     * (строка + потомки), [visualDepth] — глубина, на которую пользователь
     * положил карточку. План считает ListTree.dragPlan (режим-агностичен).
     *
     * Ручная сортировка: применяются пути и ручной порядок. Автрежимы
     * (имя/вес/дата): только пути — drag меняет лишь родителя, иначе
     * перетаскивание «по имени» затёрло бы собранный вручную плоский порядок;
     * карточка доанимируется DiffUtil-ом в свою сортированную позицию нового
     * поддерева. Пустой paths (родитель не сменился, например случайный
     * вертикальный сдвиг) — no-op: БД не пишется, строки пересобираются из
     * тех же данных и DiffUtil молча возвращает карточку на место.
     */
    fun applyDrag(rows: List<ListNode>, draggedId: Int, span: Int, visualDepth: Int) {
        val plan =
            ListTree.dragPlan(rows, draggedId, span, visualDepth, listLd.value.orEmpty()) ?: return
        when {
            currentSortMode() == ListSort.MANUAL -> applyPlan(plan)
            plan.paths.isNotEmpty() -> applyPlan(TreeOrderPlan(paths = plan.paths))
            else -> rebuildTreeRows()
        }
    }

    /** «Переместить список» из контекстного меню: под parentId (null — верхний уровень). */
    fun moveListTo(id: Int, parentId: Int?) {
        val rows = treeRowsLd.value.orEmpty()
        val plan = ListTree.movePlan(rows, id, parentId, listLd.value.orEmpty()) ?: return
        applyPlan(plan)
    }

    private fun applyPlan(plan: TreeOrderPlan) {
        viewModelScope.launch {
            inventoryListRepository.applyTreeOrder(plan.paths, plan.manualOrders)
        }
    }

    /**
     * Глубокий дубликат (Q3 → a): копия со всеми подсписками — структура,
     * предметы, количества, отметки, целевые веса; имя с суффиксом «(копия)».
     */
    fun duplicateList(source: InventoryList) {
        viewModelScope.launch {
            val copyName = app.getString(R.string.list_copy_name, source.name)
            val newId = inventoryListRepository.duplicateDeep(source.id, copyName)
            if (newId > 0) {
                _duplicateCreatedLd.value = Event(newId.toInt())
            }
        }
    }

    /**
     * Обновляет снимки предметов в черновиках после правки предмета в инвентаре
     * (из редактора списка): количество и отметки не трогаются.
     */
    fun refreshItemSnapshots() {
        if (!draftLoaded) return
        viewModelScope.launch {
            val fresh = inventoryItemRepository.getAllItems().first().associateBy { it.id }
            _draftLd.value?.let { draft ->
                _draftLd.value = draft.copy(
                    items = draft.items.map { it.copy(item = fresh[it.item.id] ?: it.item) }
                )
            }
            _sublistsLd.value = _sublistsLd.value.orEmpty().map { sub ->
                sub.copy(
                    list = sub.list.copy(
                        items = sub.list.items.map { it.copy(item = fresh[it.item.id] ?: it.item) }
                    )
                )
            }
        }
    }
}
