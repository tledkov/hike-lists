package io.github.tledkov.hikelists.data

import androidx.room.Dao
import androidx.room.Query
import androidx.room.Upsert
import io.github.tledkov.hikelists.data.entity.FoodPlanEntity
import io.github.tledkov.hikelists.data.entity.FoodPlanEntity.Companion.TABLE_NAME
import io.github.tledkov.hikelists.data.entity.FoodPlanExtraEntity
import io.github.tledkov.hikelists.data.entity.FoodPlanExtraEntity.Companion.TABLE_NAME as EXTRAS_TABLE
import io.github.tledkov.hikelists.data.entity.FoodPlanSlotEntity
import io.github.tledkov.hikelists.data.entity.FoodPlanSlotEntity.Companion.TABLE_NAME as SLOTS_TABLE
import kotlinx.coroutines.flow.Flow

/** Раскладки + их слоты и «Общее на поход»; состав перезаписывается одной транзакцией. */
@Dao
interface FoodPlanDao {

    @Upsert
    suspend fun upsert(planEntity: FoodPlanEntity): Long

    @Query("SELECT * FROM $TABLE_NAME ORDER BY savedAt DESC, ${FoodPlanEntity.ID} ASC")
    fun getAllPlans(): Flow<List<FoodPlanEntity>>

    @Query("SELECT * FROM $TABLE_NAME")
    suspend fun getAllSnapshot(): List<FoodPlanEntity>

    @Query("SELECT * FROM $TABLE_NAME WHERE ${FoodPlanEntity.ID} = :id")
    suspend fun getById(id: Int): FoodPlanEntity?

    // --- Слоты

    @Upsert
    suspend fun upsertSlots(slotEntities: List<FoodPlanSlotEntity>)

    @Query("SELECT * FROM $SLOTS_TABLE ORDER BY ${FoodPlanSlotEntity.ID} ASC")
    suspend fun getAllSlotsSnapshot(): List<FoodPlanSlotEntity>

    @Query("SELECT * FROM $SLOTS_TABLE ORDER BY ${FoodPlanSlotEntity.ID} ASC")
    fun getAllSlots(): Flow<List<FoodPlanSlotEntity>>

    @Query("SELECT * FROM $EXTRAS_TABLE ORDER BY ${FoodPlanExtraEntity.ID} ASC")
    fun getAllExtras(): Flow<List<FoodPlanExtraEntity>>

    @Query("SELECT * FROM $SLOTS_TABLE WHERE foodPlanId = :planId ORDER BY dayNumber ASC, sortOrder ASC, ${FoodPlanSlotEntity.ID} ASC")
    suspend fun getSlotsOf(planId: Int): List<FoodPlanSlotEntity>

    @Query("DELETE FROM $SLOTS_TABLE WHERE foodPlanId = :planId")
    suspend fun deleteSlotsOf(planId: Int)

    @Query("DELETE FROM $SLOTS_TABLE WHERE ${FoodPlanSlotEntity.ID} = :slotId")
    suspend fun deleteSlotById(slotId: Int)

    @Query("DELETE FROM $SLOTS_TABLE WHERE mealOptionId = :optionId")
    suspend fun deleteSlotsByOptionId(optionId: Int)

    // --- «Общее на поход»

    @Upsert
    suspend fun upsertExtras(extraEntities: List<FoodPlanExtraEntity>)

    @Query("SELECT * FROM $EXTRAS_TABLE ORDER BY ${FoodPlanExtraEntity.ID} ASC")
    suspend fun getAllExtrasSnapshot(): List<FoodPlanExtraEntity>

    @Query("SELECT * FROM $EXTRAS_TABLE WHERE foodPlanId = :planId ORDER BY sortOrder ASC, ${FoodPlanExtraEntity.ID} ASC")
    suspend fun getExtrasOf(planId: Int): List<FoodPlanExtraEntity>

    @Query("DELETE FROM $EXTRAS_TABLE WHERE foodPlanId = :planId")
    suspend fun deleteExtrasOf(planId: Int)

    @Query("DELETE FROM $EXTRAS_TABLE WHERE foodProductId = :productId")
    suspend fun deleteExtrasByProductId(productId: Int)

    // --- Удаление и чистка

    @Query("DELETE FROM $TABLE_NAME WHERE ${FoodPlanEntity.ID} = :planId")
    suspend fun deleteById(planId: Int)

    @Query("DELETE FROM $TABLE_NAME WHERE ${FoodPlanEntity.ID} IN (:ids)")
    suspend fun deleteByIds(ids: List<Int>)

    @Query("DELETE FROM $TABLE_NAME")
    suspend fun deleteAll()

    @Query("DELETE FROM $SLOTS_TABLE")
    suspend fun deleteAllSlots()

    @Query("DELETE FROM $EXTRAS_TABLE")
    suspend fun deleteAllExtras()
}
