package io.github.tledkov.hikelists.domain

/**
 * Дерево списков (иерархия «багаж → рюкзак / сумка / ручная кладь»).
 * Иерархия хранится materialized path ([InventoryList.path]); здесь — чистая
 * (без Android) сборка дерева, порядок отображения и правила переносов.
 *
 * Порядок отображения — DFS; порядок соседей (детей одного родителя / корней)
 * задаётся режимом [ListSort] — по умолчанию свежесохранённые сверху.
 */
data class ListNode(
    val list: InventoryList,
    val depth: Int,
    val children: List<ListNode>,
) {
    /** Вес поддерева (свои предметы + потомки) с учётом ×count, граммы. */
    val subtreeWeightGr: Int
        get() = list.weight() + children.sumOf { it.subtreeWeightGr }

    /** Число строк поддерева (количество ×N не учитывается). */
    val subtreeItemCount: Int
        get() = list.items.size + children.sumOf { it.subtreeItemCount }
}

/** Режим сортировки списков на вкладке «Списки». */
enum class ListSort {
    /** По имени без учёта регистра, A–Z. */
    NAME_ASC,

    /** По имени без учёта регистра, Z–A. */
    NAME_DESC,

    /** По весу поддерева, лёгкие сверху. */
    WEIGHT_ASC,

    /** По весу поддерева, тяжёлые сверху. */
    WEIGHT_DESC,

    /** Свежесохранённые сверху — прежнее поведение, дефолт. */
    SAVED_AT_DESC,

    /** Старые сохранённые сверху. */
    SAVED_AT_ASC,

    /** Ручной порядок ([InventoryList.manualOrder], задаётся перетаскиванием). */
    MANUAL,
}

/**
 * План применения порядка/иерархии списков: новые пути и новые ручные
 * порядки по id. Репозиторий применяет его одной транзакцией.
 */
data class TreeOrderPlan(
    val paths: Map<Int, String> = emptyMap(),
    val manualOrders: Map<Int, Int> = emptyMap(),
)

object ListTree {

    /** Полная «цепочка» списка: путь предков + собственный id — задаёт позицию. */
    fun chainOf(list: InventoryList): String =
        if (list.path.isEmpty()) list.id.toString() else "${list.path}/${list.id}"

    /** Путь ребёнка родителя. */
    fun childPathOf(parent: InventoryList): String = chainOf(parent)

    /** Корни в DFS-порядке. Сироты (path ведёт к несуществующему предку) и
     *  обрывки циклов не теряются: сироты становятся корнями, циклы обрезаются. */
    fun of(
        lists: List<InventoryList>,
        sort: ListSort = ListSort.SAVED_AT_DESC,
    ): List<ListNode> {
        val childrenByPath = lists.filter { it.path.isNotEmpty() }.groupBy { it.path }
        val knownChains = lists.mapTo(mutableSetOf()) { chainOf(it) }
        val visited = mutableSetOf<Int>()

        fun build(list: InventoryList, depth: Int): ListNode {
            // Защита от циклов в битых данных: второй визит — без детей.
            if (!visited.add(list.id)) return ListNode(list, depth, emptyList())
            val children = (childrenByPath[chainOf(list)] ?: emptyList())
                .filter { it.id != list.id }
                .map { build(it, depth + 1) }
                .let { siblingsInOrder(it, sort) }
            return ListNode(list, depth, children)
        }

        return lists
            .filter { it.path.isEmpty() || it.path !in knownChains }
            .map { build(it, 0) }
            .let { siblingsInOrder(it, sort) }
    }

    /** Соседи в порядке режима сортировки. Вес сортирует узлы (нужны поддеревья),
     *  остальные режимы — сами списки; при равенстве всегда стабильный id. */
    private fun siblingsInOrder(nodes: List<ListNode>, sort: ListSort): List<ListNode> =
        when (sort) {
            ListSort.WEIGHT_ASC -> nodes.sortedWith(
                compareBy<ListNode> { it.subtreeWeightGr }.thenBy { it.list.id }
            )
            ListSort.WEIGHT_DESC -> nodes.sortedWith(
                compareByDescending<ListNode> { it.subtreeWeightGr }.thenBy { it.list.id }
            )
            else -> nodes.sortedWith(compareBy(listComparator(sort)) { it.list })
        }

    private fun listComparator(sort: ListSort): Comparator<InventoryList> = when (sort) {
        ListSort.NAME_ASC ->
            compareBy<InventoryList> { it.name.trim().lowercase() }.thenBy { it.id }
        ListSort.NAME_DESC ->
            compareByDescending<InventoryList> { it.name.trim().lowercase() }.thenBy { it.id }
        ListSort.SAVED_AT_DESC ->
            compareByDescending<InventoryList> { it.savedAt }.thenBy { it.id }
        ListSort.SAVED_AT_ASC ->
            compareBy<InventoryList> { it.savedAt }.thenBy { it.id }
        ListSort.MANUAL ->
            compareBy<InventoryList> { it.manualOrder }.thenBy { it.id }
        ListSort.WEIGHT_ASC, ListSort.WEIGHT_DESC ->
            throw AssertionError("unreachable: weight sorts nodes, not lists")
    }

    /** Плоский DFS-обход (для отображения; глубина — в узлах). */
    fun flatten(nodes: List<ListNode>): List<ListNode> = buildList {
        fun walk(node: ListNode) {
            add(node)
            node.children.forEach(::walk)
        }
        nodes.forEach(::walk)
    }

    /**
     * Поддерево целиком: корень + потомки, плоско в DFS-порядке (корень первый);
     * null — если корня нет среди [lists].
     */
    fun subtreeOf(lists: List<InventoryList>, rootId: Int): List<ListNode>? {
        val root = lists.firstOrNull { it.id == rootId } ?: return null
        val chain = chainOf(root)
        val descendants = lists.filter {
            it.id != root.id && (it.path == chain || it.path.startsWith("$chain/"))
        }
        // Корень в подмножестве — единственный «сирота», встаёт корнем дерева.
        return of(listOf(root) + descendants).let { roots ->
            roots.firstOrNull { it.list.id == root.id }?.let { flatten(listOf(it)) }
        }
    }

    /** Размер поддерева в плоских строках: сам узел и потомки, идущие за ним
     *  подряд, пока глубина больше глубины узла. */
    fun subtreeSize(rows: List<ListNode>, position: Int): Int {
        val depth = rows.getOrNull(position)?.depth ?: return 0
        var end = position + 1
        while (end < rows.size && rows[end].depth > depth) end++
        return end - position
    }

    /**
     * План после перетаскивания карточки (ручная сортировка). [rows] — текущие
     * плоские строки, блок уже на своём месте (глубины его строк «застряли»
     * старыми, поэтому размер блока передаёт вызывающий — [span]); [visualDepth]
     * — глубина, на которую пользователь «положил» карточку (отступ +
     * горизонтальный сдвиг при перетаскивании, семантика аутлайнера: «ниже и
     * правее родителя»).
     *
     * Допустимая глубина на «шве» между строками: от глубины строки снизу
     * (мельче нельзя — шов внутри чужого открытого поддерева) до глубины
     * строки сверху + 1 (глубже некуда вкладывать). Шов между двумя корнями
     * допускает глубину 1 — карточка становится последним ребёнком верхнего
     * корня, «на месте» справа от него. Родитель — ближайшая строка сверху
     * с глубиной на 1 меньше; блок на первой позиции всегда становится корнем.
     * Порядок перенумеровывается плоско по [rows]; если родитель не сменился,
     * пути не пишутся.
     */
    fun dragPlan(
        rows: List<ListNode>,
        draggedId: Int,
        span: Int,
        visualDepth: Int,
        lists: List<InventoryList>,
    ): TreeOrderPlan? {
        val p = rows.indexOfFirst { it.list.id == draggedId }
        if (p < 0 || span < 1) return null
        val x = rows[p].list
        val above = rows.getOrNull(p - 1)
        val below = rows.getOrNull(p + span)

        val newDepth = when {
            p == 0 -> 0
            below == null -> visualDepth.coerceIn(0, above!!.depth + 1)
            else -> visualDepth.coerceIn(below.depth, above!!.depth + 1)
        }

        val newParentId = if (newDepth == 0) null
        else nearestAbove(rows, p, newDepth - 1)?.list?.id ?: return null

        val paths = when {
            newParentId == parentIdOf(x) -> emptyMap()
            newParentId == null -> reparentedToRootPaths(x, lists)
            else -> {
                val parent = lists.firstOrNull { it.id == newParentId } ?: return null
                reparentedPaths(x, lists, parent) ?: return null
            }
        }
        return TreeOrderPlan(
            paths = paths,
            manualOrders = rows.mapIndexed { i, node -> node.list.id to i }.toMap(),
        )
    }

    /**
     * План переноса из контекстного меню: блок встаёт последним ребёнком
     * [parentId] (null — последним корнем, «верхний уровень»). Пишутся только
     * пути поддерева и один ручной порядок — max+1 среди новых соседей,
     * чужой ручной порядок не затирается. null — уже на месте или перенос
     * невозможен (цель внутри переносимого поддерева).
     */
    fun movePlan(
        rows: List<ListNode>,
        movedId: Int,
        parentId: Int?,
        lists: List<InventoryList>,
    ): TreeOrderPlan? {
        val p = rows.indexOfFirst { it.list.id == movedId }
        if (p < 0) return null
        val x = rows[p].list
        if (parentId == parentIdOf(x) && isLastChild(rows, p)) return null

        val paths: Map<Int, String>
        val siblings: List<InventoryList>
        if (parentId == null) {
            paths = reparentedToRootPaths(x, lists)
            siblings = lists.filter { it.path.isEmpty() && it.id != x.id }
        } else {
            val parent = lists.firstOrNull { it.id == parentId } ?: return null
            paths = reparentedPaths(x, lists, parent) ?: return null
            siblings = lists.filter { it.path == childPathOf(parent) && it.id != x.id }
        }
        val order = (siblings.maxOfOrNull { it.manualOrder } ?: -1) + 1
        return TreeOrderPlan(paths, mapOf(x.id to order))
    }

    /** id родителя по пути (null — корень); битые сегменты не важны — покажет «сирота». */
    private fun parentIdOf(x: InventoryList): Int? =
        x.path.substringAfterLast('/').toIntOrNull()?.takeIf { x.path.isNotEmpty() }

    /** Последний ли ребёнок у узла на позиции [position]: следом нет соседа. */
    private fun isLastChild(rows: List<ListNode>, position: Int): Boolean {
        val below = rows.getOrNull(position + subtreeSize(rows, position)) ?: return true
        return below.depth <= rows[position].depth
    }

    /** Ближайшая строка сверху с заданной глубиной; null — такой нет. */
    private fun nearestAbove(rows: List<ListNode>, position: Int, depth: Int): ListNode? =
        (position - 1 downTo 0).firstNotNullOfOrNull { i ->
            rows.getOrNull(i)?.takeIf { it.depth == depth }
        }

    /**
     * Перенос списка [x] с поддеревом под [newParent]: новые пути для него
     * и всех потомков. null — недопустимый перенос (родитель внутри
     * переносимого поддерева).
     */
    fun reparentedPaths(
        x: InventoryList,
        lists: List<InventoryList>,
        newParent: InventoryList,
    ): Map<Int, String>? {
        val oldChain = chainOf(x)
        if (newParent.id == x.id ||
            newParent.path == oldChain ||
            newParent.path.startsWith("$oldChain/")
        ) {
            return null
        }
        val newPrefix = childPathOf(newParent)
        val moves = mutableMapOf(x.id to newPrefix)
        lists
            .filter { it.id != x.id && (it.path == oldChain || it.path.startsWith("$oldChain/")) }
            .forEach { descendant ->
                // Прямой ребёнок: путь == oldChain → новый путь = цепочка x на новом месте.
                moves[descendant.id] = "$newPrefix/${x.id}${descendant.path.removePrefix(oldChain)}"
            }
        return moves
    }

    /** Перенос списка [x] с поддеревом в корень: новые пути для него и потомков. */
    fun reparentedToRootPaths(x: InventoryList, lists: List<InventoryList>): Map<Int, String> {
        val oldChain = chainOf(x)
        val moves = mutableMapOf<Int, String>(x.id to "")
        lists
            .filter { it.id != x.id && (it.path == oldChain || it.path.startsWith("$oldChain/")) }
            .forEach { descendant ->
                moves[descendant.id] = "${x.id}${descendant.path.removePrefix(oldChain)}"
            }
        return moves
    }
}
