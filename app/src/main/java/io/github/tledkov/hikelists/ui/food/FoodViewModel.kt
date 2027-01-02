package io.github.tledkov.hikelists.ui.food

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.LiveData
import androidx.lifecycle.MediatorLiveData
import androidx.lifecycle.MutableLiveData
import androidx.lifecycle.asLiveData
import androidx.lifecycle.viewModelScope
import io.github.tledkov.hikelists.data.SettingsRepository
import io.github.tledkov.hikelists.data.food.FoodCatalogRepository
import io.github.tledkov.hikelists.data.food.FoodPlanRepository
import io.github.tledkov.hikelists.data.food.MealRepository
import io.github.tledkov.hikelists.data.food.ProductUsage
import io.github.tledkov.hikelists.domain.food.FoodGroup
import io.github.tledkov.hikelists.domain.food.FoodPlan
import io.github.tledkov.hikelists.domain.food.FoodPlanSort
import io.github.tledkov.hikelists.domain.food.FoodProduct
import io.github.tledkov.hikelists.domain.food.MealOption
import io.github.tledkov.hikelists.domain.food.MealType
import kotlinx.coroutines.launch

/**
 * Общий VM вкладки «Раскладка» (activity-scoped, как InventoryViewModel):
 * справочники, варианты меню и раскладки; снапшоты для адаптеров и расчётов.
 */
class FoodViewModel(
    private val app: Application,
    private val foodCatalogRepository: FoodCatalogRepository,
    private val mealRepository: MealRepository,
    private val foodPlanRepository: FoodPlanRepository,
) : AndroidViewModel(app) {

    val groupsLd: LiveData<List<FoodGroup>> = foodCatalogRepository.getAllGroups().asLiveData()
    val productsLd: LiveData<List<FoodProduct>> = foodCatalogRepository.getAllProducts().asLiveData()
    val optionsLd: LiveData<List<MealOption>> = mealRepository.getAllOptions().asLiveData()

    /** Список раскладок с сортировкой ([FoodPlanSort], persist в SettingsRepository). */
    val plansLd: MediatorLiveData<List<FoodPlan>> = MediatorLiveData()

    private val sourcePlansLd = foodPlanRepository.getAllPlans().asLiveData()
    private val _plansSortLd = MutableLiveData(SettingsRepository.foodPlansSort)
    val plansSortLd: LiveData<FoodPlanSort> = _plansSortLd

    init {
        plansLd.addSource(sourcePlansLd) { rebuildPlans() }
        plansLd.addSource(_plansSortLd) { rebuildPlans() }
        // Снапшоты для расчётов/адаптеров: собираем те же потоки, что и LiveData,
        // чтобы значения были живы независимо от того, какие фрагменты на экране.
        viewModelScope.launch {
            foodCatalogRepository.getAllProducts().collect { products = it }
        }
        viewModelScope.launch {
            foodCatalogRepository.getAllGroups().collect { groups = it }
        }
        viewModelScope.launch {
            mealRepository.getAllOptions().collect { options = it }
        }
    }

    /** Снапшоты для адаптеров/расчётов (обновляются наблюдателями фрагментов). */
    var groups: List<FoodGroup> = emptyList()
    var products: List<FoodProduct> = emptyList()
    var options: List<MealOption> = emptyList()
    var plans: List<FoodPlan> = emptyList()

    val productsById: Map<Int, FoodProduct> get() = products.associateBy { it.id }
    val groupsById: Map<Int, FoodGroup> get() = groups.associateBy { it.id }
    val optionsById: Map<Int, MealOption> get() = options.associateBy { it.id }

    /** Фильтр таба «Меню» по типу приёма; null — «Все». */
    private val mealFilterLd = MutableLiveData<MealType?>(null)
    val mealFilter: LiveData<MealType?> = mealFilterLd

    fun setMealFilter(type: MealType?) {
        if (mealFilterLd.value == type) return
        mealFilterLd.value = type
    }

    private fun rebuildPlans() {
        val source = sourcePlansLd.value ?: return
        plans = sortPlans(source, _plansSortLd.value ?: FoodPlanSort.SAVED_AT_DESC)
        plansLd.value = plans
    }

    private fun sortPlans(list: List<FoodPlan>, sort: FoodPlanSort): List<FoodPlan> = when (sort) {
        FoodPlanSort.NAME_ASC -> list.sortedWith(compareBy({ it.name.lowercase() }, { it.id }))
        FoodPlanSort.WEIGHT_ASC -> list.sortedWith(compareBy({ weightForSort(it) }, { it.id }))
        FoodPlanSort.WEIGHT_DESC -> list.sortedWith(compareByDescending<FoodPlan> { weightForSort(it) }.thenBy { it.id })
        FoodPlanSort.SAVED_AT_DESC -> list.sortedWith(compareByDescending<FoodPlan> { it.savedAt }.thenBy { it.id })
        FoodPlanSort.SAVED_AT_ASC -> list.sortedWith(compareBy<FoodPlan> { it.savedAt }.thenBy { it.id })
    }

    private fun weightForSort(plan: FoodPlan): Int =
        plan.perPersonGr(productsById, optionsById)

    fun setPlansSort(sort: FoodPlanSort) {
        if (_plansSortLd.value == sort) return
        _plansSortLd.value = sort
        SettingsRepository.foodPlansSort = sort
    }

    // --- Типы продуктов

    fun upsertGroup(group: FoodGroup) {
        viewModelScope.launch { foodCatalogRepository.upsertGroup(group) }
    }

    /** Ручной порядок справочника после drag (пишется сразу, без черновика). */
    fun reorderGroups(ids: List<Int>) {
        viewModelScope.launch { foodCatalogRepository.reorderGroups(ids) }
    }

    fun deleteGroup(groupId: Int) {
        viewModelScope.launch { foodCatalogRepository.deleteGroup(groupId) }
    }

    fun upsertProduct(product: FoodProduct) {
        viewModelScope.launch { foodCatalogRepository.upsertProduct(product) }
    }

    fun productUsage(productId: Int, onResult: (ProductUsage) -> Unit) {
        viewModelScope.launch { onResult(foodCatalogRepository.productUsage(productId)) }
    }

    /** Каскадное удаление продукта (после подтверждения); чистит меню и «Общее на поход». */
    fun deleteProduct(productId: Int) {
        viewModelScope.launch { foodCatalogRepository.deleteProduct(productId) }
    }

    // --- Варианты меню

    fun slotUsage(optionId: Int, onResult: (Int) -> Unit) {
        viewModelScope.launch { onResult(mealRepository.slotUsage(optionId)) }
    }

    fun deleteOption(optionId: Int) {
        viewModelScope.launch { mealRepository.deleteOption(optionId) }
    }

    fun duplicateOption(optionId: Int) {
        viewModelScope.launch { mealRepository.duplicateOption(optionId) }
    }

    // --- Раскладки

    fun deletePlan(planId: Int) {
        viewModelScope.launch { foodPlanRepository.deletePlan(planId) }
    }

    fun duplicatePlan(planId: Int) {
        viewModelScope.launch { foodPlanRepository.duplicatePlan(planId) }
    }
}
