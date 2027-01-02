package io.github.tledkov.hikelists.ui.food

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.LiveData
import androidx.lifecycle.MutableLiveData
import androidx.lifecycle.viewModelScope
import io.github.tledkov.hikelists.data.food.FoodCatalogRepository
import io.github.tledkov.hikelists.data.food.FoodPlanRepository
import io.github.tledkov.hikelists.domain.food.FoodPlan
import io.github.tledkov.hikelists.domain.food.FoodProduct
import io.github.tledkov.hikelists.domain.food.MealOption
import io.github.tledkov.hikelists.domain.food.MealType
import io.github.tledkov.hikelists.domain.food.PlanExtra
import io.github.tledkov.hikelists.domain.food.PlanSlot
import kotlinx.coroutines.launch

/**
 * Черновик редактора раскладки (паттерн EditListFragment): план + слоты +
 * «Общее на поход» живут в VM и пишутся одной транзакцией по Save.
 */
class FoodPlanEditorViewModel(
    app: Application,
    private val foodPlanRepository: FoodPlanRepository,
    private val foodCatalogRepository: FoodCatalogRepository,
) : AndroidViewModel(app) {

    private var draftLoaded = false
    private var draftId = -1

    private val _draftLd = MutableLiveData<FoodPlan?>()
    val draftLd: LiveData<FoodPlan?> = _draftLd

    fun loadDraft(planId: Int) {
        if (draftLoaded && draftId == planId) return
        draftLoaded = true
        draftId = planId
        viewModelScope.launch {
            _draftLd.value = if (planId == -1) {
                FoodPlan(id = 0, name = "", color = io.github.tledkov.hikelists.ui.common.ListColorPalette.random(), daysCount = 1)
            } else {
                foodPlanRepository.getById(planId)
            }
        }
    }

    private fun update(transform: (FoodPlan) -> FoodPlan) {
        _draftLd.value = _draftLd.value?.let(transform)
    }

    // --- Мета (EditFoodPlanMetaFragment)

    fun setDraftName(value: String) = update { it.copy(name = value) }

    fun setDraftDescription(value: String) = update { it.copy(description = value) }

    fun setDraftColor(value: Int) = update { it.copy(color = value) }

    fun setDraftDaysCount(value: Int) = update { it.copy(daysCount = value.coerceIn(1, 60)) }

    fun setDraftParticipantsCount(value: Int) = update { it.copy(participantsCount = value.coerceIn(1, 99)) }

    fun setDraftStartDate(epochDay: Long?) = update { it.copy(startDateEpochDay = epochDay) }

    /** Сколько дней с новым daysCount получат «отрезанные» слоты (для подтверждения). */
    fun droppedAssignedDays(newDaysCount: Int): Int =
        _draftLd.value?.slots?.count { it.dayNumber > newDaysCount } ?: 0

    // --- «Общее на поход»

    /** Добавление продуктов в extras: WEIGHT — 50 г, PIECE — 1 шт по умолчанию. */
    fun addExtras(products: List<FoodProduct>) {
        update { plan ->
            val existing = plan.extras.map { it.foodProductId }.toSet()
            val added = products.filter { it.id !in existing }
            if (added.isEmpty()) return@update plan
            var order = plan.extras.size
            plan.copy(extras = plan.extras + added.map { product ->
                PlanExtra(
                    foodProductId = product.id,
                    quantity = if (product.measureType == FoodProduct.MeasureType.WEIGHT) 50 else 1,
                    sortOrder = order++,
                )
            })
        }
    }

    fun setExtraQuantity(index: Int, quantity: Int) = update { plan ->
        val extras = plan.extras.toMutableList().also {
            if (index in it.indices) it[index] = it[index].copy(quantity = quantity)
        }
        plan.copy(extras = extras)
    }

    fun removeExtra(index: Int) = update { plan ->
        val extras = plan.extras.filterIndexed { i, _ -> i != index }
            .mapIndexed { order, extra -> extra.copy(sortOrder = order) }
        plan.copy(extras = extras)
    }

    // --- Слоты

    /** Новый пустой слот дня (тип приёма выбирает пользователь). */
    fun addSlot(dayNumber: Int, mealType: MealType) = update { plan ->
        val order = plan.slots.count { it.dayNumber == dayNumber }
        plan.copy(slots = plan.slots + PlanSlot(dayNumber = dayNumber, mealType = mealType, mealOptionId = null, sortOrder = order))
    }

    /** Индекс слота в плоском списке черновика (день + позиция внутри дня). */
    fun slotIndex(dayNumber: Int, slotOrder: Int): Int =
        _draftLd.value?.slots?.indexOfFirst { it.dayNumber == dayNumber && it.sortOrder == slotOrder } ?: -1

    fun assignOption(slotIndex: Int, optionId: Int?) = update { plan ->
        val slots = plan.slots.toMutableList().also {
            if (slotIndex in it.indices) it[slotIndex] = it[slotIndex].copy(mealOptionId = optionId)
        }
        plan.copy(slots = slots)
    }

    /** Удаление слота дня (перенумерация sortOrder внутри дня). */
    fun removeSlot(slotIndex: Int) = update { plan ->
        val removed = plan.slots.getOrNull(slotIndex) ?: return@update plan
        val rest = plan.slots.filterIndexed { i, _ -> i != slotIndex }
        var dayOrder = 0
        val renumbered = rest.map { slot ->
            if (slot.dayNumber == removed.dayNumber) slot.copy(sortOrder = dayOrder++) else slot
        }
        plan.copy(slots = renumbered)
    }

    /**
     * «Заполнить дни по шаблону»: выбранные варианты назначаются на все дни
     * (существующие слоты того же типа заменяются).
     */
    fun applyTemplate(
        breakfast: Int?, snack: Int?, lunch: Int?, dinner: Int?,
    ) = update { plan ->
        val template = mapOf(
            MealType.BREAKFAST to breakfast,
            MealType.SNACK to snack,
            MealType.LUNCH to lunch,
            MealType.DINNER to dinner,
        ).filterValues { it != null }

        if (template.isEmpty()) return@update plan

        val slots = plan.slots.toMutableList()
        for (day in 1..plan.daysCount) {
            template.forEach { (type, optionId) ->
                val existingIndex = slots.indexOfFirst { it.dayNumber == day && it.mealType == type }
                if (existingIndex >= 0) {
                    slots[existingIndex] = slots[existingIndex].copy(mealOptionId = optionId)
                } else {
                    val order = slots.count { it.dayNumber == day }
                    slots.add(PlanSlot(dayNumber = day, mealType = type, mealOptionId = optionId, sortOrder = order))
                }
            }
        }
        plan.copy(slots = slots.sortedWith(compareBy({ it.dayNumber }, { it.sortOrder })))
    }

    fun addDay() {
        update { it.copy(daysCount = (it.daysCount + 1).coerceAtMost(60)) }
    }

    /** Save: сохраняет и остаётся; id и savedAt пишутся в черновик, callback получает id. */
    fun saveDraft(onSaved: (Int) -> Unit = {}) {
        val draft = _draftLd.value ?: return
        viewModelScope.launch {
            val id = foodPlanRepository.savePlan(draft).toInt()
            val saved = foodPlanRepository.getById(id)
            draftId = id
            draftLoaded = true
            _draftLd.value = saved
            onSaved(id)
        }
    }

    fun deleteDraft() {
        val draft = _draftLd.value ?: return
        if (draft.id == 0) return
        viewModelScope.launch { foodPlanRepository.deletePlan(draft.id) }
    }

    fun resetDraft() {
        draftLoaded = false
        draftId = -1
        _draftLd.value = null
    }
}
