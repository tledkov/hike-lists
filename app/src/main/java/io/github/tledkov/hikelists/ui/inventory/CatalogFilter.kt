package io.github.tledkov.hikelists.ui.inventory

import io.github.tledkov.hikelists.domain.InventoryItem

/**
 * Чистая логика фильтрации/сортировки каталога (фаза 5 → C2.2).
 * Вынесена из InventoryViewModel для тестируемости без Android-окружения.
 */
object CatalogFilter {

    fun apply(items: List<InventoryItem>, query: String, mode: SortMode): List<InventoryItem> {
        val trimmed = query.trim()
        val filtered = if (trimmed.isEmpty()) {
            items
        } else {
            items.filter { it.name.contains(trimmed, ignoreCase = true) }
        }

        return when (mode) {
            SortMode.NAME_ASC -> filtered.sortedBy { it.name.lowercase() }
            SortMode.NAME_DESC -> filtered.sortedByDescending { it.name.lowercase() }
            SortMode.WEIGHT_ASC -> filtered.sortedBy { it.weight.weightGr }
            SortMode.WEIGHT_DESC -> filtered.sortedByDescending { it.weight.weightGr }
        }
    }
}
