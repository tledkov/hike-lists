package io.github.tledkov.hikelists.data

import android.content.Context
import android.content.SharedPreferences
import io.github.tledkov.hikelists.domain.WeightUnit
import java.util.Locale

/**
 * Простое хранилище настроек приложения (SharedPreferences).
 * Инициализируется в App.onCreate, читается синхронно из любого места (адаптеры и пр.).
 * Если единицы веса не заданы в приложении — дефолт берётся из локали устройства:
 * страны с имперской системой (US/LR/MM) — OUNCE, остальные — GRAM (метрическая).
 */
object SettingsRepository {

    private const val PREFS_NAME = "settings"
    private const val KEY_WEIGHT_UNIT = "weight_unit"

    private lateinit var prefs: SharedPreferences

    fun init(context: Context) {
        prefs = context.applicationContext
            .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
    }

    var weightUnit: WeightUnit
        get() {
            if (!::prefs.isInitialized) return defaultUnit()
            val stored = prefs.getString(KEY_WEIGHT_UNIT, null)
                ?: return defaultUnit()
            return runCatching { WeightUnit.valueOf(stored) }
                .getOrDefault(defaultUnit())
        }
        set(value) {
            if (!::prefs.isInitialized) return
            prefs.edit().putString(KEY_WEIGHT_UNIT, value.name).apply()
        }

    private fun defaultUnit(): WeightUnit =
        when (Locale.getDefault().country.uppercase(Locale.US)) {
            "US", "LR", "MM" -> WeightUnit.OUNCE
            else -> WeightUnit.GRAM
        }
}
