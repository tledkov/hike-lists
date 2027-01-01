package io.github.tledkov.hikelists.domain.food

/**
 * Слот приёма пищи в раскладке: день + тип приёма + назначенный вариант меню
 * (null — слот ещё не заполнен). В день допускается несколько слотов одного
 * типа (sortOrder задаёт порядок показа).
 */
data class PlanSlot(
    val id: Int = 0,
    /** 1..daysCount раскладки. */
    val dayNumber: Int,
    val mealType: MealType,
    val mealOptionId: Int?,
    val sortOrder: Int = 0,
)

/**
 * «Общее на поход» — продукты на всю раскладку (соль, масло, специи), не
 * привязанные к приёмам пищи. По сути те же ингредиенты, но на уровне плана.
 */
data class PlanExtra(
    val id: Int = 0,
    val foodProductId: Int,
    /** WEIGHT — граммы; PIECE — количество единиц. */
    val quantity: Int,
    val sortOrder: Int = 0,
)

/** Раскладка питания на поход. */
data class FoodPlan(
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
    val startDateEpochDay: Long? = null,
    /** Время последнего сохранения, мс Unix; 0 — неизвестно. */
    val savedAt: Long = 0,
    val slots: List<PlanSlot> = emptyList(),
    val extras: List<PlanExtra> = emptyList(),
) {
    /** Граммы на 1 человека по всем слотам и «Общему на поход» (без ×участники). */
    fun perPersonGr(productsById: Map<Int, FoodProduct>, optionById: Map<Int, MealOption>): Int =
        FoodMath.stats(this, optionById, productsById).perPersonGr
}

/** Режимы сортировки списка раскладок (при равенстве — стабильный id). */
enum class FoodPlanSort {
    NAME_ASC,
    WEIGHT_ASC,
    WEIGHT_DESC,
    SAVED_AT_DESC,
    SAVED_AT_ASC,
}
