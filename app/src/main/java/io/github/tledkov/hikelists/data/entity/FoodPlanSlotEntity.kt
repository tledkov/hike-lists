package io.github.tledkov.hikelists.data.entity

import androidx.room.Entity
import androidx.room.PrimaryKey
import io.github.tledkov.hikelists.data.entity.FoodPlanSlotEntity.Companion.TABLE_NAME

/**
 * Слот приёма пищи в раскладке: день + тип приёма + назначенный вариант меню
 * (null — ещё не заполнен). В день допускается несколько слотов одного типа.
 */
@Entity(
    tableName = TABLE_NAME
)
data class FoodPlanSlotEntity(
    @PrimaryKey(autoGenerate = true)
    val id: Int,
    val foodPlanId: Int,
    /** 1..daysCount раскладки. */
    val dayNumber: Int,
    /** «BREAKFAST» / «SNACK» / «LUNCH» / «DINNER». */
    val mealType: String,
    val mealOptionId: Int?,
    val sortOrder: Int = 0,
) {
    companion object {
        const val TABLE_NAME = "food_plan_slot"
        const val ID = "id"
    }
}
