package io.github.tledkov.hikelists.domain

/**
 * Статистика веса списка: разбивка по категориям (для диаграммы и таблицы)
 * и три итога — «большая тройка», базовое снаряжение и расходуемое.
 * Вес — с учётом количества; расчёт чистый (без Android): по нему строится
 * и экран, и картинка отчёта.
 */
data class ListStats(
    val totalGr: Int,
    val bigThreeGr: Int,
    val baseGr: Int,
    val variableGr: Int,
    /** По убыванию веса; [category] = null — предметы без категории. */
    val categories: List<CategoryWeight>,
) {
    data class CategoryWeight(
        val category: Category?,
        val weightGr: Int,
    )

    /** Доля веса в общем весе списка, 0..1 (0 для пустого списка). */
    fun share(weightGr: Int): Float =
        if (totalGr == 0) 0f else weightGr.toFloat() / totalGr

    companion object {

        /**
         * Предметы без категории считаются базовыми (это не расходник).
         * Инвариант: [baseGr] + [variableGr] = [totalGr]. Категории с нулевым
         * весом в разбивку не попадают; при равном весе раньше идёт та, что
         * раньше встретилась в списке.
         */
        fun of(list: InventoryList): ListStats = ofItems(list.items)

        /** Статистика багажа из нескольких списков (дерево, фаза 9, Q4 → a). */
        fun ofLists(lists: List<InventoryList>): ListStats =
            ofItems(lists.flatMap { it.items })

        private fun ofItems(items: List<InventoryList.UsedItem>): ListStats {
            var bigThree = 0
            var variable = 0
            val byCategory = LinkedHashMap<Category?, Int>()

            items.forEach { usedItem ->
                val weight = usedItem.item.weight.weightGr * usedItem.count
                val category = usedItem.item.category
                byCategory[category] = (byCategory[category] ?: 0) + weight
                if (category?.isBigThree == true) bigThree += weight
                if (category?.isVariable == true) variable += weight
            }

            val total = byCategory.values.sum()
            return ListStats(
                totalGr = total,
                bigThreeGr = bigThree,
                baseGr = total - variable,
                variableGr = variable,
                categories = byCategory.entries
                    .filter { it.value > 0 }
                    .sortedByDescending { it.value }
                    .map { CategoryWeight(it.key, it.value) },
            )
        }
    }
}
