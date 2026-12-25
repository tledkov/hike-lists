package io.github.tledkov.hikelists.ui.picker

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.LiveData
import androidx.lifecycle.MutableLiveData

/**
 * Множество выбранных предметов (item id) на экране добавления предметов в список.
 * Activity scope: вкладки-категории видят одно и то же выделение.
 */
class ItemPickerViewModel(
    app: Application,
) : AndroidViewModel(app) {

    private val _selectedIds = MutableLiveData<Set<Int>>(emptySet())
    val selectedIdsLd: LiveData<Set<Int>> = _selectedIds

    /**
     * Инициализация выбора при входе на экран: предметы, уже лежащие в
     * редактируемом списке, показываются отмеченными (Q1 -> вариант A).
     */
    fun setSelected(ids: Set<Int>) {
        _selectedIds.value = ids
    }

    fun toggle(itemId: Int) {
        val current = _selectedIds.value ?: emptySet()
        _selectedIds.value = if (itemId in current) current - itemId else current + itemId
    }

    fun clear() {
        _selectedIds.value = emptySet()
    }
}
