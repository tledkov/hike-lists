package io.github.tledkov.hikelists.ui.food

import android.app.Application
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewmodel.CreationExtras
import io.github.tledkov.hikelists.data.food.FoodCatalogRepository
import io.github.tledkov.hikelists.data.food.FoodPlanRepository
import io.github.tledkov.hikelists.data.food.MealRepository

class FoodViewModelFactory(
    private val app: Application,
    private val foodCatalogRepository: FoodCatalogRepository,
    private val mealRepository: MealRepository,
    private val foodPlanRepository: FoodPlanRepository,
) : ViewModelProvider.AndroidViewModelFactory() {

    override fun <T : ViewModel> create(modelClass: Class<T>, extras: CreationExtras): T {
        return create(modelClass)
    }

    override fun <T : ViewModel> create(modelClass: Class<T>): T {
        if (modelClass.isAssignableFrom(FoodViewModel::class.java)) {
            @Suppress("UNCHECKED_CAST")
            return FoodViewModel(app, foodCatalogRepository, mealRepository, foodPlanRepository) as T
        }
        throw IllegalArgumentException("Unknown ViewModel class")
    }
}
