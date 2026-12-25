package io.github.tledkov.hikelists

import android.app.Application
import io.github.tledkov.hikelists.data.CategoryRepository
import io.github.tledkov.hikelists.data.CategoryRepositoryImpl
import io.github.tledkov.hikelists.data.InventoryItemRepository
import io.github.tledkov.hikelists.data.InventoryItemRepositoryImpl
import io.github.tledkov.hikelists.data.HikeListsDatabase
import io.github.tledkov.hikelists.data.InventoryListRepository
import io.github.tledkov.hikelists.data.InventoryListRepositoryImpl

class App : Application() {
    private lateinit var database: HikeListsDatabase

    lateinit var inventoryItemRepository: InventoryItemRepository
    lateinit var categoryRepository: CategoryRepository
    lateinit var inventoryListRepository: InventoryListRepository

    override fun onCreate() {
        super.onCreate()

        database = HikeListsDatabase.getInstance(applicationContext)

        categoryRepository = CategoryRepositoryImpl(database.categoryDao())

        inventoryItemRepository = InventoryItemRepositoryImpl(
            database.itemDao(),
            categoryRepository,
        )

        inventoryListRepository = InventoryListRepositoryImpl(
            database.itemListsDao(),
            database.relationItemToItemListsDao(),
            inventoryItemRepository,
        )
    }
}
