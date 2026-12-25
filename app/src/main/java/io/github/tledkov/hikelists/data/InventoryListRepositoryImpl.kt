package io.github.tledkov.hikelists.data

import io.github.tledkov.hikelists.data.entity.ItemsListEntity
import io.github.tledkov.hikelists.data.entity.RelationItemToItemsListEntity
import io.github.tledkov.hikelists.domain.InventoryList
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first

class InventoryListRepositoryImpl(
    private val itemListsDao: ItemListsDao,
    private val relationItemToItemListsDao: RelationItemToItemListsDao,
    private val inventoryItemRepository: InventoryItemRepository,
) : InventoryListRepository {

    override suspend fun upsert(inventoryList: InventoryList): Long {
        var listId = itemListsDao.upsert(
            ItemsListEntity(
                id = inventoryList.id,
                name = inventoryList.name,
                description = inventoryList.description,
                color = inventoryList.color,
            )
        )

        if (listId == -1L) {
            listId = inventoryList.id.toLong()
        }

        // Удаляем старые связи и создаем новые
        relationItemToItemListsDao.deleteByListId(listId.toInt())
        inventoryList.items.forEach { usedItem ->
            relationItemToItemListsDao.upsert(
                RelationItemToItemsListEntity(
                    id = 0,
                    listId = listId.toInt(),
                    itemId = usedItem.item.id,
                    count = usedItem.count,
                    checked = usedItem.checked
                )
            )
        }

        return listId
    }

    override suspend fun delete(inventoryList: InventoryList) {
        deleteById(inventoryList.id)
    }

    override suspend fun deleteById(id: Int) {
        // Удаляем и сам список, и его связи с предметами, иначе в таблице
        // relation_item_to_items_list остаются "сироты".
        relationItemToItemListsDao.deleteByListId(id)
        itemListsDao.deleteById(id)
    }

    override suspend fun getById(id: Int): InventoryList? {
        return getAllInventoryLists().first().find { it.id == id }
    }

    override fun getAllInventoryLists(): Flow<List<InventoryList>> {
        return combine(
            itemListsDao.getAllItemsLists(),
            relationItemToItemListsDao.getAllItemsLists(),
            inventoryItemRepository.getAllItems(),
        ) { lists, relations, items ->
            val itemsById = items.associateBy { it.id }

            val usedItemsByListId: Map<Int, List<InventoryList.UsedItem>> = relations
                .mapNotNull { relation ->
                    itemsById[relation.itemId]?.let { item ->
                        relation.listId to InventoryList.UsedItem(
                            item = item,
                            count = relation.count,
                            checked = relation.checked,
                        )
                    }
                }
                .groupBy({ (listId, _) -> listId }, { (_, usedItem) -> usedItem })

            lists.map { listEntity ->
                InventoryList(
                    id = listEntity.id,
                    name = listEntity.name,
                    description = listEntity.description,
                    items = usedItemsByListId[listEntity.id].orEmpty(),
                    color = listEntity.color,
                )
            }
        }
    }
}
