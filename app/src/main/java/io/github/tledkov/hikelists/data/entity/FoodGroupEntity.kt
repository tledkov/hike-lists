package io.github.tledkov.hikelists.data.entity

import androidx.room.Entity
import androidx.room.PrimaryKey
import io.github.tledkov.hikelists.data.entity.FoodGroupEntity.Companion.TABLE_NAME

@Entity(
    tableName = TABLE_NAME
)
data class FoodGroupEntity(
    @PrimaryKey(autoGenerate = true)
    val id: Int,
    val name: String,
    /** ARGB int */
    val color: Int,
    /** Ручной порядок в справочнике (drag); сравнивается с точностью до равенства, тай-брейк — id. */
    val manualOrder: Int = 0,
) {
    companion object {
        const val TABLE_NAME = "food_group"
        const val ID = "id"
    }
}
