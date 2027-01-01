package io.github.tledkov.hikelists.data.entity

import androidx.room.Entity
import androidx.room.PrimaryKey
import io.github.tledkov.hikelists.data.entity.MealOptionIngredientEntity.Companion.TABLE_NAME

/** Ингредиент варианта меню: продукт + количество (г для WEIGHT, шт для PIECE). */
@Entity(
    tableName = TABLE_NAME
)
data class MealOptionIngredientEntity(
    @PrimaryKey(autoGenerate = true)
    val id: Int,
    val mealOptionId: Int,
    val foodProductId: Int,
    val quantity: Int,
    val sortOrder: Int = 0,
) {
    companion object {
        const val TABLE_NAME = "meal_option_ingredient"
        const val ID = "id"
    }
}
