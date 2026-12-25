package io.github.tledkov.hikelists.ui.inventory

import io.github.tledkov.hikelists.domain.InventoryItem
import io.github.tledkov.hikelists.domain.Weight
import org.junit.Assert.assertEquals
import org.junit.Test

class CatalogFilterTest {

    private fun item(name: String, weightGr: Int) = InventoryItem(
        name = name,
        weight = Weight(weightGr),
    )

    private val catalog = listOf(
        item("Tent 2 person", 2600),
        item("Headlamp", 120),
        item("Backpack rain cover", 180),
        item("Fire starter", 40),
    )

    @Test
    fun `empty query keeps all items sorted by name`() {
        val result = CatalogFilter.apply(catalog, "", SortMode.NAME_ASC)
        assertEquals(
            listOf("Backpack rain cover", "Fire starter", "Headlamp", "Tent 2 person"),
            result.map { it.name }
        )
    }

    @Test
    fun `blank query keeps all items`() {
        val result = CatalogFilter.apply(catalog, "   ", SortMode.NAME_ASC)
        assertEquals(catalog.size, result.size)
    }

    @Test
    fun `query filters by substring ignoring case`() {
        val result = CatalogFilter.apply(catalog, "TENT", SortMode.NAME_ASC)
        assertEquals(listOf("Tent 2 person"), result.map { it.name })
    }

    @Test
    fun `sort name asc is case insensitive`() {
        val mixed = listOf(item("backpack", 1), item("Headlamp", 2))
        val result = CatalogFilter.apply(mixed, "", SortMode.NAME_ASC)
        assertEquals(listOf("backpack", "Headlamp"), result.map { it.name })
    }

    @Test
    fun `sort name desc reverses order`() {
        val asc = CatalogFilter.apply(catalog, "", SortMode.NAME_ASC)
        val result = CatalogFilter.apply(catalog, "", SortMode.NAME_DESC)
        assertEquals(asc.reversed(), result)
    }

    @Test
    fun `sort weight asc puts lightest first`() {
        val result = CatalogFilter.apply(catalog, "", SortMode.WEIGHT_ASC)
        assertEquals(40, result.first().weight.weightGr)
    }

    @Test
    fun `sort weight desc puts heaviest first`() {
        val result = CatalogFilter.apply(catalog, "", SortMode.WEIGHT_DESC)
        assertEquals(2600, result.first().weight.weightGr)
    }

    @Test
    fun `filter and sort work together`() {
        val result = CatalogFilter.apply(catalog, "tent", SortMode.WEIGHT_DESC)
        assertEquals(listOf("Tent 2 person"), result.map { it.name })
    }
}
