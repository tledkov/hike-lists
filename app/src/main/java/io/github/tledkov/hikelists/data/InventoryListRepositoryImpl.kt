package io.github.tledkov.hikelists.data

import androidx.room.withTransaction
import io.github.tledkov.hikelists.data.entity.ItemsListEntity
import io.github.tledkov.hikelists.data.entity.RelationItemToItemsListEntity
import io.github.tledkov.hikelists.domain.InventoryList
import io.github.tledkov.hikelists.domain.ListTree
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map

class InventoryListRepositoryImpl(
    private val db: HikeListsDatabase,
    private val itemListsDao: ItemListsDao,
    private val relationItemToItemListsDao: RelationItemToItemListsDao,
    private val inventoryItemRepository: InventoryItemRepository,
) : InventoryListRepository {

    override suspend fun upsert(inventoryList: InventoryList): Long {
        var listId = itemListsDao.upsert(toEntity(inventoryList))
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

    /**
     * Сохранение дерева редактора: сам список (savedAt — сейчас, связи
     * переписываются из черновика) + предметы изменённых подсписков —
     * одной транзакцией, чтобы подсписки не остались без списка при сбое.
     */
    override suspend fun saveTree(
        draft: InventoryList,
        sublistItems: List<Pair<Int, List<InventoryList.UsedItem>>>,
    ): Long {
        return db.withTransaction {
            val listId = upsert(draft)
            sublistItems.forEach { (sublistId, items) ->
                relationItemToItemListsDao.deleteByListId(sublistId)
                items.forEach { usedItem ->
                    relationItemToItemListsDao.upsert(
                        RelationItemToItemsListEntity(
                            id = 0,
                            listId = sublistId,
                            itemId = usedItem.item.id,
                            count = usedItem.count,
                            checked = usedItem.checked,
                        )
                    )
                }
            }
            listId
        }
    }

    override suspend fun delete(inventoryList: InventoryList) {
        deleteById(inventoryList.id)
    }

    override suspend fun deleteById(id: Int) {
        // Каскад по поддереву (фаза 9): без этого подсписки удалённого списка
        // оставались бы «сиротами» и всплывали в корне. Связи с предметами
        // тоже удаляются — иначе в relation останутся «сироты».
        val all = snapshotLists()
        val target = all.firstOrNull { it.id == id } ?: return
        val chain = ListTree.chainOf(target)
        val ids = all
            .filter { it.id == id || it.path == chain || it.path.startsWith("$chain/") }
            .map { it.id }
        db.withTransaction {
            relationItemToItemListsDao.deleteByListIds(ids)
            itemListsDao.deleteByIds(ids)
        }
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
                toList(listEntity, usedItemsByListId[listEntity.id].orEmpty())
            }
        }
    }

    override fun observeById(id: Int): Flow<InventoryList?> =
        getAllInventoryLists().map { lists -> lists.find { it.id == id } }

    override suspend fun setItemChecked(listId: Int, itemId: Int, checked: Boolean) {
        relationItemToItemListsDao.setChecked(listId, itemId, checked)
    }

    override suspend fun setAllChecked(listId: Int, checked: Boolean) {
        relationItemToItemListsDao.setAllChecked(listId, checked)
    }

    /** Списки без предметов — для операций над путями (свайпы, дубликат). */
    private suspend fun snapshotLists(): List<InventoryList> =
        itemListsDao.getAllSnapshot().map { toList(it, emptyList()) }

    /**
     * Свайп вправо: список становится подсписком [parentId] (семантика
     * аутлайнера — цель выбирает экран списков). Переписывает path всего
     * переносимого поддерева. No-op, если цель внутри переносимого.
     */
    override suspend fun moveUnder(id: Int, parentId: Int) {
        val all = snapshotLists()
        val x = all.firstOrNull { it.id == id } ?: return
        val parent = all.firstOrNull { it.id == parentId } ?: return
        val moves = ListTree.reparentedPaths(x, all, parent) ?: return
        db.withTransaction {
            moves.forEach { (listId, path) -> itemListsDao.updatePath(listId, path) }
        }
    }

    /**
     * Свайп влево: список поднимается на уровень родителя (становится его
     * соседом), поддерево едет с ним. Корень — no-op; сирота становится корнем.
     */
    override suspend fun promote(id: Int) {
        val all = snapshotLists()
        val x = all.firstOrNull { it.id == id } ?: return
        val newPath = ListTree.promotedPath(x, all) ?: return
        val oldChain = ListTree.chainOf(x)
        val newChain = if (newPath.isEmpty()) "$id" else "$newPath/$id"
        val moves = mutableMapOf(id to newPath)
        all
            .filter { it.id != id && (it.path == oldChain || it.path.startsWith("$oldChain/")) }
            .forEach { descendant ->
                moves[descendant.id] = newChain + descendant.path.removePrefix(oldChain)
            }
        db.withTransaction {
            moves.forEach { (listId, path) -> itemListsDao.updatePath(listId, path) }
        }
    }

    /**
     * Глубокий дубликат (Q3 → a): копия списка со всеми подсписками — структура,
     * предметы, количества, отметки, цвета, целевые веса. Корень копии — сосед
     * источника (тот же path), имя задаёт вызывающий (суффикс «(копия)»),
     * savedAt корня — сейчас (копия сверху), у подсписков — как у источника.
     * @return id копии корня или -1, если источник не найден.
     */
    override suspend fun duplicateDeep(sourceId: Int, rootName: String): Long {
        val entities = itemListsDao.getAllSnapshot()
        val all = entities.map { toList(it, emptyList()) }
        val subtree = ListTree.subtreeOf(all, sourceId) ?: return -1L
        val relationsByListId = relationItemToItemListsDao.getAllSnapshot().groupBy { it.listId }

        return db.withTransaction {
            var newRootId = -1L
            // DFS: родитель всегда раньше ребёнка.
            val idMap = mutableMapOf<Int, Int>()
            val pathByNewId = mutableMapOf<Int, String>()
            subtree.forEach { node ->
                val source = entities.first { it.id == node.list.id }
                val newPath = when (node.depth) {
                    0 -> source.path
                    else -> {
                        // Путь = цепочка нового родителя (родитель уже скопирован).
                        val oldParentId = source.path.substringAfterLast('/').toInt()
                        val newParentId = idMap.getValue(oldParentId)
                        val newParentPath = pathByNewId.getValue(newParentId)
                        if (newParentPath.isEmpty()) "$newParentId" else "$newParentPath/$newParentId"
                    }
                }
                val newName = if (node.depth == 0) rootName else source.name
                val newId = itemListsDao.upsert(
                    source.copy(
                        id = 0,
                        name = newName,
                        // savedAt корня — сейчас (наверх), подсписки — как было.
                        savedAt = if (node.depth == 0) System.currentTimeMillis() else source.savedAt,
                        path = newPath,
                    )
                ).toInt()
                idMap[source.id] = newId
                pathByNewId[newId] = newPath
                if (node.depth == 0) newRootId = newId.toLong()

                relationsByListId[source.id].orEmpty().forEach { relation ->
                    relationItemToItemListsDao.upsert(
                        relation.copy(id = 0, listId = newId)
                    )
                }
            }
            newRootId
        }
    }

    private fun toList(entity: ItemsListEntity, items: List<InventoryList.UsedItem>) =
        InventoryList(
            id = entity.id,
            name = entity.name,
            description = entity.description,
            items = items,
            color = entity.color,
            savedAt = entity.savedAt,
            targetGr = entity.targetGr,
            path = entity.path,
        )

    private fun toEntity(list: InventoryList) = ItemsListEntity(
        id = list.id,
        name = list.name,
        description = list.description,
        color = list.color,
        savedAt = System.currentTimeMillis(),
        targetGr = list.targetGr,
        path = list.path,
    )
}
