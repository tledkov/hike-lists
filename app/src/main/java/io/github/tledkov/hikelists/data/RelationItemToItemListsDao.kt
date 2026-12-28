package io.github.tledkov.hikelists.data

import androidx.room.Dao
import androidx.room.Query
import androidx.room.Upsert
import io.github.tledkov.hikelists.data.entity.RelationItemToItemsListEntity
import io.github.tledkov.hikelists.data.entity.RelationItemToItemsListEntity.Companion.TABLE_NAME
import kotlinx.coroutines.flow.Flow

@Dao
interface RelationItemToItemListsDao {

    @Upsert
    suspend fun upsert(relationItemToItemsListEntity: RelationItemToItemsListEntity): Long

    @Query("SELECT * FROM $TABLE_NAME")
    fun getAllItemsLists(): Flow<List<RelationItemToItemsListEntity>>

    @Query("DELETE FROM $TABLE_NAME WHERE id = :id")
    suspend fun deleteById(id: Int)

    @Query("DELETE FROM $TABLE_NAME WHERE listId = :listId")
    suspend fun deleteByListId(listId: Int)

    /** Каскадное удаление поддерева списков (фаза 9): связи всех списков разом. */
    @Query("DELETE FROM $TABLE_NAME WHERE listId IN (:listIds)")
    suspend fun deleteByListIds(listIds: List<Int>)

    @Query("DELETE FROM $TABLE_NAME WHERE itemId = :itemId")
    suspend fun deleteByItemId(itemId: Int)

    /** Массовое удаление предметов (мультиселект): чистим связи, чтобы не росло «сирот». */
    @Query("DELETE FROM $TABLE_NAME WHERE itemId IN (:itemIds)")
    suspend fun deleteByItemIds(itemIds: List<Int>)

    /** Точечная отметка предмета в списке (чеклист) — без перезаписи всех связей списка. */
    @Query("UPDATE $TABLE_NAME SET checked = :checked WHERE listId = :listId AND itemId = :itemId")
    suspend fun setChecked(listId: Int, itemId: Int, checked: Boolean)

    /** Отметка всех предметов списка: снять все / отметить все. */
    @Query("UPDATE $TABLE_NAME SET checked = :checked WHERE listId = :listId")
    suspend fun setAllChecked(listId: Int, checked: Boolean)

    @Query("SELECT * FROM $TABLE_NAME")
    suspend fun getAllSnapshot(): List<RelationItemToItemsListEntity>

    @Query("DELETE FROM $TABLE_NAME")
    suspend fun deleteAll()
}