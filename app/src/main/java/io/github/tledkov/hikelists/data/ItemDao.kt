package io.github.tledkov.hikelists.data

import androidx.room.Dao
import androidx.room.Query
import androidx.room.Upsert
import io.github.tledkov.hikelists.data.entity.ItemEntity
import io.github.tledkov.hikelists.data.entity.ItemEntity.Companion.TABLE_NAME
import io.github.tledkov.hikelists.data.entity.RelationItemToItemsListEntity.Companion.TABLE_NAME as RELATION_TABLE
import kotlinx.coroutines.flow.Flow

@Dao
interface ItemDao {

    @Upsert
    suspend fun upsert(itemEntity: ItemEntity): Long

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

    /** Позиция списка по точному имени («Раскладка: …» в мосте с food-планами). */
    @Query(
        "SELECT item.* FROM $TABLE_NAME AS item " +
            "JOIN $RELATION_TABLE ON item.${ItemEntity.ID} = $RELATION_TABLE.itemId " +
            "WHERE $RELATION_TABLE.listId = :listId AND item.name = :name " +
            "LIMIT 1"
    )
    suspend fun findItemInListByName(listId: Int, name: String): ItemEntity?
}