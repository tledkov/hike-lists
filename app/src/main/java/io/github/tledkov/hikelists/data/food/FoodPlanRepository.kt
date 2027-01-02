package io.github.tledkov.hikelists.data.food

import io.github.tledkov.hikelists.domain.food.FoodPlan
import kotlinx.coroutines.flow.Flow

/** Раскладки питания: план + слоты по дням + «Общее на поход». */
interface FoodPlanRepository {

    /** Все раскладки с составом; свежесохранённые сверху. */
    fun getAllPlans(): Flow<List<FoodPlan>>

    suspend fun getById(planId: Int): FoodPlan?

    /**
     * Сохранение раскладки «деревом» (паттерн EditListFragment): upsert плана с
     * полной заменой слотов и «Общего на поход» одной транзакцией; штампует savedAt.
     */
    suspend fun savePlan(plan: FoodPlan): Long

    /** Каскадное удаление: план + его слоты и extras, одной транзакцией. */
    suspend fun deletePlan(planId: Int)

    /** Глубокая копия «X (копия)»: план + слоты + extras, savedAt = сейчас. */
    suspend fun duplicatePlan(planId: Int): Long

    /**
     * Мост в «Списки» (Q2): добавляет раскладку в список снаряжения одной
     * позицией [itemName] с весом раскладки на группу; позиция с тем же именем
     * в списке обновляется весом. [foodCategoryId] — первая категория с
     * флагом «Еда» (null — без категории).
     * @return true — существующая позиция обновлена, false — добавлена новая.
     */
    suspend fun addToInventoryList(
        planId: Int,
        listId: Int,
        itemName: String,
        foodCategoryId: Int?,
    ): Boolean
}
