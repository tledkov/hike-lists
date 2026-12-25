package io.github.tledkov.hikelists.data

import io.github.tledkov.hikelists.domain.InventoryList
import kotlinx.coroutines.flow.Flow

interface InventoryListRepository {

    suspend fun upsert(inventoryList: InventoryList): Long

    suspend fun delete(inventoryList: InventoryList)

    suspend fun deleteById(id: Int)

    suspend fun getById(id: Int): InventoryList?

    fun getAllInventoryLists() : Flow<List<InventoryList>>
}
