package io.github.tledkov.hikelists.ui.food

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.LiveData
import androidx.lifecycle.MutableLiveData

/** Выбор продуктов в вариант меню (activity-scoped, как ItemPickerViewModel). */
class FoodProductPickerViewModel(app: Application) : AndroidViewModel(app) {

    private val _selectedIds = MutableLiveData<Set<Int>>(emptySet())
    val selectedIdsLd: LiveData<Set<Int>> = _selectedIds

    fun setSelected(ids: Set<Int>) {
        _selectedIds.value = ids
    }

    fun toggle(productId: Int) {
        val current = _selectedIds.value ?: emptySet()
        _selectedIds.value = if (productId in current) current - productId else current + productId
    }

    fun clear() {
        _selectedIds.value = emptySet()
    }
}
