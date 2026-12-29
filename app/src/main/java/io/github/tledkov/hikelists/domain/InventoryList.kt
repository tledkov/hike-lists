package io.github.tledkov.hikelists.domain

data class InventoryList(
    val id: Int = 0,
    val name: String,
    val description: String,
    val items: List<UsedItem>,
    /** ARGB int, e.g. 0xFF888888.toInt() */
    val color: Int,
    /** Время последнего сохранения, мс Unix; 0 — неизвестно. */
    val savedAt: Long = 0,
    /** Целевой вес (лимит багажа) в граммах; null — не задан. */
    val targetGr: Int? = null,
    /**
     * Путь предков (materialized path): '' — корень, '3' — ребёнок списка 3,
     * '3/7' — внук. Поддерево — по префиксу цепочки (см. [ListTree]).
     */
    val path: String = "",
    /**
     * Позиция в ручной сортировке — сравнивается только среди соседей
     * (детей одного родителя / корней); 0 — не задан.
     */
    val manualOrder: Int = 0,
) {
    fun weight(): Int {
        return items.sumOf { it.item.weight.value() * it.count }
    }

    /** Число отмеченных позиций (строк списка); количество ×N не учитывается. */
    fun checkedCount(): Int = items.count { it.checked }

    /**
     * Порядок строк чеклиста: неотмеченные, потом отмеченные. Внутри каждой
     * половины — порядок списка (стабильно): момент отметки не учитывается.
     */
    fun checklistOrder(): List<UsedItem> =
        items.filter { !it.checked } + items.filter { it.checked }

    data class UsedItem (
        val item: InventoryItem,
        val count: Int,
        val checked: Boolean,
    )
}
