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
     * «Большая тройка» (рюкзак, укрытие, спальник) — для статистики веса списка.
     * defaultValue повторяет миграцию 2→3: свежая и мигрированная БД одинаковы.
     */
    @ColumnInfo(defaultValue = "0")
    val isBigThree: Boolean = false,
    /** Базовая категория; false — расходуемое снаряжение (еда, топливо и т. п.). */
    @ColumnInfo(defaultValue = "1")
    val isBase: Boolean = true,
) {
    companion object {
        const val TABLE_NAME = "category"
        const val ID = "id"
    }
}
