package io.github.tledkov.hikelists.data

import io.github.tledkov.hikelists.domain.InventoryItem
import kotlinx.coroutines.flow.Flow

interface InventoryItemRepository {

    suspend fun upsert(item: InventoryItem)

    suspend fun getById(id: Int): InventoryItem?

    suspend fun delete(id: Int)

    /**
     * Массовое удаление (мультиселект): предметы и их связи со списками
     * удаляются одной транзакцией — иначе в relation_item_to_items_list
     * остаются «сироты», ломающие restore бэкапа.
     */
    suspend fun deleteItems(ids: List<Int>)

    /** Массовая перекатегоризация (мультиселект); categoryId = null — «без категории». */
    suspend fun recategorizeItems(ids: List<Int>, categoryId: Int?)

    /** Отвязывает предметы от категории (Q4: предметы остаются «без категории»). */
    suspend fun clearCategory(categoryId: Int)

    fun getAllItems(): Flow<List<InventoryItem>>
}
