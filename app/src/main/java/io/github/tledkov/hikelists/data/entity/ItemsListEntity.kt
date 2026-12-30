package io.github.tledkov.hikelists.data.entity

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.PrimaryKey
import io.github.tledkov.hikelists.data.entity.ItemsListEntity.Companion.TABLE_NAME

@Entity(
    tableName = TABLE_NAME
)
data class ItemsListEntity(
    @PrimaryKey(autoGenerate = true)
    val id: Int,
    val name: String,
    val description: String,
    /** ARGB int */
    val color: Int,
    /**
     * Время последнего сохранения списка, мс Unix; 0 — неизвестно (список создан
     * до появления колонки). Списки сортируются по нему: свежесохранённые сверху.
     * defaultValue повторяет миграцию 2→3.
     */
    @ColumnInfo(defaultValue = "0")
    val savedAt: Long = 0,
    /** Целевой вес списка (лимит багажа) в граммах; null — не задан. */
    val targetGr: Int? = null,
    /**
     * Путь предков (materialized path): '' — корень, '3' — ребёнок списка 3,
     * '3/7' — внук. defaultValue повторяет миграцию 4→5.
     */
    @ColumnInfo(defaultValue = "")
    val path: String = "",
    /**
     * Позиция в ручной сортировке — сравнивается только среди соседей
     * (детей одного родителя / корней). defaultValue повторяет миграцию 5→6.
     */
    @ColumnInfo(defaultValue = "0")
    val manualOrder: Int = 0,
) {

    companion object {
        const val TABLE_NAME = "items_list"
        const val ID = "id"
    }
}
