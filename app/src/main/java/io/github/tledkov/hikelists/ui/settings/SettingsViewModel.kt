package io.github.tledkov.hikelists.ui.settings

import android.app.Application
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.LiveData
import androidx.lifecycle.MutableLiveData
import androidx.lifecycle.viewModelScope
import io.github.tledkov.hikelists.R
import io.github.tledkov.hikelists.data.backup.BackupRepository
import kotlinx.coroutines.launch

class SettingsViewModel(
    private val app: Application,
    private val backupRepository: BackupRepository,
) : AndroidViewModel(app) {

    /** Сообщение для Toast (текст уже готов к показу). */
    private val _toast = MutableLiveData<String>()
    val toast: LiveData<String> = _toast

    fun backup(uri: Uri) {
        viewModelScope.launch {
            runCatching { backupRepository.backup(uri) }
                .onSuccess { _toast.value = app.getString(R.string.backup_saved) }
                .onFailure {
                    _toast.value = app.getString(
                        R.string.backup_error_prefix,
                        it.message ?: it.javaClass.simpleName
                    )
                }
        }
    }

    fun restore(uri: Uri) {
        viewModelScope.launch {
            runCatching { backupRepository.restore(uri) }
                .onSuccess { _toast.value = app.getString(R.string.data_restored) }
                .onFailure {
                    _toast.value = app.getString(
                        R.string.backup_error_prefix,
                        it.message ?: it.javaClass.simpleName
                    )
                }
        }
    }

    fun importEquipment(uri: Uri) {
        viewModelScope.launch {
            runCatching { backupRepository.importEquipment(uri) }
                .onSuccess { count ->
                    _toast.value = app.getString(R.string.equipment_imported, count)
                }
                .onFailure {
                    _toast.value = app.getString(
                        R.string.backup_error_prefix,
                        it.message ?: it.javaClass.simpleName
                    )
                }
        }
    }
}
