package io.github.tledkov.hikelists.domain

data class InventoryList(
    val id: Int = 0,
    val name: String,
    val description: String,
    val items: List<UsedItem>,
    /** ARGB int, e.g. 0xFF888888.toInt() */
    val color: Int,
) {
    fun weight(): Int {
        return items.sumOf { it.item.weight.value() * it.count }
    }

    /** Число отмеченных позиций (строк списка); количество ×N не учитывается. */
    fun checkedCount(): Int = items.count { it.checked }

    /** Индекс первой неотмеченной позиции или -1, если отмечлены все (или список пуст). */
    fun firstUncheckedIndex(): Int = items.indexOfFirst { !it.checked }

    data class UsedItem (
        val item: InventoryItem,
        val count: Int,
        val checked: Boolean,
    )
}
