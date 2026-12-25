package io.github.tledkov.hikelists.ui.picker

import android.app.Application
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.createSavedStateHandle
import androidx.lifecycle.viewmodel.CreationExtras

class ItemPickerViewModelFactory(
    private val app: Application,
) : ViewModelProvider.AndroidViewModelFactory() {

    override fun <T : ViewModel> create(modelClass: Class<T>, extras: CreationExtras): T {
        return create(modelClass)
    }

    override fun <T : ViewModel> create(modelClass: Class<T>): T {
        if (modelClass.isAssignableFrom(ItemPickerViewModel::class.java)) {
            @Suppress("UNCHECKED_CAST")
            return ItemPickerViewModel(app) as T
        }
        throw IllegalArgumentException("Unknown ViewModel class")
    }
}
