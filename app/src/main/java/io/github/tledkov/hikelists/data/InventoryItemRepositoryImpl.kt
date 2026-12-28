package io.github.tledkov.hikelists.data

import androidx.room.withTransaction
import io.github.tledkov.hikelists.data.entity.ItemEntity
import io.github.tledkov.hikelists.domain.Category
import io.github.tledkov.hikelists.domain.InventoryItem
import io.github.tledkov.hikelists.domain.Weight
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map

class InventoryItemRepositoryImpl(
    private val db: HikeListsDatabase,
    private val itemDao: ItemDao,
    private val categoryRepository: CategoryRepository,
    private val relationItemToItemListsDao: RelationItemToItemListsDao,
) : InventoryItemRepository {

    // Категории читаем реактивно: карта id->Category обновляется при любом
    // изменении справочника категорий, поэтому "заморозки" на старте нет.
    private val categoriesById: Flow<Map<Int, Category>> =
        categoryRepository.getAllCategories().map { categories ->
            categories.associateBy { it.id }
        }

    override suspend fun upsert(item: InventoryItem) {
        itemDao.upsert(convert(item))
    }

    override suspend fun getById(id: Int): InventoryItem? {
        val entity = itemDao.getById(id) ?: return null
        val categoryId = entity.categoryId ?: return convert(entity, emptyMap())
        val category = categoryRepository.getById(categoryId) ?: return convert(entity, emptyMap())
        return convert(entity, mapOf(categoryId to category))
    }

    override suspend fun delete(id: Int) {
        // Удаляем и предмет, и его связи со списками, иначе в таблице
        // relation_item_to_items_list остаются "сироты": список их не показывает,
        // но бэкап с такой связью не проходит валидацию при restore.
        relationItemToItemListsDao.deleteByItemId(id)
        itemDao.deleteById(id)
    }

    override suspend fun deleteItems(ids: List<Int>) {
        if (ids.isEmpty()) return
        // Одна транзакция: та же защита от «сирот» в relation_item_to_items_list,
        // что и у одиночного delete, но сразу для всех выбранных предметов.
        db.withTransaction {
            relationItemToItemListsDao.deleteByItemIds(ids)
            itemDao.deleteByIds(ids)
        }
    }

    override suspend fun recategorizeItems(ids: List<Int>, categoryId: Int?) {
        if (ids.isEmpty()) return
        itemDao.updateCategoryIds(ids, categoryId)
    }

    override suspend fun clearCategory(categoryId: Int) {
        itemDao.detachCategory(categoryId)
    }

    override fun getAllItems(): Flow<List<InventoryItem>> {
        return combine(itemDao.getAllItems(), categoriesById) { items, categoriesById ->
            items.map { convert(it, categoriesById) }
        }
    }

    private fun convert(item: ItemEntity, categoriesById: Map<Int, Category>): InventoryItem =
        InventoryItem(
            item.id,
            category = item.categoryId?.let(categoriesById::get),
            Weight.from(item.weightGr),
            item.name,
            item.description,
            ""
        )

    private fun convert(item: InventoryItem): ItemEntity =
        ItemEntity(
            item.id,
            item.category?.id,
            item.weight.value(),
            item.name,
            item.description,
            ""
        )
}
