package io.github.tledkov.hikelists.data.food

import io.github.tledkov.hikelists.domain.food.MealOption
import kotlinx.coroutines.flow.Flow

/** Варианты меню (переиспользуемые блюда) и их ингредиенты. */
interface MealRepository {

    /** Все варианты с ингредиентами; ингредиенты в порядке sortOrder. */
    fun getAllOptions(): Flow<List<MealOption>>

    suspend fun getById(optionId: Int): MealOption?

    /**
     * Сохранение варианта (upsert) с полной заменой состава ингредиентов,
     * одной транзакцией; штампует savedAt.
     */
    suspend fun saveOption(option: MealOption): Long

    /**
     * Каскадное удаление варианта (Q4): ингредиенты и слоты раскладок, где он
     * назначен, — одной транзакцией (внешних ключей нет, грабля 14).
     */
    suspend fun deleteOption(optionId: Int)

    /** Глубокая копия «X (копия)»: вариант + ингредиенты, savedAt = сейчас. */
    suspend fun duplicateOption(optionId: Int): Long

    /** Сколько слотов раскладок назначили вариант (для диалога удаления). */
    suspend fun slotUsage(optionId: Int): Int
}
