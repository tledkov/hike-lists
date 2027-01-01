package io.github.tledkov.hikelists.data.entity

import androidx.room.Entity
import androidx.room.PrimaryKey
import io.github.tledkov.hikelists.data.entity.MealOptionEntity.Companion.TABLE_NAME

@Entity(
    tableName = TABLE_NAME
)
data class MealOptionEntity(
    @PrimaryKey(autoGenerate = true)
    val id: Int,
    val name: String,
    /** «BREAKFAST» / «SNACK» / «LUNCH» / «DINNER». */
    val mealType: String,
    val description: String = "",
    /** Время последнего сохранения, мс Unix; 0 — неизвестно. */
    val savedAt: Long = 0,
) {
    companion object {
        const val TABLE_NAME = "meal_option"
        const val ID = "id"
    }
}
