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

    private const val GRAMS_PER_OUNCE = 28.3495
    private const val GRAMS_PER_POUND = 453.592

    fun formatItemWeight(context: Context, weightGr: Int): String =
        when (SettingsRepository.weightUnit) {
            WeightUnit.GRAM -> context.getString(R.string.weight_gram, weightGr)
            WeightUnit.OUNCE -> context.getString(
                R.string.weight_oz,
                (weightGr / GRAMS_PER_OUNCE * 10).roundToInt() / 10.0
            )
            WeightUnit.POUND -> context.getString(
                R.string.weight_lb,
                (weightGr / GRAMS_PER_POUND * 10).roundToInt() / 10.0
            )
        }

    fun formatListWeight(context: Context, weightGr: Int): String =
        when (SettingsRepository.weightUnit) {
            WeightUnit.GRAM -> context.getString(R.string.weight_kg, weightGr / 1000.0)
            WeightUnit.OUNCE,
            WeightUnit.POUND,
            -> context.getString(
                R.string.weight_lb,
                (weightGr / GRAMS_PER_POUND * 10).roundToInt() / 10.0
            )
        }
}
