package io.github.tledkov.hikelists.ui.common

import io.github.tledkov.hikelists.domain.Weight
import io.github.tledkov.hikelists.domain.WeightUnit
import java.text.NumberFormat
import java.util.Locale
import kotlin.math.floor
import kotlin.math.roundToInt

/**
 * Поле ввода веса в редакторе предмета: текст ⇄ доменный [Weight].
 * Вес всегда хранится в граммах. При имперских единицах пользователь вводит унции
 * с точностью до одной десятой — здесь они пересчитываются в граммы (и обратно, для
 * подстановки в поле). Чистые функции без Android — покрыты юнит-тестами (WeightInputTest).
 */
object WeightInput {

    /** Верхняя граница веса в граммах (как и раньше — не больше шести цифр). */
    const val MAX_WEIGHT_GR = 999_999

    private val numberPattern = Regex("[0-9]+([.,][0-9]+)?")

    /**
     * Точность поля — одна десятая единицы, та же, что при отображении веса
     * (см. WeightFormatter): «63.5» в унциях. Граммы — целые.
     */
    private fun fractionDigits(unit: WeightUnit): Int = when (unit) {
        WeightUnit.GRAM -> 0
        WeightUnit.OUNCE, WeightUnit.POUND -> 1
    }

    /** Нужна ли полю дробная часть (клавиатура с разделителем). */
    fun isDecimal(unit: WeightUnit): Boolean = fractionDigits(unit) > 0

    /**
     * Значение для поля: «2600» в граммах, «63.5» в унциях, без лишних нулей («6»,
     * а не «6.0»). Если целое число единиц даёт те же граммы — берётся оно.
     *
     * Точно в поле сходятся не все граммы: шаг 0.1 oz ≈ 2.83 г крупнее грамма,
     * и, например, 330 г показываются как «11.6», хотя «11.6» — это 329 г. Поэтому
     * текст поля, который пользователь не менял, при сохранении не пересчитывается
     * (EditItemFragment.readWeight) — иначе вес молча сдвигался бы.
     */
    fun format(weight: Weight, unit: WeightUnit, locale: Locale): String {
        val value = weight.inUnit(unit)
        val maxDigits = fractionDigits(unit)
        for (decimals in 0..maxDigits) {
            val candidate = format(value, decimals, locale)
            if (parse(candidate, unit)?.weightGr == weight.weightGr) return candidate
        }
        // Точного представления нет — показываем округлённое до точности поля.
        return format(value, maxDigits, locale)
    }

    private fun format(value: Double, decimals: Int, locale: Locale): String {
        val number = NumberFormat.getNumberInstance(locale).apply {
            maximumFractionDigits = decimals
            isGroupingUsed = false
        }
        return number.format(value)
    }

    /**
     * Текст из поля → вес в граммах. null — если введено не неотрицательное число
     * или вес больше [MAX_WEIGHT_GR].
     * Разделитель дробной части — любой из «.» и «,»: клавиатура показывает тот,
     * что принят в локали приложения.
     */
    fun parse(text: String, unit: WeightUnit): Weight? {
        val normalized = text.trim()
        if (!numberPattern.matches(normalized)) return null
        val value = normalized.replace(',', '.').toDouble()
        // В граммах поле целочисленное: дробь туда может попасть только вставкой.
        if (unit == WeightUnit.GRAM && value != floor(value)) return null
        // Границу проверяем до пересчёта: иначе огромный ввод переполняет Int.
        if (value > MAX_WEIGHT_GR / unit.gramsPerUnit) return null

        return Weight.fromFractional(value, unit)
    }

    /**
     * «Итоговые» единицы — для целевого веса списка (WeightFormatter.formatListWeight):
     * в метрике это килограммы, в имперской — фунты; обе с одним знаком.
     */
    private fun listUnitGrams(unit: WeightUnit): Double = when (unit) {
        WeightUnit.GRAM -> 1000.0
        WeightUnit.OUNCE, WeightUnit.POUND -> WeightUnit.POUND.gramsPerUnit
    }

    /** Текст «итогового» поля → вес в граммах; правила те же, что у [parse]. */
    fun parseList(text: String, unit: WeightUnit): Weight? {
        val normalized = text.trim()
        if (!numberPattern.matches(normalized)) return null
        val value = normalized.replace(',', '.').toDouble()
        if (value > MAX_WEIGHT_GR / listUnitGrams(unit)) return null
        return Weight((value * listUnitGrams(unit)).roundToInt())
    }

    /** Значение для «итогового» поля: «20» в килограммах, «8.6» — без лишних нулей. */
    fun formatList(weight: Weight, unit: WeightUnit, locale: Locale): String {
        val value = weight.weightGr / listUnitGrams(unit)
        for (decimals in 0..1) {
            val candidate = format(value, decimals, locale)
            if (parseList(candidate, unit)?.weightGr == weight.weightGr) return candidate
        }
        return format(value, 1, locale)
    }
}
