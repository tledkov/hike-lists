package io.github.tledkov.hikelists.domain

/**
 * Дерево списков (иерархия «багаж → рюкзак / сумка / ручная кладь»).
 * Иерархия хранится materialized path ([InventoryList.path]); здесь — чистая
 * (без Android) сборка дерева, порядок отображения и правила переносов.
 *
 * Порядок отображения — DFS; внутри одного уровня — свежесохранённые сверху
 * (`savedAt` по убыванию, затем id), как на вкладке «Списки».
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

object ListTree {

    /** Полная «цепочка» списка: путь предков + собственный id — задаёт позицию. */
    fun chainOf(list: InventoryList): String =
        if (list.path.isEmpty()) list.id.toString() else "${list.path}/${list.id}"

    /** Путь ребёнка родителя. */
    fun childPathOf(parent: InventoryList): String = chainOf(parent)

    /** Корни в DFS-порядке. Сироты (path ведёт к несуществующему предку) и
     *  обрывки циклов не теряются: сироты становятся корнями, циклы обрезаются. */
    fun of(lists: List<InventoryList>): List<ListNode> {
        val childrenByPath = lists.filter { it.path.isNotEmpty() }.groupBy { it.path }
        val knownChains = lists.mapTo(mutableSetOf()) { chainOf(it) }
        val visited = mutableSetOf<Int>()

        fun build(list: InventoryList, depth: Int): ListNode {
            // Защита от циклов в битых данных: второй визит — без детей.
            if (!visited.add(list.id)) return ListNode(list, depth, emptyList())
            val children = (childrenByPath[chainOf(list)] ?: emptyList())
                .filter { it.id != list.id }
                .sortedWith(siblingsOrder())
                .map { build(it, depth + 1) }
            return ListNode(list, depth, children)
        }

        return lists
            .filter { it.path.isEmpty() || it.path !in knownChains }
            .sortedWith(siblingsOrder())
            .map { build(it, 0) }
    }

    private fun siblingsOrder(): Comparator<InventoryList> =
        compareByDescending<InventoryList> { it.savedAt }.thenBy { it.id }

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

    /**
     * Родитель при свайпе вправо (семантика аутлайнера, Q2 → a): ближайшая выше
     * строка с глубиной на 1 меньше текущей; для корня — ближайший выше корень
     * (свайп первого списка ни на что не действует — выше никого нет).
     */
    fun indentParent(rows: List<ListNode>, position: Int): InventoryList? {
        val depth = rows.getOrNull(position)?.depth ?: return null
        val targetDepth = maxOf(depth - 1, 0)
        for (i in position - 1 downTo 0) {
            if (rows[i].depth == targetDepth) return rows[i].list
        }
        return null
    }

    /**
     * Новый путь при повышении (свайп влево): путь родителя — список становится
     * соседом своего родителя. null — корень; '' — сирота (повышение делает корнем).
     */
    fun promotedPath(x: InventoryList, lists: List<InventoryList>): String? {
        if (x.path.isEmpty()) return null
        val parent = lists.firstOrNull { chainOf(it) == x.path } ?: return ""
        return parent.path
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
}
