package io.github.tledkov.hikelists.ui.settings

import android.app.Application
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.createSavedStateHandle
import androidx.lifecycle.viewmodel.CreationExtras
import io.github.tledkov.hikelists.data.backup.BackupRepository

class SettingsViewModelFactory(
    private val app: Application,
    private val backupRepository: BackupRepository,
) : ViewModelProvider.AndroidViewModelFactory() {

    override fun <T : ViewModel> create(modelClass: Class<T>, extras: CreationExtras): T {
        return create(modelClass)
    }

    override fun <T : ViewModel> create(modelClass: Class<T>): T {
        if (modelClass.isAssignableFrom(SettingsViewModel::class.java)) {
            @Suppress("UNCHECKED_CAST")
            return SettingsViewModel(app, backupRepository) as T
        }
        throw IllegalArgumentException("Unknown ViewModel class")
    }
}
