package io.github.tledkov.hikelists.ui.food

import android.content.Context
import androidx.core.content.ContextCompat
import io.github.tledkov.hikelists.R
import io.github.tledkov.hikelists.domain.food.FoodMath
import io.github.tledkov.hikelists.domain.food.FoodProduct
import io.github.tledkov.hikelists.domain.food.MealIngredient
import io.github.tledkov.hikelists.domain.food.MealType
import java.util.Locale

/**
 * Отображение еды: веса (всегда метрика — г/кг, настройка единиц веса на
 * food-экраны не влияет) и подписи/цветов типов приёмов пищи.
 */
object FoodText {

    /** «164 г» / «3,05 кг» — целые граммы в БД, дробные показываем только в кг. */
    fun weight(context: Context, gr: Int): String =
        if (gr >= 1000) {
            String.format(Locale.getDefault(), "%.2f %s", gr / 1000.0, context.getString(R.string.food_unit_kg))
        } else {
            context.getString(R.string.food_unit_g, gr)
        }

    /** Количество ингредиента справа в строке: «90 г» или «2 пак. · 4 г». */
    fun ingredientQuantityText(
        context: Context,
        ingredient: MealIngredient,
        product: FoodProduct?,
    ): String {
        if (product?.measureType == FoodProduct.MeasureType.PIECE) {
            val gr = FoodMath.ingredientGrams(product, ingredient.quantity)
            return "${ingredient.quantity} ${product.pieceUnitLabel} · ${weight(context, gr)}"
        }
        return weight(context, ingredient.quantity)
    }

    fun mealTypeLabel(context: Context, type: MealType): String = context.getString(
        when (type) {
            MealType.BREAKFAST -> R.string.meal_breakfast
            MealType.SNACK -> R.string.meal_snack
            MealType.LUNCH -> R.string.meal_lunch
            MealType.DINNER -> R.string.meal_dinner
        }
    )

    /** Все 4 подписи по порядку MealType (для экспортных заголовков). */
    fun mealTypeLabels(context: Context): List<String> = MealType.entries.map { mealTypeLabel(context, it) }

    fun mealTypeStripeColor(context: Context, type: MealType): Int = ContextCompat.getColor(
        context,
        when (type) {
            MealType.BREAKFAST -> R.color.meal_stripe_breakfast
            MealType.SNACK -> R.color.meal_stripe_snack
            MealType.LUNCH -> R.color.meal_stripe_lunch
            MealType.DINNER -> R.color.meal_stripe_dinner
        }
    )

    fun mealTypeBadgeBg(context: Context, type: MealType): Int = ContextCompat.getColor(
        context,
        when (type) {
            MealType.BREAKFAST -> R.color.meal_badge_breakfast_bg
            MealType.SNACK -> R.color.meal_badge_snack_bg
            MealType.LUNCH -> R.color.meal_badge_lunch_bg
            MealType.DINNER -> R.color.meal_badge_dinner_bg
        }
    )

    fun mealTypeBadgeText(context: Context, type: MealType): Int = ContextCompat.getColor(
        context,
        when (type) {
            MealType.BREAKFAST -> R.color.meal_badge_breakfast_text
            MealType.SNACK -> R.color.meal_badge_snack_text
            MealType.LUNCH -> R.color.meal_badge_lunch_text
            MealType.DINNER -> R.color.meal_badge_dinner_text
        }
    )
}
