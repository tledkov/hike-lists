package io.github.tledkov.hikelists.ui.lists

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.LiveData
import androidx.lifecycle.MutableLiveData
import androidx.lifecycle.ViewModel
import androidx.lifecycle.asLiveData
import androidx.lifecycle.viewModelScope
import io.github.tledkov.hikelists.data.InventoryListRepository
import io.github.tledkov.hikelists.domain.InventoryList
import kotlinx.coroutines.launch

class ListsViewModel(
    private val app: Application,
    private val inventoryListRepository: InventoryListRepository,
) : AndroidViewModel(app) {

    val listLd: LiveData<List<InventoryList>> = inventoryListRepository.getAllInventoryLists().asLiveData()

    /**
     * Черновик списка, который сейчас редактируется в EditListFragment.
     * Единственный источник правды: адаптер только отображает его.
     */
    private val _draftLd = MutableLiveData<InventoryList?>(null)
    val draftLd: LiveData<InventoryList?> = _draftLd

    private var draftLoaded = false

    fun loadDraft(listId: Int) {
        draftLoaded = false
        viewModelScope.launch {
            val list = if (listId != -1) inventoryListRepository.getById(listId) else null
            _draftLd.value = list ?: InventoryList(
                id = 0,
                name = "",
                description = "",
                items = emptyList(),
                color = DEFAULT_LIST_COLOR,
            )
            draftLoaded = true
        }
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

    fun saveDraft(name: String) {
        if (!draftLoaded) return
        val draft = _draftLd.value ?: return

        viewModelScope.launch {
            inventoryListRepository.upsert(draft.copy(name = name))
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

    companion object {
        /** 0xFF888888 == android.graphics.Color.GRAY */
        const val DEFAULT_LIST_COLOR: Int = 0xFF888888.toInt()
    }
}
