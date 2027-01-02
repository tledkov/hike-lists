package io.github.tledkov.hikelists.data

import androidx.room.Dao
import androidx.room.Query
import androidx.room.Upsert
import io.github.tledkov.hikelists.data.entity.FoodGroupEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface FoodGroupDao {

    @Upsert
    suspend fun upsert(groupEntity: FoodGroupEntity): Long

    /** Ручной порядок справочника (drag); тай-брейк — id. */
    @Query("SELECT * FROM ${FoodGroupEntity.TABLE_NAME} ORDER BY manualOrder ASC, ${FoodGroupEntity.ID} ASC")
    fun getAllGroups(): Flow<List<FoodGroupEntity>>

    @Query("SELECT * FROM ${FoodGroupEntity.TABLE_NAME} ORDER BY manualOrder ASC, ${FoodGroupEntity.ID} ASC")
    suspend fun getAllSnapshot(): List<FoodGroupEntity>

    @Query("SELECT * FROM ${FoodGroupEntity.TABLE_NAME} WHERE ${FoodGroupEntity.ID} = :id")
    suspend fun getById(id: Int): FoodGroupEntity?

    @Query("DELETE FROM ${FoodGroupEntity.TABLE_NAME} WHERE ${FoodGroupEntity.ID} = :id")
    suspend fun deleteById(id: Int)

    @Query("DELETE FROM ${FoodGroupEntity.TABLE_NAME}")
    suspend fun deleteAll()

    /** Ручная сортировка справочника; перенумерацию плоским индексом делает репозиторий. */
    @Query("UPDATE ${FoodGroupEntity.TABLE_NAME} SET manualOrder = :manualOrder WHERE ${FoodGroupEntity.ID} = :id")
    suspend fun updateManualOrder(id: Int, manualOrder: Int)

    /** Максимальный ручной порядок — новая вставка получает max+1 (последней). */
    @Query("SELECT MAX(manualOrder) FROM ${FoodGroupEntity.TABLE_NAME}")
    suspend fun maxManualOrder(): Int?
}
