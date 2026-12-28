package io.github.tledkov.hikelists.ui.checklist

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.LiveData
import androidx.lifecycle.asLiveData
import androidx.lifecycle.viewModelScope
import io.github.tledkov.hikelists.data.InventoryListRepository
import io.github.tledkov.hikelists.domain.ListNode
import io.github.tledkov.hikelists.domain.ListTree
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch

/**
 * Чеклист багажа: корневой список + все его подсписки (Q4 → a — «весь багаж»).
 * Работает напрямую с базой: дерево читается реактивно, каждая отметка
 * пишется сразу — Save на этом экране нет.
 */
class ChecklistViewModel(
    app: Application,
    private val inventoryListRepository: InventoryListRepository,
    private val listId: Int,
) : AndroidViewModel(app) {

    /** Дерево багажа в DFS-порядке (корень первый); null — список не найден. */
    val treeLd: LiveData<List<ListNode>?> = inventoryListRepository.getAllInventoryLists()
        .map { ListTree.subtreeOf(it, listId) }
        .asLiveData()

    /** Отметка предмета: [ownerListId] — список, в котором предмет лежит. */
    fun setItemChecked(ownerListId: Int, itemId: Int, checked: Boolean) {
        viewModelScope.launch {
            inventoryListRepository.setItemChecked(ownerListId, itemId, checked)
        }
    }

    /**
     * Переключает отметки всех предметов всего багажа: если отмечены все —
     * снимает все, иначе (включая случай «ничего не отмечено») отмечает все.
     */
    fun toggleAllChecked() {
        viewModelScope.launch {
            val tree = treeLd.value.orEmpty()
            val allItems = tree.flatMap { it.list.items }
            val target = !(allItems.isNotEmpty() && allItems.all { it.checked })
            tree.forEach { node ->
                if (node.list.items.isNotEmpty()) {
                    inventoryListRepository.setAllChecked(node.list.id, target)
                }
            }
        }
    }
}
