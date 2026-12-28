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

class App : Application() {
    private lateinit var database: HikeListsDatabase

    lateinit var inventoryItemRepository: InventoryItemRepository
    lateinit var categoryRepository: CategoryRepository
    lateinit var inventoryListRepository: InventoryListRepository
    lateinit var backupRepository: BackupRepository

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
    }
}
