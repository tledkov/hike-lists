package io.github.tledkov.hikelists.ui.settings

import android.app.Application
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.createSavedStateHandle
import androidx.lifecycle.viewmodel.CreationExtras
import io.github.tledkov.hikelists.data.CategoryRepository
import io.github.tledkov.hikelists.data.InventoryItemRepository

class EditCategoriesViewModelFactory(
    private val app: Application,
    private val categoryRepository: CategoryRepository,
    private val inventoryItemRepository: InventoryItemRepository,
) : ViewModelProvider.AndroidViewModelFactory() {

    override fun <T : ViewModel> create(modelClass: Class<T>, extras: CreationExtras): T {
        return create(modelClass)
    }

    override fun <T : ViewModel> create(modelClass: Class<T>): T {
        if (modelClass.isAssignableFrom(EditCategoriesViewModel::class.java)) {
            @Suppress("UNCHECKED_CAST")
            return EditCategoriesViewModel(app, categoryRepository, inventoryItemRepository) as T
        }
        throw IllegalArgumentException("Unknown ViewModel class")
    }
}
