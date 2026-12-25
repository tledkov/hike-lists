package io.github.tledkov.hikelists.domain

/** Система единиц отображения веса. */
enum class WeightUnit {
    GRAM,
    OUNCE,
    POUND,
    ;

    /** Сколько грамм в одной единице — единый источник коэффициентов пересчёта. */
    val gramsPerUnit: Double
        get() = when (this) {
            GRAM -> 1.0
            OUNCE -> 28.3495
            POUND -> 453.592
        }
}
