package io.github.tledkov.hikelists.data.entity

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.PrimaryKey
import io.github.tledkov.hikelists.data.entity.CategoryEntity.Companion.TABLE_NAME

@Entity(
    tableName = TABLE_NAME
)
data class CategoryEntity(
    @PrimaryKey(autoGenerate = true)
    val id: Int,
    val name: String,
    val description: String,
    /** ARGB int */
    val color: Int,
    /**
     * «Большая тройка» (палатка, спальник, рюкзак) — для статистики веса списка.
     * defaultValue повторяет миграцию 2→3: свежая и мигрированная БД одинаковы.
     */
    @ColumnInfo(defaultValue = "0")
    val isBigThree: Boolean = false,
    /** Переменный (расходуемый) вес — еда, топливо и т. п.; для статистики. */
    @ColumnInfo(defaultValue = "0")
    val isVariable: Boolean = false,
    /**
     * Категория «Еда» — куда попадают предметы «Раскладка: …» при добавлении
     * раскладки в список снаряжения. defaultValue повторяет миграцию 7→8.
     */
    @ColumnInfo(defaultValue = "0")
    val isFood: Boolean = false,
    /**
     * Ручной порядок в справочнике (drag на экране «Категории»); сравнивается
     * с точностью до равенства, тай-брейк — id. defaultValue повторяет миграцию 7→8.
     */
    @ColumnInfo(defaultValue = "0")
    val manualOrder: Int = 0,
) {
    companion object {
        const val TABLE_NAME = "category"
        const val ID = "id"
    }
}
