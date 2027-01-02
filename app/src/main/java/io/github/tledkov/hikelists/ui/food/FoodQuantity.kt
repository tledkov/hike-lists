package io.github.tledkov.hikelists.ui.food

import io.github.tledkov.hikelists.domain.WeightUnit
import io.github.tledkov.hikelists.domain.food.FoodProduct
import java.util.Locale
import kotlin.math.roundToInt

/**
 * Кластер ± количества весового продукта (ингредиенты меню, «Общее на поход»):
 * единицы задаёт настройка веса (Storage всегда в граммах, Ф20).
 * Метрика: шаг ±5 г, значение — целые граммы.
 * Имперская: шаг ±0.5 oz (≈14 г), значение — oz с одним знаком (oz всегда, без
 * перевода в lb — количества ингредиентов малы). Штучные продукты всегда
 * считаются штуками (±1) и от единиц не зависят.
 *
 * Чистые функции без android.* — покрыты юнит-тестами (FoodQuantityTest).
 */
object FoodQuantity {

    /** Шаг кластера в граммах (для PIECE — штуки): метрика ±5 г, имперская ±0.5 oz. */
    fun step(product: FoodProduct?, unit: WeightUnit): Int = when {
        product?.measureType != FoodProduct.MeasureType.WEIGHT -> 1
        unit == WeightUnit.GRAM -> 5
        else -> (0.5 * WeightUnit.OUNCE.gramsPerUnit).roundToInt()
    }

    /** Минимальное количество (шт или г); совпадает с шагом. */
    fun min(product: FoodProduct?, unit: WeightUnit): Int = step(product, unit)

    /**
     * Значение в кластере: «3» (шт), «90» (г), «3.2» (oz, один знак). Разделитель —
     * локальный, как у остального отображения веса.
     */
    fun text(quantity: Int, product: FoodProduct?, unit: WeightUnit, locale: Locale): String {
        if (product?.measureType != FoodProduct.MeasureType.WEIGHT) return quantity.toString()
        if (unit == WeightUnit.GRAM) return quantity.toString()
        return String.format(locale, "%.1f", quantity / WeightUnit.OUNCE.gramsPerUnit)
    }

    /**
     * Нижняя граница для правки кластером: минимум, но не выше текущего значения —
     * «легаси»-количества меньше минимума (сид в граммах при imperial-настройке)
     * вниз не подтягиваются.
     */
    fun floor(product: FoodProduct?, unit: WeightUnit, quantity: Int): Int =
        minOf(min(product, unit), quantity)
}
