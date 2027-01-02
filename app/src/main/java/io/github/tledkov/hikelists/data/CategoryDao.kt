package io.github.tledkov.hikelists.data

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.Query
import androidx.room.Upsert
import io.github.tledkov.hikelists.data.entity.CategoryEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface CategoryDao {

    @Insert
    suspend fun insert(categoryEntity: CategoryEntity): Long

    @Upsert
    suspend fun upsert(categoryEntity: CategoryEntity): Long

    /** Ручной порядок справочника (drag); тай-брейк — id. */
    @Query("SELECT * FROM ${CategoryEntity.TABLE_NAME} ORDER BY manualOrder ASC, ${CategoryEntity.ID} ASC")
    fun getAllCategories(): Flow<List<CategoryEntity>>

    @Query("SELECT * FROM ${CategoryEntity.TABLE_NAME} WHERE ${CategoryEntity.ID} = :id")
    suspend fun getById(id: Int): CategoryEntity?

    @Query("SELECT COUNT(*) FROM ${CategoryEntity.TABLE_NAME}")
    suspend fun count(): Int

    @Query("SELECT * FROM ${CategoryEntity.TABLE_NAME} ORDER BY manualOrder ASC, ${CategoryEntity.ID} ASC")
    suspend fun getAllSnapshot(): List<CategoryEntity>

    @Query("DELETE FROM ${CategoryEntity.TABLE_NAME}")
    suspend fun deleteAll()

    @Query("DELETE FROM ${CategoryEntity.TABLE_NAME} WHERE ${CategoryEntity.ID} = :id")
    suspend fun deleteById(id: Int)

    /** Ручная сортировка справочника; перенумерацию плоским индексом делает репозиторий. */
    @Query("UPDATE ${CategoryEntity.TABLE_NAME} SET manualOrder = :manualOrder WHERE ${CategoryEntity.ID} = :id")
    suspend fun updateManualOrder(id: Int, manualOrder: Int)

    /** Максимальный ручной порядок — новая вставка получает max+1 (последней). */
    @Query("SELECT MAX(manualOrder) FROM ${CategoryEntity.TABLE_NAME}")
    suspend fun maxManualOrder(): Int?
}