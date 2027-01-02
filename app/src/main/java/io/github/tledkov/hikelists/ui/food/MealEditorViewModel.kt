package io.github.tledkov.hikelists.ui.food

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.LiveData
import androidx.lifecycle.MutableLiveData
import androidx.lifecycle.viewModelScope
import io.github.tledkov.hikelists.data.food.FoodCatalogRepository
import io.github.tledkov.hikelists.data.food.MealRepository
import io.github.tledkov.hikelists.domain.food.FoodProduct
import io.github.tledkov.hikelists.domain.food.MealIngredient
import io.github.tledkov.hikelists.domain.food.MealOption
import io.github.tledkov.hikelists.domain.food.MealType
import kotlinx.coroutines.launch

/**
 * Черновик редактора варианта меню — тот же паттерн, что у списка: правки
 * живут в VM и пишутся по кнопке Save (выход по Back — отмена). loadDraft
 * пропускается для уже загруженного id (возврат из пикера/поворот).
 */
class MealEditorViewModel(
    app: Application,
    private val mealRepository: MealRepository,
    private val foodCatalogRepository: FoodCatalogRepository,
) : AndroidViewModel(app) {

    private var draftLoaded = false
    private var draftId = -1

    private val _draftLd = MutableLiveData<MealOption?>()
    val draftLd: LiveData<MealOption?> = _draftLd

    fun loadDraft(optionId: Int) {
        if (draftLoaded && draftId == optionId) return
        draftLoaded = true
        draftId = optionId
        viewModelScope.launch {
            _draftLd.value = if (optionId == -1) {
                MealOption(id = 0, name = "", mealType = MealType.DINNER)
            } else {
                mealRepository.getById(optionId)
            }
        }
    }

    fun setDraftName(name: String) {
        val draft = _draftLd.value ?: return
        _draftLd.value = draft.copy(name = name)
    }

    fun setDraftMealType(type: MealType) {
        val draft = _draftLd.value ?: return
        _draftLd.value = draft.copy(mealType = type)
    }

    fun setDraftDescription(description: String) {
        val draft = _draftLd.value ?: return
        _draftLd.value = draft.copy(description = description)
    }

    /** Добавление продуктов из пикера: WEIGHT — 100 г, PIECE — 1 шт по умолчанию. */
    fun applyProductSelection(products: List<FoodProduct>) {
        val draft = _draftLd.value ?: return
        val existingIds = draft.ingredients.map { it.foodProductId }.toSet()
        val added = products.filter { it.id !in existingIds }
        if (added.isEmpty()) return
        var order = draft.ingredients.size
        val newIngredients = draft.ingredients + added.map { product ->
            MealIngredient(
                foodProductId = product.id,
                quantity = if (product.measureType == FoodProduct.MeasureType.WEIGHT) 100 else 1,
                sortOrder = order++,
            )
        }
        _draftLd.value = draft.copy(ingredients = newIngredients)
    }

    fun setIngredientQuantity(index: Int, quantity: Int) {
        val draft = _draftLd.value ?: return
        val ingredients = draft.ingredients.toMutableList()
        if (index !in ingredients.indices) return
        ingredients[index] = ingredients[index].copy(quantity = quantity)
        _draftLd.value = draft.copy(ingredients = ingredients)
    }

    /** Удаление ингредиентов по позициям (CAB). */
    fun removeIngredients(indices: List<Int>) {
        val draft = _draftLd.value ?: return
        val ingredients = draft.ingredients.filterIndexed { index, _ -> index !in indices }
            .mapIndexed { order, ing -> ing.copy(sortOrder = order) }
        _draftLd.value = draft.copy(ingredients = ingredients)
    }

    /** Save: сохраняет и остаётся (Toast во фрагменте); id пишется в черновик. */
    fun saveDraft(name: String) {
        val draft = _draftLd.value ?: return
        viewModelScope.launch {
            val id = mealRepository.saveOption(draft.copy(name = name.trim())).toInt()
            val saved = mealRepository.getById(id)
            draftId = id
            draftLoaded = true
            _draftLd.value = saved
        }
    }

    fun deleteDraft() {
        val draft = _draftLd.value ?: return
        if (draft.id == 0) return
        viewModelScope.launch { mealRepository.deleteOption(draft.id) }
    }

    fun resetDraft() {
        draftLoaded = false
        draftId = -1
        _draftLd.value = null
    }
}
