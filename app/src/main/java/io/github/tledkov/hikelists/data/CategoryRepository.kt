package io.github.tledkov.hikelists.data

import io.github.tledkov.hikelists.domain.Category
import io.github.tledkov.hikelists.domain.InventoryItem
import kotlinx.coroutines.flow.Flow

interface CategoryRepository {
    suspend fun insert(category: Category): Long

    suspend fun upsert(category: Category): Long

    suspend fun delete(category: Category)

    suspend fun deleteById(id: Int)

    fun getAllCategories() : Flow<List<Category>>

    suspend fun getById(id: Int): Category?

    /** Ручной порядок справочника после drag: id в новом порядке, перенумерация — в impl. */
    suspend fun reorder(ids: List<Int>)
}