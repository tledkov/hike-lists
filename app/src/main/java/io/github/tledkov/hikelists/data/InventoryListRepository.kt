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

    /** Свайп вправо: сделать список подсписком parentId (path поддерева переписывается). */
    suspend fun moveUnder(id: Int, parentId: Int)

    /** Свайп влево: поднять список на уровень родителя; корень — no-op. */
    suspend fun promote(id: Int)

    /** Глубокий дубликат со всеми подсписками; id копии корня или -1. */
    suspend fun duplicateDeep(sourceId: Int, rootName: String): Long

    /** Сохранение дерева редактора: список + предметы изменённых подсписков, транзакция.
     *  @return id списка (новая вставка получает его при первом Save). */
    suspend fun saveTree(
        draft: InventoryList,
        sublistItems: List<Pair<Int, List<InventoryList.UsedItem>>>,
    ): Long
}
