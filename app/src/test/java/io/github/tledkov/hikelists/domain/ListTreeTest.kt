package io.github.tledkov.hikelists.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Дерево списков: сборка, DFS-порядок, переносы (свайпы), защита от битых путей. */
class ListTreeTest {

    private fun list(
        id: Int,
        name: String = "l$id",
        savedAt: Long = 0,
        path: String = "",
    ) = InventoryList(id = id, name = name, description = "", items = emptyList(), color = 0, savedAt = savedAt, path = path)

    @Test
    fun `roots and children are assembled in dfs order`() {
        // A(id 1) -> A1(2); B(3). A сохранён позже B — A выше.
        val lists = listOf(
            list(1, "A", savedAt = 200),
            list(2, "A1", savedAt = 100, path = "1"),
            list(3, "B", savedAt = 100),
            list(4, "A1a", path = "1/2"),
        )
        val rows = ListTree.flatten(ListTree.of(lists))
        assertEquals(listOf("A", "A1", "A1a", "B"), rows.map { it.list.name })
        assertEquals(listOf(0, 1, 2, 0), rows.map { it.depth })
    }

    @Test
    fun `siblings are ordered by savedAt descending`() {
        val lists = listOf(
            list(1, "P"),
            list(2, "old", savedAt = 100, path = "1"),
            list(3, "new", savedAt = 300, path = "1"),
        )
        val rows = ListTree.flatten(ListTree.of(lists))
        assertEquals(listOf("P", "new", "old"), rows.map { it.list.name })
    }

    @Test
    fun `orphan with unknown parent path becomes a root`() {
        val lists = listOf(
            list(1, "A"),
            list(9, "orphan", path = "77"), // списка 77 нет
        )
        val rows = ListTree.flatten(ListTree.of(lists))
        assertEquals(2, rows.size)
        assertEquals(0, rows[1].depth)
    }

    @Test
    fun `indent parent follows outliner semantics`() {
        // A, A1, A2, B: свайп вправо по «B» → родитель A (не A2).
        val lists = listOf(
            list(1, "A"),
            list(2, "A1", path = "1"),
            list(3, "A2", path = "1/2"),
            list(4, "B"),
        )
        val rows = ListTree.flatten(ListTree.of(lists))
        val b = rows.indexOfFirst { it.list.name == "B" }
        assertEquals("A", ListTree.indentParent(rows, b)?.name)
        // Подсписок «A1»: родитель — его фактический родитель A.
        assertEquals("A", ListTree.indentParent(rows, rows.indexOfFirst { it.list.name == "A1" })?.name)
        // Первый список — переноса нет: выше никого.
        assertNull(ListTree.indentParent(rows, 0))
    }

    @Test
    fun `promoted path lifts the list to its parent's level`() {
        val lists = listOf(
            list(1, "root"),
            list(7, "child", path = "1"),
            list(9, "grand", path = "1/7"),
        )
        assertEquals("1", ListTree.promotedPath(lists[2], lists)) // «grand» — сосед «child»
        assertEquals("", ListTree.promotedPath(lists[1], lists))  // «child» становится корнем
        assertNull(ListTree.promotedPath(lists[0], lists))        // корень — no-op
        // Сирота: родителя нет — становится корнем.
        assertEquals("", ListTree.promotedPath(list(5, path = "42"), lists))
    }

    @Test
    fun `reparenting rewrites the whole subtree`() {
        // X(5) под корнем 3, у него ребёнок 9; переносим X под корень 8.
        val x = list(5, "X", path = "3")
        val lists = listOf(
            list(3, "A"), list(8, "B"),
            x,
            list(9, "X1", path = "3/5"),
            list(12, "X1a", path = "3/5/9"),
        )
        val moves = ListTree.reparentedPaths(x, lists, lists[1])!!
        assertEquals("8", moves[5])       // сам X: путь = цепочка нового родителя
        assertEquals("8/5", moves[9])      // ребёнок: новый предок X
        assertEquals("8/5/9", moves[12])  // внук
    }

    @Test
    fun `reparenting refuses a target inside the moved subtree`() {
        val lists = listOf(
            list(5, "X"),
            list(9, "X1", path = "5"),
        )
        // Нельзя перенести X под его собственного потомка.
        assertNull(ListTree.reparentedPaths(lists[0], lists, lists[1]))
        assertNull(ListTree.reparentedPaths(lists[0], lists, lists[0])) // под себя
    }

    @Test
    fun `subtreeOf returns the node and all descendants in dfs order`() {
        val lists = listOf(
            list(1, "A"),
            list(2, "B"),
            list(5, "X", path = "1"),
            list(9, "X1", path = "1/5"),
            list(12, "X1a", path = "1/5/9"),
        )
        val subtree = ListTree.subtreeOf(lists, 5).orEmpty()
        assertEquals(listOf("X", "X1", "X1a"), subtree.map { it.list.name })
        assertEquals(listOf(0, 1, 2), subtree.map { it.depth })
        assertNull(ListTree.subtreeOf(lists, 999))
    }

    @Test
    fun `subtree weight and count include descendants`() {
        fun item(id: Int, w: Int) = InventoryItem(id = id, weight = Weight(w), name = "i$id")
        fun used(w: Int, count: Int = 1) = InventoryList.UsedItem(item(0, w), count, false)

        val parent = list(1, "A").let { it.copy(items = listOf(used(100))) }
        val child = list(2, "A1", path = "1").copy(items = listOf(used(50, count = 3)))
        val grand = list(3, "A1a", path = "1/2").copy(items = listOf(used(20)))

        val tree = ListTree.of(listOf(parent, child, grand))
        assertEquals(100 + 150 + 20, tree[0].subtreeWeightGr)
        assertEquals(3, tree[0].subtreeItemCount)
        assertEquals(170, tree[0].children[0].subtreeWeightGr)
    }

    @Test
    fun `pathological cycle data does not hang and gets cut`() {
        // Битые пути «A — родитель B, B — родитель A»: оба становятся сиротами-корнями,
        // цикл не разрешается и не зацикливает сборку.
        val lists = listOf(
            list(1, "A", path = "2"),
            list(2, "B", path = "1"),
        )
        val rows = ListTree.flatten(ListTree.of(lists))
        assertTrue(rows.size == 2)
        assertFalse(rows.any { it.children.isNotEmpty() })
    }
}
