package io.github.tledkov.hikelists.data

import androidx.room.Dao
import androidx.room.Query
import androidx.room.Upsert
import io.github.tledkov.hikelists.data.entity.ItemsListEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface ItemListsDao {

    @Upsert
    suspend fun upsert(itemsList: ItemsListEntity): Long

    /** Свежесохранённые сверху; при равном времени (0 у старых списков) — по id. */
    @Query("SELECT * FROM ${ItemsListEntity.TABLE_NAME} ORDER BY savedAt DESC, ${ItemsListEntity.ID} ASC")
    fun getAllItemsLists(): Flow<List<ItemsListEntity>>

    @Query("DELETE FROM ${ItemsListEntity.TABLE_NAME} WHERE ${ItemsListEntity.ID} = :id")
    suspend fun deleteById(id: Int)

    /** Каскадное удаление поддерева (фаза 9): имена узлов вычисляет репозиторий. */
    @Query("DELETE FROM ${ItemsListEntity.TABLE_NAME} WHERE ${ItemsListEntity.ID} IN (:ids)")
    suspend fun deleteByIds(ids: List<Int>)

    @Query("SELECT COUNT(*) FROM ${ItemsListEntity.TABLE_NAME}")
    suspend fun count(): Int

    @Query("SELECT * FROM ${ItemsListEntity.TABLE_NAME}")
    suspend fun getAllSnapshot(): List<ItemsListEntity>

    @Query("DELETE FROM ${ItemsListEntity.TABLE_NAME}")
    suspend fun deleteAll()

    /** Перенос списка в иерархии; пути поддерева вычисляет InventoryListRepositoryImpl/ListTree. */
    @Query("UPDATE ${ItemsListEntity.TABLE_NAME} SET path = :path WHERE ${ItemsListEntity.ID} = :id")
    suspend fun updatePath(id: Int, path: String)

    /** Ручная сортировка списков; значения вычисляет ListTree. */
    @Query("UPDATE ${ItemsListEntity.TABLE_NAME} SET manualOrder = :manualOrder WHERE ${ItemsListEntity.ID} = :id")
    suspend fun updateManualOrder(id: Int, manualOrder: Int)

    /** Максимальный ручной порядок — новая вставка получает max+1 (последним). */
    @Query("SELECT MAX(manualOrder) FROM ${ItemsListEntity.TABLE_NAME}")
    suspend fun maxManualOrder(): Int?
}