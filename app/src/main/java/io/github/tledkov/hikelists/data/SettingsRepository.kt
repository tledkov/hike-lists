package io.github.tledkov.hikelists.data

import android.content.Context
import android.content.SharedPreferences
import io.github.tledkov.hikelists.domain.ListSort
import io.github.tledkov.hikelists.domain.WeightUnit
import io.github.tledkov.hikelists.domain.food.FoodPlanSort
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
    private const val KEY_LISTS_SORT = "lists_sort"
    private const val KEY_FOOD_PLANS_SORT = "food_plans_sort"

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

    /** Режим сортировки вкладки «Списки»; не задан — по дате сохранения. */
    var listsSort: ListSort
        get() {
            if (!::prefs.isInitialized) return ListSort.SAVED_AT_DESC
            val stored = prefs.getString(KEY_LISTS_SORT, null) ?: return ListSort.SAVED_AT_DESC
            return runCatching { ListSort.valueOf(stored) }.getOrDefault(ListSort.SAVED_AT_DESC)
        }
        set(value) {
            if (!::prefs.isInitialized) return
            prefs.edit().putString(KEY_LISTS_SORT, value.name).apply()
        }

    /** Режим сортировки вкладки «Раскладки»; не задан — по дате сохранения (свежие сверху). */
    var foodPlansSort: FoodPlanSort
        get() {
            if (!::prefs.isInitialized) return FoodPlanSort.SAVED_AT_DESC
            val stored = prefs.getString(KEY_FOOD_PLANS_SORT, null)
                ?: return FoodPlanSort.SAVED_AT_DESC
            return runCatching { FoodPlanSort.valueOf(stored) }.getOrDefault(FoodPlanSort.SAVED_AT_DESC)
        }
        set(value) {
            if (!::prefs.isInitialized) return
            prefs.edit().putString(KEY_FOOD_PLANS_SORT, value.name).apply()
        }

    private fun defaultUnit(): WeightUnit =
        when (Locale.getDefault().country.uppercase(Locale.US)) {
            "US", "LR", "MM" -> WeightUnit.OUNCE
            else -> WeightUnit.GRAM
        }
}
