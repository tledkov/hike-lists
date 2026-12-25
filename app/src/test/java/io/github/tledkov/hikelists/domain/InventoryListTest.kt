package io.github.tledkov.hikelists.domain

import org.junit.Assert.assertEquals
import org.junit.Test

class InventoryListTest {

    private fun item(weightGr: Int) = InventoryItem(
        name = "item-$weightGr",
        weight = Weight(weightGr),
    )

    @Test
    fun `weight sums item weights multiplied by count`() {
        val list = InventoryList(
            name = "list",
            description = "",
            items = listOf(
                InventoryList.UsedItem(item = item(500), count = 2, checked = false),
                InventoryList.UsedItem(item = item(300), count = 1, checked = true),
            ),
            color = 0,
        )
        assertEquals(1300, list.weight())
    }

    @Test
    fun `empty list has zero weight`() {
        val list = InventoryList(
            name = "empty",
            description = "",
            items = emptyList(),
            color = 0,
        )
        assertEquals(0, list.weight())
    }

    private fun usedItem(weightGr: Int, count: Int = 1, checked: Boolean) =
        InventoryList.UsedItem(item = item(weightGr), count = count, checked = checked)

    private fun listOfItems(vararg items: InventoryList.UsedItem) = InventoryList(
        name = "list",
        description = "",
        items = items.toList(),
        color = 0,
    )

    @Test
    fun `checkedCount counts checked rows and ignores item count`() {
        val list = listOfItems(
            usedItem(500, count = 3, checked = true),
            usedItem(300, checked = false),
            usedItem(200, count = 2, checked = true),
        )
        assertEquals(2, list.checkedCount())
    }

    @Test
    fun `checkedCount is zero when nothing is checked or list is empty`() {
        assertEquals(0, listOfItems(usedItem(500, checked = false)).checkedCount())
        assertEquals(0, listOfItems().checkedCount())
    }

    @Test
    fun `firstUncheckedIndex points to the first unchecked row`() {
        val list = listOfItems(
            usedItem(500, checked = true),
            usedItem(300, checked = false),
            usedItem(200, checked = false),
        )
        assertEquals(1, list.firstUncheckedIndex())
    }

    @Test
    fun `firstUncheckedIndex is zero when nothing is checked`() {
        val list = listOfItems(
            usedItem(500, checked = false),
            usedItem(300, checked = false),
        )
        assertEquals(0, list.firstUncheckedIndex())
    }

    @Test
    fun `firstUncheckedIndex is -1 when all rows are checked or list is empty`() {
        val list = listOfItems(
            usedItem(500, count = 2, checked = true),
            usedItem(300, checked = true),
        )
        assertEquals(-1, list.firstUncheckedIndex())
        assertEquals(-1, listOfItems().firstUncheckedIndex())
    }
}
