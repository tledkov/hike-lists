package io.github.tledkov.hikelists.data

import io.github.tledkov.hikelists.domain.InventoryItem
import kotlinx.coroutines.flow.Flow

interface InventoryItemRepository {

    suspend fun upsert(item: InventoryItem)

    suspend fun getById(id: Int): InventoryItem?

    suspend fun delete(id: Int)

    /** Отвязывает предметы от категории (Q4: предметы остаются «без категории»). */
    suspend fun clearCategory(categoryId: Int)

    fun getAllItems(): Flow<List<InventoryItem>>
}
