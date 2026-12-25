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
}
