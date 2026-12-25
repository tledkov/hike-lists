package io.github.tledkov.hikelists.ui.lists

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.LiveData
import androidx.lifecycle.MutableLiveData
import androidx.lifecycle.asLiveData
import androidx.lifecycle.viewModelScope
import io.github.tledkov.hikelists.R
import io.github.tledkov.hikelists.data.InventoryListRepository
import io.github.tledkov.hikelists.domain.InventoryItem
import io.github.tledkov.hikelists.domain.InventoryList
import io.github.tledkov.hikelists.ui.common.Event
import io.github.tledkov.hikelists.ui.common.ListColorPalette
import kotlinx.coroutines.launch

class ListsViewModel(
    private val app: Application,
    private val inventoryListRepository: InventoryListRepository,
) : AndroidViewModel(app) {

    val listLd: LiveData<List<InventoryList>> = inventoryListRepository.getAllInventoryLists().asLiveData()

    /** Одноразовое событие: создан дубликат → id нового списка (фаза C5). */
    private val _duplicateCreatedLd = MutableLiveData<Event<Int>>()
    val duplicateCreatedLd: LiveData<Event<Int>> = _duplicateCreatedLd

    /**
     * Черновик списка, который сейчас редактируется в EditListFragment.
     * Единственный источник правды: адаптер только отображает его.
     */
    private val _draftLd = MutableLiveData<InventoryList?>(null)
    val draftLd: LiveData<InventoryList?> = _draftLd

    private var draftLoaded = false

    /** listId, для которого сейчас загружен черновик (null — черновик сброшен). */
    private var draftId: Int? = null

    /**
     * Загружает черновик для редактирования. Если черновик уже загружен для этого же
     * списка — ничего не делает: повторный вызов (возврат с экрана выбора, поворот
     * экрана) не должен затирать несохранённые правки состоянием из БД.
     */
    fun loadDraft(listId: Int) {
        if (draftLoaded && draftId == listId) return

        draftId = listId
        draftLoaded = false
        viewModelScope.launch {
            val list = if (listId != -1) inventoryListRepository.getById(listId) else null
            _draftLd.value = list ?: InventoryList(
                id = 0,
                name = "",
                description = "",
                items = emptyList(),
                // Новый список получает случайный цвет из спокойной палитры (4.11)
                color = ListColorPalette.random(),
            )
            draftLoaded = true
        }
    }

    fun setDraftColor(color: Int) {
        val draft = _draftLd.value ?: return
        _draftLd.value = draft.copy(color = color)
    }

    /**
     * Сбрасывает черновик: вызывается при выходе из редактора (отмена/удаление/после
     * сохранения), чтобы следующий вход показал состояние из БД, а не старые правки.
     */
    fun resetDraft() {
        draftId = null
        draftLoaded = false
        _draftLd.value = null
    }

    fun setDraftName(name: String) {
        val draft = _draftLd.value ?: return
        _draftLd.value = draft.copy(name = name)
    }

    fun setDraftItemChecked(position: Int, checked: Boolean) {
        val draft = _draftLd.value ?: return
        val items = draft.items.toMutableList()
        if (position !in items.indices) return
        items[position] = items[position].copy(checked = checked)
        _draftLd.value = draft.copy(items = items)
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
     * Переключает отметки всех предметов черновика: если отмечены все —
     * снимает все, иначе (включая случай "ничего не отмечено") отмечает все.
     */
    fun toggleAllDraftItemsChecked() {
        val draft = _draftLd.value ?: return
        val allChecked = draft.items.isNotEmpty() && draft.items.all { it.checked }
        val target = !allChecked
        _draftLd.value = draft.copy(items = draft.items.map { it.copy(checked = target) })
    }

    /**
     * Применяет выбор из item picker'а (Q1 -> вариант A): состав предметов
     * черновика синхронизируется с отмеченным множеством.
     * Уже присутствующие предметы сохраняют count и checked; новые добавляются
     * с count=1; снятые с выбора — удаляются из черновика.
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

    fun duplicateList(source: InventoryList) {
        viewModelScope.launch {
            // Копия: новый id, имя с суффиксом; все UsedItem (count/checked)
            // переносятся как есть; предметы инвентаря — общие ссылки (не клонируются).
            val copy = source.copy(
                id = 0,
                name = app.getString(R.string.list_copy_name, source.name),
            )
            val newId = inventoryListRepository.upsert(copy)
            _duplicateCreatedLd.value = Event(newId.toInt())
        }
    }

    fun saveDraft(name: String) {
        if (!draftLoaded) return
        val draft = _draftLd.value ?: return

        viewModelScope.launch {
            val savedId = inventoryListRepository.upsert(draft.copy(name = name))
            // Новый список получил id при первой вставке — обновляем черновик,
            // чтобы повторный Save обновил запись, а не создал дубликат.
            _draftLd.value = draft.copy(name = name, id = savedId.toInt())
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

    fun upsertList(inventoryList: InventoryList) {
        viewModelScope.launch {
            inventoryListRepository.upsert(inventoryList)
        }
    }

    fun deleteList(inventoryList: InventoryList) {
        viewModelScope.launch {
            inventoryListRepository.delete(inventoryList)
        }
    }
}
