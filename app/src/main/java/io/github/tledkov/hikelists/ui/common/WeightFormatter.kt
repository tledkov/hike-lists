package io.github.tledkov.hikelists.ui.common

import android.content.Context
import io.github.tledkov.hikelists.R
import io.github.tledkov.hikelists.data.SettingsRepository
import io.github.tledkov.hikelists.domain.WeightUnit
import kotlin.math.roundToInt

/**
 * Единая точка отображения веса (настройка единиц, фаза 2.1).
 * Отдельный предмет: метрика — граммы, имперская — унции (одна десятая).
 * Итог списка: метрика — килограммы (одна десятая), имперская — фунты (одна десятая).
 */
object WeightFormatter {

    fun formatItemWeight(context: Context, weightGr: Int): String =
        when (SettingsRepository.weightUnit) {
            WeightUnit.GRAM -> context.getString(R.string.weight_gram, weightGr)
            WeightUnit.OUNCE -> context.getString(
                R.string.weight_oz,
                (weightGr / WeightUnit.OUNCE.gramsPerUnit * 10).roundToInt() / 10.0
            )
            WeightUnit.POUND -> context.getString(
                R.string.weight_lb,
                (weightGr / WeightUnit.POUND.gramsPerUnit * 10).roundToInt() / 10.0
            )
        }

    fun formatListWeight(context: Context, weightGr: Int): String =
        when (SettingsRepository.weightUnit) {
            WeightUnit.GRAM -> context.getString(R.string.weight_kg, weightGr / 1000.0)
            WeightUnit.OUNCE,
            WeightUnit.POUND,
            -> context.getString(
                R.string.weight_lb,
                (weightGr / WeightUnit.POUND.gramsPerUnit * 10).roundToInt() / 10.0
            )
        }

    /**
     * Вес без потери мелких значений: в метрике до килограмма — граммы, дальше
     * килограммы; в имперской до фунта — унции, дальше фунты. Для отчёта
     * статистики, где рядом бывают и 30 г, и 2,6 кг.
     */
    fun formatWeight(context: Context, weightGr: Int): String =
        when (SettingsRepository.weightUnit) {
            WeightUnit.GRAM ->
                if (weightGr >= 1000) formatListWeight(context, weightGr) else formatItemWeight(context, weightGr)
            else ->
                if (weightGr >= WeightUnit.POUND.gramsPerUnit) formatListWeight(context, weightGr)
                else formatItemWeight(context, weightGr)
        }
}
