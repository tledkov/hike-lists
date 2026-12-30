package io.github.tledkov.hikelists.data

import io.github.tledkov.hikelists.domain.InventoryList
import kotlinx.coroutines.flow.Flow

interface InventoryListRepository {

    suspend fun upsert(inventoryList: InventoryList): Long

    suspend fun delete(inventoryList: InventoryList)

    suspend fun deleteById(id: Int)

    suspend fun getById(id: Int): InventoryList?

    fun getAllInventoryLists() : Flow<List<InventoryList>>

    /** Один список реактивно — для чеклиста: отметки пишутся в базу сразу. */
    fun observeById(id: Int): Flow<InventoryList?>

    suspend fun setItemChecked(listId: Int, itemId: Int, checked: Boolean)

    suspend fun setAllChecked(listId: Int, checked: Boolean)

    /**
     * Применяет порядок/иерархию списков: новые пути (id → path) и ручные
     * порядки (id → manualOrder) одной транзакцией. Планы считает ListTree
     * (dragPlan — перетаскивание, movePlan — «Переместить список»).
     */
    suspend fun applyTreeOrder(paths: Map<Int, String>, manualOrders: Map<Int, Int>)

    /** Глубокий дубликат со всеми подсписками; id копии корня или -1. */
    suspend fun duplicateDeep(sourceId: Int, rootName: String): Long

    /** Сохранение дерева редактора: список + предметы изменённых подсписков, транзакция.
     *  @return id списка (новая вставка получает его при первом Save). */
    suspend fun saveTree(
        draft: InventoryList,
        sublistItems: List<Pair<Int, List<InventoryList.UsedItem>>>,
    ): Long
}
