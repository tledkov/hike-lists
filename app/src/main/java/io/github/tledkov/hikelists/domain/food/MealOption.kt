package io.github.tledkov.hikelists.domain.food

/** Тип приёма пищи. Отображаемые подписи — строковые ресурсы, домен их не знает. */
enum class MealType {
    BREAKFAST,
    SNACK,
    LUNCH,
    DINNER,
}

/** Ингредиент варианта меню: [FoodProduct] + количество. */
data class MealIngredient(
    val id: Int = 0,
    val foodProductId: Int,
    /** WEIGHT — граммы; PIECE — количество единиц. */
    val quantity: Int,
    val sortOrder: Int = 0,
)

/**
 * Вариант меню («Ужин 1: Греча с мясом») — переиспользуемая заготовка блюда,
 * назначаемая на приёмы пищи в раскладках. Количество ингредиентов — на 1
 * порцию (ненормируемые продукты — на весь приём, см. [FoodProduct]).
 */
data class MealOption(
    val id: Int,
    val name: String,
    val mealType: MealType,
    val description: String = "",
    /** Время последнего сохранения, мс Unix; 0 — неизвестно. */
    val savedAt: Long = 0,
    val ingredients: List<MealIngredient> = emptyList(),
)
