package io.github.tledkov.hikelists.domain.food

/**
 * Тип продуктов («Крупы и макароны», «Мясо и белок»…) — справочник для сводки
 * закупки и цветных полосок строк. Отдельная сущность от категорий снаряжения:
 * закупочные группы не должны попадать в инвентарь и статистику рюкзака.
 */
data class FoodGroup(
    val id: Int,
    val name: String,
    /** ARGB int */
    val color: Int,
    /** Ручной порядок в справочнике (drag); тай-брейк — id. */
    val manualOrder: Int = 0,
)
