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

    /**
     * Мультиселект (массовые операции): выбранные предметы. Пустое множество —
     * режим выключен; шапка-«CAB» и подсветка строк живут по этому же источнику.
     */
    private val _selectedIds = MutableLiveData<Set<Int>>(emptySet())
    val selectedIdsLd: LiveData<Set<Int>> = _selectedIds

    /** Долгий тап: вход в режим выбора, первым выбранным — предмет под пальцем. */
    fun startSelection(itemId: Int) {
        _selectedIds.value = setOf(itemId)
    }

    fun toggleSelection(itemId: Int) {
        val current = _selectedIds.value ?: emptySet()
        _selectedIds.value = if (itemId in current) current - itemId else current + itemId
    }

    /** Снятие последнего предмета тоже закрывает режим (пустое множество). */
    fun clearSelection() {
        // No-op при пустом выборе: LiveData разошлёт то же значение, и тулбар
        // перестроится зря (например, на каждый onTabSelected).
        if (_selectedIds.value.isNullOrEmpty()) return
        _selectedIds.value = emptySet()
    }

    /** Массовое удаление; выбор снимаем сразу, чтобы CAB ушёл до прихода БД. */
    fun deleteSelectedItems() {
        val ids = _selectedIds.value.orEmpty().toList()
        clearSelection()
        viewModelScope.launch {
            inventoryItemRepository.deleteItems(ids)
        }
    }

    /** Массовая перекатегоризация; null — «без категории». */
    fun recategorizeSelectedItems(categoryId: Int?) {
        val ids = _selectedIds.value.orEmpty().toList()
        clearSelection()
        viewModelScope.launch {
            inventoryItemRepository.recategorizeItems(ids, categoryId)
        }
    }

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
        val visible = CatalogFilter.apply(allItems, searchQuery, sortMode)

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