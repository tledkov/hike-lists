package io.github.tledkov.hikelists.domain

import io.github.tledkov.hikelists.domain.ListSort.MANUAL
import io.github.tledkov.hikelists.domain.ListSort.NAME_ASC
import io.github.tledkov.hikelists.domain.ListSort.NAME_DESC
import io.github.tledkov.hikelists.domain.ListSort.WEIGHT_ASC
import io.github.tledkov.hikelists.domain.ListSort.WEIGHT_DESC
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Дерево списков: сборка, DFS-порядок, сортировки, переносы, защита от битых путей. */
class ListTreeTest {

    private fun list(
        id: Int,
        name: String = "l$id",
        savedAt: Long = 0,
        path: String = "",
        manualOrder: Int = 0,
    ) = InventoryList(
        id = id, name = name, description = "", items = emptyList(), color = 0,
        savedAt = savedAt, path = path, manualOrder = manualOrder,
    )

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
    fun `siblings are ordered by savedAt descending by default`() {
        val lists = listOf(
            list(1, "P"),
            list(2, "old", savedAt = 100, path = "1"),
            list(3, "new", savedAt = 300, path = "1"),
        )
        val rows = ListTree.flatten(ListTree.of(lists))
        assertEquals(listOf("P", "new", "old"), rows.map { it.list.name })

        // Явное «по дате, старые сверху» — обратный порядок.
        val asc = ListTree.flatten(ListTree.of(lists, ListSort.SAVED_AT_ASC))
        assertEquals(listOf("P", "old", "new"), asc.map { it.list.name })
    }

    @Test
    fun `name sort orders siblings case insensitively both ways`() {
        val lists = listOf(
            list(1, "Backpack"),
            list(2, "anvil", path = "1"),
            list(3, "Car", path = "1"),
            list(4, "apple", path = "1"),
        )
        val asc = ListTree.flatten(ListTree.of(lists, NAME_ASC))
        assertEquals(listOf("Backpack", "anvil", "apple", "Car"), asc.map { it.list.name })

        val desc = ListTree.flatten(ListTree.of(lists, NAME_DESC))
        assertEquals(listOf("Backpack", "Car", "apple", "anvil"), desc.map { it.list.name })
    }

    @Test
    fun `manual sort orders siblings by manualOrder`() {
        val lists = listOf(
            list(1, "A", manualOrder = 5),
            list(2, "x", path = "1", manualOrder = 9),
            list(3, "y", path = "1", manualOrder = 2),
        )
        val rows = ListTree.flatten(ListTree.of(lists, MANUAL))
        assertEquals(listOf("A", "y", "x"), rows.map { it.list.name })
    }

    @Test
    fun `weight sort orders siblings by subtree weight both ways`() {
        fun item(w: Int) = InventoryItem(id = 0, weight = Weight(w), name = "i")
        fun used(w: Int) = InventoryList.UsedItem(item(w), 1, false)

        val light = list(1, "light").copy(items = listOf(used(100)))
        val heavy = list(2, "heavy").copy(items = listOf(used(900)))
        val mid = list(3, "mid").copy(items = listOf(used(100)))
        val midsChild = list(4, "child", path = "3").copy(items = listOf(used(400)))

        // «mid» с ребёнком весит 500 — между heavy (900) и light (100).
        val desc = ListTree.flatten(
            ListTree.of(listOf(light, heavy, mid, midsChild), WEIGHT_DESC)
        )
        assertEquals(listOf("heavy", "mid", "child", "light"), desc.map { it.list.name })

        val asc = ListTree.flatten(
            ListTree.of(listOf(light, heavy, mid, midsChild), WEIGHT_ASC)
        )
        assertEquals(listOf("light", "mid", "child", "heavy"), asc.map { it.list.name })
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

    // --- Перетаскивание (ручная сортировка) и «Переместить список».

    @Test
    fun `subtree size counts the row and consecutive descendants`() {
        val lists = listOf(
            list(1, "A"),
            list(2, "A1", path = "1"),
            list(3, "A1a", path = "1/2"),
            list(4, "B"),
        )
        val rows = ListTree.flatten(ListTree.of(lists))
        assertEquals(3, ListTree.subtreeSize(rows, 0)) // A, A1, A1a
        assertEquals(2, ListTree.subtreeSize(rows, 1)) // A1, A1a
        assertEquals(1, ListTree.subtreeSize(rows, 3)) // B
        assertEquals(0, ListTree.subtreeSize(rows, 99))
    }

    @Test
    fun `drag plan reorders without touching paths`() {
        val lists = listOf(
            list(1, "A", manualOrder = 0),
            list(2, "B", manualOrder = 1),
            list(3, "C", manualOrder = 2),
        )
        val rows = ListTree.flatten(ListTree.of(lists, MANUAL))

        // Хирургия адаптера: C перетащили между A и B.
        val after = listOf(rows[0], rows[2], rows[1])
        val plan = ListTree.dragPlan(after, 3, span = 1, visualDepth = 0, lists)!!

        assertTrue(plan.paths.isEmpty()) // родитель не сменился
        assertEquals(mapOf(1 to 0, 3 to 1, 2 to 2), plan.manualOrders)
    }

    @Test
    fun `drag plan below and right of the parent makes it a sublist`() {
        val lists = listOf(
            list(1, "A", manualOrder = 0),
            list(2, "A1", path = "1", manualOrder = 1),
            list(3, "B", manualOrder = 2),
        )
        val rows = ListTree.flatten(ListTree.of(lists, MANUAL))

        // B перетащили выше, между A и A1, со сдвигом вправо → подсписок A.
        val after = listOf(rows[0], rows[2], rows[1]) // A, B, A1
        val plan = ListTree.dragPlan(after, 3, span = 1, visualDepth = 1, lists)!!

        assertEquals(mapOf(3 to "1"), plan.paths)
        assertEquals(mapOf(1 to 0, 3 to 1, 2 to 2), plan.manualOrders)
    }

    @Test
    fun `drag plan clamps depth to the seam`() {
        val lists = listOf(
            list(1, "A", manualOrder = 0),
            list(2, "A1", path = "1", manualOrder = 1),
            list(3, "B", manualOrder = 2),
        )
        val rows = ListTree.flatten(ListTree.of(lists, MANUAL))
        val after = listOf(rows[0], rows[2], rows[1]) // A, B, A1

        // Глубже ребёнка A положить нельзя.
        assertEquals(mapOf(3 to "1"), ListTree.dragPlan(after, 3, span = 1, visualDepth = 9, lists)!!.paths)
        // И мельче нельзя: шов внутри поддерева A — глубина минимум 1.
        assertEquals(mapOf(3 to "1"), ListTree.dragPlan(after, 3, span = 1, visualDepth = 0, lists)!!.paths)

        // Первый ряд — всегда корень.
        val toTop = listOf(rows[2], rows[0], rows[1]) // B, A, A1
        assertTrue(ListTree.dragPlan(toTop, 3, span = 1, visualDepth = 2, lists)!!.paths.isEmpty())
    }

    @Test
    fun `drag right in place nests under the row above`() {
        // Баг с тремя корнями: Day тянут вправо, не двигая с места, —
        // шов между двумя корнями допускает глубину 1 (последний ребёнок
        // верхнего корня), а не только корень.
        val lists = listOf(
            list(1, "Weekend", manualOrder = 0),
            list(2, "Day", manualOrder = 1),
            list(3, "Copy", manualOrder = 2),
        )
        val rows = ListTree.flatten(ListTree.of(lists, MANUAL))

        // Хирургии нет — блок на месте, только горизонтальный сдвиг вправо.
        val plan = ListTree.dragPlan(rows, 2, span = 1, visualDepth = 1, lists)!!
        assertEquals(mapOf(2 to "1"), plan.paths)
        assertEquals(mapOf(1 to 0, 2 to 1, 3 to 2), plan.manualOrders)

        // Без сдвига вправо — иерархия не меняется.
        assertTrue(ListTree.dragPlan(rows, 2, span = 1, visualDepth = 0, lists)!!.paths.isEmpty())
    }

    @Test
    fun `drag plan allows one deeper than the row above`() {
        // Шов «глубина 2 → корень»: допустимо 0..3 — в том числе ребёнок
        // строки с глубиной 2 (глубина 3).
        val lists = listOf(
            list(1, "A", manualOrder = 0),
            list(2, "c1", path = "1", manualOrder = 1),
            list(3, "gc", path = "1/2", manualOrder = 2),
            list(4, "B", manualOrder = 3),
            list(5, "C", manualOrder = 4),
        )
        val rows = ListTree.flatten(ListTree.of(lists, MANUAL))
        // B (позиция 3) тянут вправо на месте; шов между gc(2) и C(0).
        val deep = ListTree.dragPlan(rows, 4, span = 1, visualDepth = 3, lists)!!
        assertEquals(mapOf(4 to "1/2/3"), deep.paths)

        // Глубина 2 — ребёнок c1 (после gc); глубина 1 — ребёнок A.
        assertEquals(
            mapOf(4 to "1/2"),
            ListTree.dragPlan(rows, 4, span = 1, visualDepth = 2, lists)!!.paths
        )
        assertEquals(
            mapOf(4 to "1"),
            ListTree.dragPlan(rows, 4, span = 1, visualDepth = 1, lists)!!.paths
        )
        // А мельче — корень: строка снизу сама корень, шов на границе
        // корневых секций — иерархия не меняется.
        assertTrue(
            ListTree.dragPlan(rows, 4, span = 1, visualDepth = 0, lists)!!.paths.isEmpty()
        )
    }

    @Test
    fun `drag plan rewrites paths of the whole moved subtree`() {
        val lists = listOf(
            list(1, "A", manualOrder = 0),
            list(2, "A1", path = "1", manualOrder = 1),
            list(5, "X", manualOrder = 2),
            list(9, "X1", path = "5", manualOrder = 0),
            list(10, "X1a", path = "5/9", manualOrder = 0),
        )
        val rows = ListTree.flatten(ListTree.of(lists, MANUAL))
        // Порядок: A, A1, X, X1, X1a. Блок X (3 строки) перетащили между A и A1.
        val after = listOf(rows[0], rows[2], rows[3], rows[4], rows[1])
        val plan = ListTree.dragPlan(after, 5, span = 3, visualDepth = 1, lists)!!

        assertEquals(mapOf(5 to "1", 9 to "1/5", 10 to "1/5/9"), plan.paths)
        assertEquals(mapOf(1 to 0, 5 to 1, 9 to 2, 10 to 3, 2 to 4), plan.manualOrders)
    }

    @Test
    fun `move plan appends as the last child`() {
        val lists = listOf(
            list(1, "A", manualOrder = 0),
            list(2, "A1", path = "1", manualOrder = 4),
            list(3, "A2", path = "1", manualOrder = 7),
            list(8, "B", manualOrder = 1),
        )
        val rows = ListTree.flatten(ListTree.of(lists, MANUAL))

        // B под A: путь меняется, ручной порядок — max+1 среди детей A,
        // порядок остальных списков не затрагивается.
        val plan = ListTree.movePlan(rows, 8, 1, lists)!!
        assertEquals(mapOf(8 to "1"), plan.paths)
        assertEquals(mapOf(8 to 8), plan.manualOrders)
    }

    @Test
    fun `move plan to root appends as the last root`() {
        val lists = listOf(
            list(1, "A", manualOrder = 0),
            list(2, "B", manualOrder = 1),
            list(3, "X", path = "1", manualOrder = 0),
            list(9, "X1", path = "1/3"),
        )
        val rows = ListTree.flatten(ListTree.of(lists, MANUAL))

        val plan = ListTree.movePlan(rows, 3, null, lists)!!
        assertEquals(mapOf(3 to "", 9 to "3"), plan.paths)
        assertEquals(mapOf(3 to 2), plan.manualOrders) // после корней A(0), B(1)
    }

    @Test
    fun `move plan refuses no-op and own descendant targets`() {
        val lists = listOf(
            list(1, "A"),
            list(3, "X", path = "1"),
            list(9, "X1", path = "1/3"),
        )
        val rows = ListTree.flatten(ListTree.of(lists, MANUAL))

        assertNull(ListTree.movePlan(rows, 3, 1, lists)) // уже последний ребёнок A
        assertNull(ListTree.movePlan(rows, 1, 9, lists)) // A под собственного потомка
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
        assertEquals("8/5/9", moves[12])   // внук
    }

    @Test
    fun `reparenting to root rewrites the subtree paths`() {
        val x = list(5, "X", path = "1")
        val lists = listOf(
            list(1, "A"), x,
            list(9, "X1", path = "1/5"),
            list(10, "X1a", path = "1/5/9"),
        )
        val moves = ListTree.reparentedToRootPaths(x, lists)
        assertEquals(mapOf(5 to "", 9 to "5", 10 to "5/9"), moves)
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
