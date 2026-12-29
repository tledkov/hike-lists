package io.github.tledkov.hikelists.data

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import io.github.tledkov.hikelists.data.entity.ItemEntity
import io.github.tledkov.hikelists.data.entity.ItemsListEntity
import io.github.tledkov.hikelists.domain.InventoryItem
import io.github.tledkov.hikelists.domain.InventoryList
import io.github.tledkov.hikelists.domain.ListTree
import io.github.tledkov.hikelists.domain.Weight
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * Порядок списков (по времени сохранения), штамп времени при upsert и отметки
 * чеклиста — на in-memory Room.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class InventoryListRepositoryTest {

    private lateinit var context: Context
    private lateinit var db: HikeListsDatabase
    private lateinit var repo: InventoryListRepositoryImpl

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        db = Room.inMemoryDatabaseBuilder(context, HikeListsDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        repo = InventoryListRepositoryImpl(
            db,
            db.itemListsDao(),
            db.relationItemToItemListsDao(),
            InventoryItemRepositoryImpl(
                db,
                db.itemDao(),
                CategoryRepositoryImpl(db.categoryDao()),
                db.relationItemToItemListsDao(),
            ),
        )
    }

    @After
    fun tearDown() {
        db.close()
    }

    @Test
    fun `lists come newest saved first and ties fall back to id`() = runBlocking {
        db.itemListsDao().upsert(ItemsListEntity(1, "older", "", 0, savedAt = 100))
        db.itemListsDao().upsert(ItemsListEntity(2, "newest", "", 0, savedAt = 300))
        db.itemListsDao().upsert(ItemsListEntity(3, "legacy", "", 0, savedAt = 0))
        db.itemListsDao().upsert(ItemsListEntity(4, "middle", "", 0, savedAt = 200))

        val names = repo.getAllInventoryLists().first().map { it.name }
        assertEquals(listOf("newest", "middle", "older", "legacy"), names)
    }

    @Test
    fun `upsert stamps savedAt and moves it forward on the next save`() = runBlocking {
        val before = System.currentTimeMillis()
        val id = repo.upsert(list("A"))
        val first = repo.getById(id.toInt())!!.savedAt
        assertTrue(first in before..System.currentTimeMillis())

        Thread.sleep(5)
        repo.upsert(list("A", id = id.toInt()))
        val second = repo.getById(id.toInt())!!.savedAt
        assertTrue(second > first)
    }

    @Test
    fun `target weight survives save and can be updated or removed`() = runBlocking {
        val id = repo.upsert(list("A", targetGr = 20_000)).toInt()
        assertEquals(20_000, repo.getById(id)!!.targetGr)

        repo.upsert(list("A", id = id, targetGr = 9_000))
        assertEquals(9_000, repo.getById(id)!!.targetGr)

        repo.upsert(list("A", id = id, targetGr = null))
        assertNull(repo.getById(id)!!.targetGr)
    }

    // --- Иерархия: переносы планами ListTree, глубокий дубликат, сохранение дерева.

    private fun item(id: Int, w: Int = 100) = InventoryItem(id = id, weight = Weight(w), name = "i$id")

    /** Перенос списка под родителя через план ListTree — как экран «Списки». */
    private suspend fun moveUnder(id: Int, parentId: Int) {
        val all = repo.getAllInventoryLists().first()
        val rows = ListTree.flatten(ListTree.of(all))
        val plan = ListTree.movePlan(rows, id, parentId, all) ?: return
        repo.applyTreeOrder(plan.paths, plan.manualOrders)
    }

    /** Перенос списка в корень («Верхний уровень» диалога перемещения). */
    private suspend fun moveToRoot(id: Int) {
        val all = repo.getAllInventoryLists().first()
        val rows = ListTree.flatten(ListTree.of(all))
        val plan = ListTree.movePlan(rows, id, null, all) ?: return
        repo.applyTreeOrder(plan.paths, plan.manualOrders)
    }

    @Test
    fun `move under rewrites the path of the whole subtree`() = runBlocking {
        val bag = repo.upsert(list("Bag", id = 0)).toInt()
        val backpack = repo.upsert(list("Backpack", id = 0)).toInt()
        val other = repo.upsert(list("Other", id = 0)).toInt()

        moveUnder(backpack, bag)
        var all = repo.getAllInventoryLists().first()
        assertEquals("", all.first { it.id == bag }.path)
        assertEquals("$bag", all.first { it.id == backpack }.path)
        assertEquals("", all.first { it.id == other }.path)

        // Перенос «Other» под «Backpack»: родитель уже не корень — путь «Bag/Backpack».
        moveUnder(other, backpack)
        all = repo.getAllInventoryLists().first()
        assertEquals("$bag/$backpack", all.first { it.id == other }.path)
    }

    @Test
    fun `move to root lifts the subtree with it`() = runBlocking {
        val root = repo.upsert(list("Root")).toInt()
        val child = repo.upsert(list("Child")).toInt()
        val grand = repo.upsert(list("Grand")).toInt()

        moveUnder(child, root)
        moveUnder(grand, child)
        moveToRoot(child) // «Child» в корень — внук едет вместе с ним

        val all = repo.getAllInventoryLists().first()
        assertEquals("", all.first { it.id == child }.path)
        assertEquals("$child", all.first { it.id == grand }.path)
        assertEquals("", all.first { it.id == root }.path) // сосед не тронут
    }

    @Test
    fun `move under own descendant is refused`() = runBlocking {
        val a = repo.upsert(list("A")).toInt()
        val b = repo.upsert(list("B")).toInt()
        moveUnder(b, a)

        moveUnder(a, b) // «A» под собственного ребёнка «B»

        val all = repo.getAllInventoryLists().first()
        assertEquals("", all.first { it.id == a }.path) // не тронут
    }

    @Test
    fun `new list is inserted last in manual order`() = runBlocking {
        repo.upsert(list("A"))
        repo.upsert(list("B"))

        val all = repo.getAllInventoryLists().first()
        assertEquals(0, all.first { it.name == "A" }.manualOrder)
        assertEquals(1, all.first { it.name == "B" }.manualOrder)
    }

    @Test
    fun `duplicateDeep copies the structure items and marks`() = runBlocking {
        val items = listOf(item(1, 500), item(2, 300))
        val bag = repo.upsert(
            InventoryList(0, "Bag", "", items.map { InventoryList.UsedItem(it, 1, false) }, 0, targetGr = 20_000)
        ).toInt()
        val backpack = repo.upsert(list("Backpack")).toInt()
        moveUnder(backpack, bag)
        db.relationItemToItemListsDao().upsert(
            io.github.tledkov.hikelists.data.entity.RelationItemToItemsListEntity(0, 1, backpack, 2, true)
        )

        val copyId = repo.duplicateDeep(bag, "Bag (copy)").toInt()
        assertTrue(copyId > 0 && copyId != bag)

        val all = repo.getAllInventoryLists().first()
        val copy = all.first { it.id == copyId }
        val copyChild = all.first { it.path == "$copyId" }
        assertEquals("Bag (copy)", copy.name)
        assertEquals("", copy.path)                       // сосед источника
        assertEquals(20_000, copy.targetGr)              // лимит скопирован
        assertEquals("Backpack", copyChild.name)         // структура скопирована
        val allRelations = db.relationItemToItemListsDao().getAllSnapshot()
        // Два предмета корня + один предмет подсписка (×2, отмечен).
        assertEquals(2, allRelations.count { it.listId == copyId })
        val rel = allRelations.filter { it.listId == copyChild.id }.single()
        assertEquals(2, rel.count)
        assertTrue(rel.checked)
    }

    @Test
    fun `saveTree writes the draft and dirty sublists atomically`() = runBlocking {
        val bag = repo.upsert(list("Bag")).toInt()
        val backpack = repo.upsert(list("Backpack")).toInt()
        moveUnder(backpack, bag)
        db.itemDao().upsert(io.github.tledkov.hikelists.data.entity.ItemEntity(1, null, 100, "i1", "", ""))

        // черновик родителя: 1 предмет; подсписку кладём 2 предмета.
        val draft = InventoryList(bag, "Bag*", "", listOf(InventoryList.UsedItem(item(1), 1, true)), 0, path = "")
        repo.saveTree(draft, listOf(backpack to listOf(InventoryList.UsedItem(item(1), 2, false))))

        val all = repo.getAllInventoryLists().first()
        assertEquals("Bag*", all.first { it.id == bag }.name)
        val bagItems = all.first { it.id == bag }.items
        assertEquals(1, bagItems.size)
        assertTrue(bagItems[0].checked)
        val backpackItems = all.first { it.id == backpack }.items
        assertEquals(1, backpackItems.size)
        assertEquals(2, backpackItems[0].count)
        assertFalse(backpackItems[0].checked)
    }

    @Test
    fun `deleteById removes the whole subtree and keeps siblings`() = runBlocking {
        db.itemDao().upsert(ItemEntity(1, null, 100, "i1", "", ""))
        db.itemDao().upsert(ItemEntity(2, null, 100, "i2", "", ""))
        val root = repo.upsert(
            InventoryList(
                name = "Root", description = "",
                items = listOf(InventoryList.UsedItem(item(1, "i1"), 1, false)), color = 0,
            )
        ).toInt()
        val child = repo.upsert(
            InventoryList(
                name = "Child", description = "",
                items = listOf(InventoryList.UsedItem(item(2, "i2"), 1, false)), color = 0,
            )
        ).toInt()
        val grand = repo.upsert(list("Grand")).toInt()
        repo.upsert(list("Sibling")).toInt()
        moveUnder(child, root)
        moveUnder(grand, child)

        repo.deleteById(root)

        // Удалён весь ящик: сам список, дети и внуки; сосед корня не задет.
        val all = repo.getAllInventoryLists().first()
        assertEquals(listOf("Sibling"), all.map { it.name })
        assertTrue(db.relationItemToItemListsDao().getAllSnapshot().isEmpty())
    }

    @Test
    fun `check marks are written in place and keep list order`() = runBlocking {
        db.itemDao().upsert(ItemEntity(1, null, 100, "A", "", ""))
        db.itemDao().upsert(ItemEntity(2, null, 100, "B", "", ""))
        val listId = repo.upsert(
            InventoryList(
                name = "L", description = "",
                items = listOf(item(1, "A"), item(2, "B")).map { InventoryList.UsedItem(it, 1, false) },
                color = 0,
            )
        ).toInt()

        repo.setItemChecked(listId, 2, true)
        var list = repo.getById(listId)!!
        assertEquals(listOf("A", "B"), list.items.map { it.item.name }) // порядок не изменился
        assertEquals(listOf(false, true), list.items.map { it.checked })

        repo.setAllChecked(listId, true)
        list = repo.getById(listId)!!
        assertTrue(list.items.all { it.checked })

        repo.setAllChecked(listId, false)
        assertFalse(repo.getById(listId)!!.items.any { it.checked })
    }

    @Test
    fun `observeById follows check marks reactively`() = runBlocking {
        db.itemDao().upsert(ItemEntity(1, null, 100, "A", "", ""))
        val listId = repo.upsert(
            InventoryList(
                name = "L", description = "",
                items = listOf(InventoryList.UsedItem(item(1, "A"), 1, false)),
                color = 0,
            )
        ).toInt()

        val flow = repo.observeById(listId)
        assertFalse(flow.first()!!.items[0].checked)
        repo.setItemChecked(listId, 1, true)
        assertTrue(flow.first()!!.items[0].checked)
        assertNull(repo.observeById(999).first())
    }

    private fun list(
        name: String,
        id: Int = 0,
        targetGr: Int? = null,
    ) = InventoryList(id, name, "", emptyList(), color = 0, targetGr = targetGr)

    private fun item(id: Int, name: String) = InventoryItem(id = id, weight = Weight(100), name = name)
}
