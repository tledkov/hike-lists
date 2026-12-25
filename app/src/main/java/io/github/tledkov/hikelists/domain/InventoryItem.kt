package io.github.tledkov.hikelists.domain

import kotlin.math.roundToInt

/**
 * Вес предмета в граммах (каноничное хранение). Пересчёт в другие единицы —
 * по нашему доменному [WeightUnit] (не android.icu — домен чист от framework).
 */
data class Weight(val weightGr: Int) {

    /** Целое число единиц [unit] (в граммах — сам вес). */
    fun value(unit: WeightUnit = WeightUnit.GRAM): Int = when (unit) {
        WeightUnit.GRAM -> weightGr
        else -> Math.round(weightGr / unit.gramsPerUnit).toInt()
    }

    /** Вес в единицах [unit] без округления до целых — для дробного ввода (например, унции). */
    fun inUnit(unit: WeightUnit): Double = weightGr / unit.gramsPerUnit

    companion object {
        fun from(value: Int, unit: WeightUnit = WeightUnit.GRAM): Weight = Weight(
            when (unit) {
                WeightUnit.GRAM -> Math.abs(value)
                else -> Math.round(Math.abs(value) * unit.gramsPerUnit).toInt()
            }
        )

        /**
         * Дробное значение в единице [unit] (например, 91.7 унции) → вес в граммах,
         * округлённый до целого. Отрицательные значения не ожидаются: их отсекает
         * валидация поля ввода.
         */
        fun fromFractional(value: Double, unit: WeightUnit): Weight =
            Weight((value * unit.gramsPerUnit).roundToInt())
    }
}

data class InventoryItem(
    val id: Int = 0,
    val category: Category? = null,
    val weight: Weight,
    val name: String,
    val description: String = "",
    val img: String = ""
)
