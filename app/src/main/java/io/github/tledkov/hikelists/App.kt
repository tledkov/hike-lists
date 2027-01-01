package io.github.tledkov.hikelists

import android.app.Application
import io.github.tledkov.hikelists.data.CategoryRepository
import io.github.tledkov.hikelists.data.CategoryRepositoryImpl
import io.github.tledkov.hikelists.data.InventoryItemRepository
import io.github.tledkov.hikelists.data.InventoryItemRepositoryImpl
import io.github.tledkov.hikelists.data.HikeListsDatabase
import io.github.tledkov.hikelists.data.InventoryListRepository
import io.github.tledkov.hikelists.data.InventoryListRepositoryImpl
import io.github.tledkov.hikelists.data.SettingsRepository
import io.github.tledkov.hikelists.data.backup.BackupRepository
import io.github.tledkov.hikelists.data.food.FoodCatalogRepository
import io.github.tledkov.hikelists.data.food.FoodCatalogRepositoryImpl
import io.github.tledkov.hikelists.data.food.FoodPlanRepository
import io.github.tledkov.hikelists.data.food.FoodPlanRepositoryImpl
import io.github.tledkov.hikelists.data.food.MealRepository
import io.github.tledkov.hikelists.data.food.MealRepositoryImpl

class App : Application() {
    private lateinit var database: HikeListsDatabase

    lateinit var inventoryItemRepository: InventoryItemRepository
    lateinit var categoryRepository: CategoryRepository
    lateinit var inventoryListRepository: InventoryListRepository
    lateinit var backupRepository: BackupRepository
    lateinit var foodCatalogRepository: FoodCatalogRepository
    lateinit var mealRepository: MealRepository
    lateinit var foodPlanRepository: FoodPlanRepository

    override fun onCreate() {
        super.onCreate()

        database = HikeListsDatabase.getInstance(applicationContext)

        SettingsRepository.init(applicationContext)

        categoryRepository = CategoryRepositoryImpl(database.categoryDao())

        inventoryItemRepository = InventoryItemRepositoryImpl(
            database,
            database.itemDao(),
            categoryRepository,
            database.relationItemToItemListsDao(),
        )

        inventoryListRepository = InventoryListRepositoryImpl(
            database,
            database.itemListsDao(),
            database.relationItemToItemListsDao(),
            inventoryItemRepository,
        )

        backupRepository = BackupRepository(applicationContext, database)

        foodCatalogRepository = FoodCatalogRepositoryImpl(
            database,
            database.foodGroupDao(),
            database.foodProductDao(),
            database.mealOptionDao(),
            database.foodPlanDao(),
        )

        mealRepository = MealRepositoryImpl(
            database,
            database.mealOptionDao(),
            database.foodPlanDao(),
        )

        foodPlanRepository = FoodPlanRepositoryImpl(
            database,
            database.foodPlanDao(),
        )
    }
}
