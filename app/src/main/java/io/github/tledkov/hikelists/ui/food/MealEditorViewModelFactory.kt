package io.github.tledkov.hikelists.ui.food

import android.app.Application
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewmodel.CreationExtras
import io.github.tledkov.hikelists.data.food.FoodCatalogRepository
import io.github.tledkov.hikelists.data.food.MealRepository

class MealEditorViewModelFactory(
    private val app: Application,
    private val mealRepository: MealRepository,
    private val foodCatalogRepository: FoodCatalogRepository,
) : ViewModelProvider.AndroidViewModelFactory() {

    override fun <T : ViewModel> create(modelClass: Class<T>, extras: CreationExtras): T {
        return create(modelClass)
    }

    override fun <T : ViewModel> create(modelClass: Class<T>): T {
        if (modelClass.isAssignableFrom(MealEditorViewModel::class.java)) {
            @Suppress("UNCHECKED_CAST")
            return MealEditorViewModel(app, mealRepository, foodCatalogRepository) as T
        }
        throw IllegalArgumentException("Unknown ViewModel class")
    }
}
