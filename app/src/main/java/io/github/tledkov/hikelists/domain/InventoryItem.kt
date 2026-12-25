package io.github.tledkov.hikelists.domain

/**
 * Вес предмета в граммах (каноничное хранение). Пересчёт в другие единицы —
 * по нашему доменному [WeightUnit] (не android.icu — домен чист от framework).
 */
data class Weight(val weightGr: Int) {

    fun value(unit: WeightUnit = WeightUnit.GRAM): Int = when (unit) {
        WeightUnit.GRAM -> weightGr
        WeightUnit.POUND -> Math.round(weightGr / 453.592).toInt()
        WeightUnit.OUNCE -> Math.round(weightGr / 28.3495).toInt()
    }

    companion object {
        fun from(value: Int, unit: WeightUnit = WeightUnit.GRAM): Weight = Weight(
            when (unit) {
                WeightUnit.GRAM -> Math.abs(value)
                WeightUnit.POUND -> Math.round(Math.abs(value) * 453.592).toInt()
                WeightUnit.OUNCE -> Math.round(Math.abs(value) * 28.3495).toInt()
            }
        )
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
