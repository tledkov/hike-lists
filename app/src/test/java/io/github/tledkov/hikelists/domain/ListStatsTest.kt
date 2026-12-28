package io.github.tledkov.hikelists.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ListStatsTest {

    private val backpack = Category(id = 1, name = "Backpack", description = "", color = 1, isBigThree = true)
    private val sleep = Category(id = 2, name = "To Sleep", description = "", color = 2, isBigThree = true)
    private val kitchen = Category(id = 3, name = "Secondary", description = "", color = 3)
    private val food = Category(id = 4, name = "Food & fuel", description = "", color = 4, isVariable = true)

    private fun item(id: Int, weightGr: Int, category: Category?) =
        InventoryItem(id = id, category = category, weight = Weight(weightGr), name = "item-$id")

    private fun statsOf(vararg rows: Triple<InventoryItem, Int, Boolean>) = ListStats.of(
        InventoryList(
            name = "list", description = "",
            items = rows.map { (item, count, checked) -> InventoryList.UsedItem(item, count, checked) },
            color = 0,
        )
    )

    @Test
    fun `weight counts quantity and categories are sorted by weight descending`() {
        val stats = statsOf(
            Triple(item(1, 500, kitchen), 1, false),
            Triple(item(2, 1000, sleep), 2, false), // ×2 → 2000
            Triple(item(3, 1500, backpack), 1, false),
        )
        assertEquals(4000, stats.totalGr)
        assertEquals(listOf(sleep, backpack, kitchen), stats.categories.map { it.category })
        assertEquals(listOf(2000, 1500, 500), stats.categories.map { it.weightGr })
    }

    @Test
    fun `big three variable and base weights follow category flags`() {
        val stats = statsOf(
            Triple(item(1, 1500, backpack), 1, false), // большая тройка + базовое
            Triple(item(2, 1000, sleep), 1, false),    // большая тройка + базовое
            Triple(item(3, 300, kitchen), 1, false),   // базовое
            Triple(item(4, 600, food), 2, false),      // расходуемое, ×2 → 1200
            Triple(item(5, 100, null), 1, false),      // без категории — базовое
        )
        assertEquals(4100, stats.totalGr)
        assertEquals(2500, stats.bigThreeGr)
        assertEquals(1200, stats.variableGr)
        assertEquals(2900, stats.baseGr)
        assertEquals(stats.totalGr, stats.baseGr + stats.variableGr)
    }

    @Test
    fun `items without a category form a separate null category counted as base`() {
        val stats = statsOf(
            Triple(item(1, 300, null), 1, false),
            Triple(item(2, 200, null), 1, false),
        )
        assertEquals(500, stats.baseGr)
        assertEquals(0, stats.variableGr)
        val only = stats.categories.single()
        assertNull(only.category)
        assertEquals(500, only.weightGr)
    }

    @Test
    fun `share is a fraction of the total and zero for an empty list`() {
        val stats = statsOf(
            Triple(item(1, 750, backpack), 1, false),
            Triple(item(3, 250, kitchen), 1, false),
        )
        assertEquals(0.75f, stats.share(750), 0.0001f)
        assertEquals(0.25f, stats.share(250), 0.0001f)

        val empty = statsOf()
        assertEquals(0, empty.totalGr)
        assertTrue(empty.categories.isEmpty())
        assertEquals(0f, empty.share(0), 0f)
    }

    @Test
    fun `zero-weight categories are left out of the breakdown`() {
        val stats = statsOf(
            Triple(item(1, 800, backpack), 1, false),
            Triple(item(2, 0, food), 1, false),
        )
        assertEquals(800, stats.totalGr)
        assertEquals(listOf(backpack), stats.categories.map { it.category })
    }

    @Test
    fun `same category appearing twice is summed into one entry`() {
        val stats = statsOf(
            Triple(item(1, 400, kitchen), 1, false),
            Triple(item(2, 100, kitchen), 3, false),
        )
        assertEquals(700, stats.categories.single().weightGr)
    }

    @Test
    fun `ofLists aggregates items of the whole tree`() {
        // Багаж: свои предметы корня + предметы подсписка «Рюкзак».
        fun used(item: InventoryItem, count: Int) = InventoryList.UsedItem(item, count, false)
        val root = InventoryList(
            name = "Baggage", description = "",
            items = listOf(used(item(1, 300, food), 1)),
            color = 0,
        )
        val backpackList = InventoryList(
            name = "Backpack", description = "",
            items = listOf(
                used(item(2, 1500, backpack), 1),
                used(item(3, 200, kitchen), 2), // ×2 → 400
            ),
            color = 1, path = "1",
        )

        val stats = ListStats.ofLists(listOf(root, backpackList))

        assertEquals(2200, stats.totalGr)
        assertEquals(1500, stats.bigThreeGr)
        assertEquals(300, stats.variableGr)
        assertEquals(stats.totalGr, stats.baseGr + stats.variableGr)
        // Категории корня и подсписка суммируются в общую разбивку.
        assertEquals(1, stats.categories.count { it.category == kitchen })
        assertEquals(400, stats.categories.first { it.category == kitchen }.weightGr)
    }
}
