package io.github.tledkov.hikelists.ui.inventory

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.LiveData
import androidx.lifecycle.MutableLiveData
import androidx.lifecycle.asLiveData
import androidx.lifecycle.viewModelScope
import io.github.tledkov.hikelists.R
import io.github.tledkov.hikelists.data.CategoryRepository
import io.github.tledkov.hikelists.data.InventoryItemRepository
import io.github.tledkov.hikelists.domain.Category
import io.github.tledkov.hikelists.domain.InventoryItem
import kotlinx.coroutines.launch

class InventoryViewModel(
    private val app: Application,
    private val inventoryItemRepository: InventoryItemRepository,
    private val categoryRepository: CategoryRepository
) : AndroidViewModel(app) {

    var tabs: MutableList<TabData> = mutableListOf()
    var tabsByCategoryId: MutableMap<Int, TabData> = mutableMapOf()

    var categories: MutableList<Category> = mutableListOf()
    val categoriesLd: LiveData<List<Category>> = categoryRepository.getAllCategories().asLiveData()

    var allItems: MutableList<InventoryItem> = mutableListOf()
    val allItemsLd: LiveData<List<InventoryItem>> =
        inventoryItemRepository.getAllItems().asLiveData()

    /** Поисковый запрос (фаза 5.2): подстрока в имени, без учёта регистра. */
    private var searchQuery: String = ""

    /** Режим сортировки (фаза 5.3). */
    private var sortMode: SortMode = SortMode.NAME_ASC

    /** Уведомление вкладкам о том, что фильтр/сортировка изменились. */
    val searchQueryLd = MutableLiveData("")
    val sortModeLd = MutableLiveData(SortMode.NAME_ASC)

    var editingItem: InventoryItem? = null

    fun currentSearchQuery(): String = searchQuery

    fun currentSortMode(): SortMode = sortMode

    fun setSearchQuery(query: String) {
        if (searchQuery == query) return
        // ВАЖНО: сначала пересобираем табы, только потом уведомляем наблюдателей —
        // LiveData рассылает синхронно, и вкладки иначе перечитают старые табы.
        searchQuery = query
        updateTabs()
        searchQueryLd.value = query
    }

    fun setSortMode(mode: SortMode) {
        if (sortMode == mode) return
        sortMode = mode
        updateTabs()
        sortModeLd.value = mode
    }

    fun updateCategories(cats: List<Category>) {
        categories = cats.toMutableList()

        updateTabs()
    }

    private fun updateTabs() {
        val query = searchQuery
        val mode = sortMode

        val visible = allItems
            .asSequence()
            .filter { query.isEmpty() || it.name.contains(query, ignoreCase = true) }
            .sortedWith(sortComparator(mode))
            .toMutableList()

        tabs.clear()
        tabsByCategoryId.clear()

        tabs.add(
            TabData(app.resources.getString(R.string.category_all_items)).apply {
                items.addAll(visible)
            }
        )

        categories.forEach { category ->
            val tab = TabData(category)
            tab.items.addAll(visible.filter { it.category?.id == category.id })
            tabs.add(tab)
            tabsByCategoryId[category.id] = tab
        }
    }

    private fun sortComparator(mode: SortMode): Comparator<InventoryItem> = when (mode) {
        SortMode.NAME_ASC -> compareBy { it.name.lowercase() }
        SortMode.NAME_DESC -> compareByDescending { it.name.lowercase() }
        SortMode.WEIGHT_ASC -> compareBy { it.weight.weightGr }
        SortMode.WEIGHT_DESC -> compareByDescending { it.weight.weightGr }
    }

    fun updateAllItems(items: List<InventoryItem>) {
        allItems = items.toMutableList()

        updateTabs()
    }

    fun upsertItem(item: InventoryItem) {
        viewModelScope.launch {
            inventoryItemRepository.upsert(item)
        }
    }

    fun deleteItem(itemId: Int) {
        viewModelScope.launch {
            inventoryItemRepository.delete(itemId)
        }
    }

    class TabData(
        val category: Category?,
        val name: String?,
        val items: MutableList<InventoryItem> = mutableListOf()
    ) {
        constructor(category: Category) : this(
            category,
            null
        )

        constructor(name: String) : this(
            null,
            name
        )

        fun name(): String {
            return if (name != null) {
                return name
            } else {
                category!!.name
            }
        }
    }
}