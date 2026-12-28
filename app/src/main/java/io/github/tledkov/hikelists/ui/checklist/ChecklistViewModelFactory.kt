package io.github.tledkov.hikelists.ui.checklist

import android.app.Application
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewmodel.CreationExtras
import io.github.tledkov.hikelists.data.InventoryListRepository

class ChecklistViewModelFactory(
    private val app: Application,
    private val inventoryListRepository: InventoryListRepository,
    private val listId: Int,
) : ViewModelProvider.AndroidViewModelFactory() {

    override fun <T : ViewModel> create(modelClass: Class<T>, extras: CreationExtras): T {
        return create(modelClass)
    }

    override fun <T : ViewModel> create(modelClass: Class<T>): T {
        if (modelClass.isAssignableFrom(ChecklistViewModel::class.java)) {
            @Suppress("UNCHECKED_CAST")
            return ChecklistViewModel(app, inventoryListRepository, listId) as T
        }
        throw IllegalArgumentException("Unknown ViewModel class")
    }
}
