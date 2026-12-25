package io.github.tledkov.hikelists.ui.inventory

import android.view.Menu
import android.view.MenuItem
import android.view.View
import android.widget.PopupMenu
import androidx.appcompat.widget.SearchView
import io.github.tledkov.hikelists.R

/**
 * Подключает поиск (SearchView в тулбаре) и сортировку (PopupMenu с радио-опциями)
 * к общему каталогу `InventoryViewModel`. Используется экраном инвентаря и пикером.
 */
object InventoryMenus {

    fun setupSearchAndSort(menu: Menu, sortAnchor: View, vm: InventoryViewModel) {
        setupSearch(menu, vm)
        setupSort(menu, sortAnchor, vm)
    }

    private fun setupSearch(menu: Menu, vm: InventoryViewModel) {
        val searchItem = menu.findItem(R.id.action_search) ?: return
        val searchView = searchItem.actionView as? SearchView ?: return

        searchView.queryHint = searchView.context.getString(R.string.search_hint)
        searchView.setMaxWidth(Integer.MAX_VALUE)

        searchView.setOnQueryTextListener(object : SearchView.OnQueryTextListener {
            override fun onQueryTextSubmit(query: String?): Boolean = true

            override fun onQueryTextChange(newText: String?): Boolean {
                vm.setSearchQuery(newText.orEmpty())
                return true
            }
        })

        // Сворачивание поиска сбрасывает фильтр — иначе вкладки останутся отфильтрованными.
        searchItem.setOnActionExpandListener(object : MenuItem.OnActionExpandListener {
            override fun onMenuItemActionExpand(item: MenuItem): Boolean = true

            override fun onMenuItemActionCollapse(item: MenuItem): Boolean {
                vm.setSearchQuery("")
                return true
            }
        })

        // Восстанавливаем введённый запрос, если он уже был (общее состояние каталога).
        val current = vm.currentSearchQuery()
        if (current.isNotEmpty()) {
            searchItem.expandActionView()
            searchView.setQuery(current, false)
        }
    }

    private fun setupSort(menu: Menu, anchor: View, vm: InventoryViewModel) {
        val sortItem = menu.findItem(R.id.action_sort) ?: return
        sortItem.setOnMenuItemClickListener {
            showSortPopup(anchor, vm)
            true
        }
    }

    private fun showSortPopup(anchor: View, vm: InventoryViewModel) {
        val popup = PopupMenu(anchor.context, anchor)
        popup.menuInflater.inflate(R.menu.menu_sort, popup.menu)

        when (vm.currentSortMode()) {
            SortMode.NAME_ASC -> popup.menu.findItem(R.id.sort_name_asc).isChecked = true
            SortMode.NAME_DESC -> popup.menu.findItem(R.id.sort_name_desc).isChecked = true
            SortMode.WEIGHT_ASC -> popup.menu.findItem(R.id.sort_weight_asc).isChecked = true
            SortMode.WEIGHT_DESC -> popup.menu.findItem(R.id.sort_weight_desc).isChecked = true
        }

        popup.setOnMenuItemClickListener { item ->
            val mode = when (item.itemId) {
                R.id.sort_name_desc -> SortMode.NAME_DESC
                R.id.sort_weight_asc -> SortMode.WEIGHT_ASC
                R.id.sort_weight_desc -> SortMode.WEIGHT_DESC
                else -> SortMode.NAME_ASC
            }
            vm.setSortMode(mode)
            true
        }

        popup.show()
    }
}
