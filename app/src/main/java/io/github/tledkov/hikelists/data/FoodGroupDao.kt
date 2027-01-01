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

    @Query("SELECT * FROM ${FoodGroupEntity.TABLE_NAME} ORDER BY ${FoodGroupEntity.ID} ASC")
    fun getAllGroups(): Flow<List<FoodGroupEntity>>

    @Query("SELECT * FROM ${FoodGroupEntity.TABLE_NAME}")
    suspend fun getAllSnapshot(): List<FoodGroupEntity>

    @Query("SELECT * FROM ${FoodGroupEntity.TABLE_NAME} WHERE ${FoodGroupEntity.ID} = :id")
    suspend fun getById(id: Int): FoodGroupEntity?

    @Query("DELETE FROM ${FoodGroupEntity.TABLE_NAME} WHERE ${FoodGroupEntity.ID} = :id")
    suspend fun deleteById(id: Int)

    @Query("DELETE FROM ${FoodGroupEntity.TABLE_NAME}")
    suspend fun deleteAll()
}
