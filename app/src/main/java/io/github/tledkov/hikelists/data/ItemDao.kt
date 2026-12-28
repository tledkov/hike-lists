package io.github.tledkov.hikelists.data

import androidx.room.Dao
import androidx.room.Query
import androidx.room.Upsert
import io.github.tledkov.hikelists.data.entity.ItemEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface ItemDao {

    @Upsert
    suspend fun upsert(itemEntity: ItemEntity)

    @Query("SELECT * FROM ${ItemEntity.TABLE_NAME} WHERE ${ItemEntity.ID} = :id")
    suspend fun getById(id: Int): ItemEntity?

    @Query("SELECT COUNT(*) FROM ${ItemEntity.TABLE_NAME}")
    suspend fun count(): Int

    @Query("DELETE FROM ${ItemEntity.TABLE_NAME} WHERE ${ItemEntity.ID} = :id")
    suspend fun deleteById(id: Int)

    /** Массовое удаление (мультиселект); связи чистит репозиторий той же транзакцией. */
    @Query("DELETE FROM ${ItemEntity.TABLE_NAME} WHERE ${ItemEntity.ID} IN (:ids)")
    suspend fun deleteByIds(ids: List<Int>)

    @Query("SELECT * FROM ${ItemEntity.TABLE_NAME}")
    fun getAllItems(): Flow<List<ItemEntity>>

    @Query("SELECT * FROM ${ItemEntity.TABLE_NAME}")
    suspend fun getAllSnapshot(): List<ItemEntity>

    @Query("UPDATE ${ItemEntity.TABLE_NAME} SET categoryId = NULL WHERE categoryId = :categoryId")
    suspend fun detachCategory(categoryId: Int)

    /** Массовая перекатегоризация (мультиселект); null — «без категории». */
    @Query("UPDATE ${ItemEntity.TABLE_NAME} SET categoryId = :categoryId WHERE ${ItemEntity.ID} IN (:ids)")
    suspend fun updateCategoryIds(ids: List<Int>, categoryId: Int?)

    @Query("DELETE FROM ${ItemEntity.TABLE_NAME}")
    suspend fun deleteAll()

    @Query("SELECT * FROM ${ItemEntity.TABLE_NAME} as i WHERE i.categoryId = :categoryId")
    fun getItems(categoryId: Int): Flow<List<ItemEntity>>

    @Query("SELECT * FROM ${ItemEntity.TABLE_NAME} as i WHERE i.categoryId IS NULL")
    fun getItemsWithoutCategory(): Flow<List<ItemEntity>>
}