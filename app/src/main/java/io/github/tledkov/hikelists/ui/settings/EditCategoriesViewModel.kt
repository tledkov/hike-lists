package io.github.tledkov.hikelists.ui.settings

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.LiveData
import androidx.lifecycle.asLiveData
import androidx.lifecycle.viewModelScope
import io.github.tledkov.hikelists.data.CategoryRepository
import io.github.tledkov.hikelists.data.InventoryItemRepository
import io.github.tledkov.hikelists.domain.Category
import kotlinx.coroutines.launch

class EditCategoriesViewModel(
    app: Application,
    private val categoryRepository: CategoryRepository,
    private val inventoryItemRepository: InventoryItemRepository,
) : AndroidViewModel(app) {

    val categoriesLd: LiveData<List<Category>> = categoryRepository.getAllCategories().asLiveData()

    fun upsert(category: Category) {
        viewModelScope.launch {
            categoryRepository.upsert(category)
        }
    }

    /** Ручной порядок справочника после drag (пишется сразу, без черновика). */
    fun reorder(ids: List<Int>) {
        viewModelScope.launch {
            categoryRepository.reorder(ids)
        }
    }

    /**
     * Удаляет категорию; предметы остаются в инвентаре «без категории»
     * (categoryId = null) — правило Q4, вариант (b).
     */
    fun delete(categoryId: Int) {
        viewModelScope.launch {
            inventoryItemRepository.clearCategory(categoryId)
            categoryRepository.deleteById(categoryId)
        }
    }
}
