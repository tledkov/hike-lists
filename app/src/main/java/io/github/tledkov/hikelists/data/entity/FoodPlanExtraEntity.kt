package io.github.tledkov.hikelists.data.entity

import androidx.room.Entity
import androidx.room.PrimaryKey
import io.github.tledkov.hikelists.data.entity.FoodPlanExtraEntity.Companion.TABLE_NAME

/** «Общее на поход» — продукт на всю раскладку (соль, масло, специи), вне приёмов пищи. */
@Entity(
    tableName = TABLE_NAME
)
data class FoodPlanExtraEntity(
    @PrimaryKey(autoGenerate = true)
    val id: Int,
    val foodPlanId: Int,
    val foodProductId: Int,
    /** г для WEIGHT, шт для PIECE. */
    val quantity: Int,
    val sortOrder: Int = 0,
) {
    companion object {
        const val TABLE_NAME = "food_plan_extra"
        const val ID = "id"
    }
}
