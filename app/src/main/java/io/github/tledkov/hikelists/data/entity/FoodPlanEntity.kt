package io.github.tledkov.hikelists.data.entity

import androidx.room.Entity
import androidx.room.PrimaryKey
import io.github.tledkov.hikelists.data.entity.FoodPlanEntity.Companion.TABLE_NAME

/** Раскладка питания на поход; состав (слоты, «Общее на поход») — в отдельных таблицах. */
@Entity(
    tableName = TABLE_NAME
)
data class FoodPlanEntity(
    @PrimaryKey(autoGenerate = true)
    val id: Int,
    val name: String,
    val description: String = "",
    /** ARGB int */
    val color: Int,
    /** Основная ось планирования: число дней (даты необязательны). */
    val daysCount: Int,
    /** Количество участников; количества нормируемых продуктов умножаются на него. */
    val participantsCount: Int = 1,
    /** Первый день похода, epochDay; null — «просто N дней» без дат. */
    val startDate: Long? = null,
    /** Время последнего сохранения, мс Unix; 0 — неизвестно. */
    val savedAt: Long = 0,
) {
    companion object {
        const val TABLE_NAME = "food_plan"
        const val ID = "id"
    }
}
