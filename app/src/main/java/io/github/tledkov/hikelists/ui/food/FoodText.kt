package io.github.tledkov.hikelists.ui.food

import android.content.Context
import androidx.core.content.ContextCompat
import io.github.tledkov.hikelists.R
import io.github.tledkov.hikelists.data.SettingsRepository
import io.github.tledkov.hikelists.domain.WeightUnit
import io.github.tledkov.hikelists.domain.food.FoodMath
import io.github.tledkov.hikelists.domain.food.FoodProduct
import io.github.tledkov.hikelists.domain.food.MealIngredient
import io.github.tledkov.hikelists.domain.food.MealType
import java.util.Locale
import kotlin.math.roundToInt

/**
 * Отображение еды: веса и подписи/цветов типов приёмов пищи. Единицы веса —
 * настройка приложения (хранение всегда в граммах, Ф20): метрика — г/кг,
 * имперская — oz до фунта, дальше lb (как WeightFormatter.formatWeight).
 * Экспорт (FoodPlanExport) — всегда метрика, независимо от настройки.
 */
object FoodText {

    /** «164 g» / «3,05 kg» / «5.8 oz» / «6.7 lb» — целые граммы в БД. */
    fun weight(context: Context, gr: Int): String = when (SettingsRepository.weightUnit) {
        WeightUnit.GRAM ->
            if (gr >= 1000) {
                String.format(Locale.getDefault(), "%.2f %s", gr / 1000.0, context.getString(R.string.food_unit_kg))
            } else {
                context.getString(R.string.food_unit_g, gr)
            }
        else ->
            if (gr >= WeightUnit.POUND.gramsPerUnit) {
                context.getString(R.string.weight_lb, oneDecimal(gr / WeightUnit.POUND.gramsPerUnit))
            } else {
                context.getString(R.string.weight_oz, oneDecimal(gr / WeightUnit.OUNCE.gramsPerUnit))
            }
    }

    /**
     * Диапазон весов для подписи KPI отчёта: «250–489 г»; в имперской — в одной
     * единице, если обе стороны по одну сторону фунта («8.8–17.2 oz», «1.1–1.3 lb»),
     * иначе два форматированных веса («8.8 oz–1.1 lb»).
     */
    fun weightRange(context: Context, minGr: Int, maxGr: Int): String =
        when (SettingsRepository.weightUnit) {
            WeightUnit.GRAM -> "$minGr–$maxGr ${context.getString(R.string.weight_unit_gram)}"
            else -> {
                val lb = WeightUnit.POUND.gramsPerUnit
                val oz = WeightUnit.OUNCE.gramsPerUnit
                when {
                    minGr >= lb && maxGr >= lb ->
                        oneDecimalRange(minGr / lb, maxGr / lb, context.getString(R.string.weight_unit_pound))
                    minGr < lb && maxGr < lb ->
                        oneDecimalRange(minGr / oz, maxGr / oz, context.getString(R.string.weight_unit_ounce))
                    else -> "${weight(context, minGr)}–${weight(context, maxGr)}"
                }
            }
        }

    /** Короткая подпись единицы количества: «г» в метрике, «oz» в имперской (шаблоны «Вес (г)»). */
    fun quantityUnitShort(context: Context): String = when (SettingsRepository.weightUnit) {
        WeightUnit.GRAM -> context.getString(R.string.weight_unit_gram)
        else -> context.getString(R.string.weight_unit_ounce)
    }

    /** Подпись продукта в списке/отчёте: «1 пак. = 338 г» для штучных, «Вес (вводится в г)» для навесных. */
    fun productInfo(context: Context, product: FoodProduct?): String =
        if (product?.measureType == FoodProduct.MeasureType.PIECE) {
            context.getString(
                R.string.food_product_info_piece,
                product.pieceUnitLabel,
                weight(context, product.unitWeightGr),
            )
        } else {
            context.getString(R.string.food_product_info_weight, quantityUnitShort(context))
        }

    private fun oneDecimal(value: Double): Double = (value * 10).roundToInt() / 10.0

    private fun oneDecimalRange(min: Double, max: Double, unit: String): String =
        String.format(
            Locale.getDefault(), "%.1f–%.1f %s", oneDecimal(min), oneDecimal(max), unit,
        )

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
