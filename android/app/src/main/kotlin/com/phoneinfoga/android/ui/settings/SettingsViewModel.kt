package com.phoneinfoga.android.ui.settings

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.phoneinfoga.android.core.PhoneInfogaEngine
import com.phoneinfoga.android.core.ScanOptions
import com.phoneinfoga.android.core.ScannerInfo
import com.phoneinfoga.android.data.Settings
import com.phoneinfoga.android.data.SettingsRepository
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class SettingsUiState(
    val settings: Settings = Settings(),
    /** Every scanner the engine knows about, ignoring the disabled filter. */
    val scanners: List<ScannerInfo> = emptyList(),
    val engineVersion: String = "",
)

class SettingsViewModel(
    private val repository: SettingsRepository,
    engine: PhoneInfogaEngine,
) : ViewModel() {

    private val _uiState = MutableStateFlow(SettingsUiState(engineVersion = engine.version()))
    val uiState: StateFlow<SettingsUiState> = _uiState.asStateFlow()

    init {
        viewModelScope.launch {
            // Ask for the unfiltered catalogue so disabled scanners stay listed.
            engine.scanners(ScanOptions()).onSuccess { scanners ->
                _uiState.update { it.copy(scanners = scanners) }
            }
        }
        viewModelScope.launch {
            repository.settings.collect { settings ->
                _uiState.update { it.copy(settings = settings) }
            }
        }
    }

    fun setNumverifyApiKey(value: String) = viewModelScope.launch {
        repository.setNumverifyApiKey(value)
    }

    fun setGoogleApiKey(value: String) = viewModelScope.launch {
        repository.setGoogleApiKey(value)
    }

    fun setGoogleCseCx(value: String) = viewModelScope.launch {
        repository.setGoogleCseCx(value)
    }

    fun setScannerEnabled(scanner: String, enabled: Boolean) = viewModelScope.launch {
        repository.setScannerEnabled(scanner, enabled)
    }

    companion object {
        fun factory(
            repository: SettingsRepository,
            engine: PhoneInfogaEngine,
        ): ViewModelProvider.Factory = object : ViewModelProvider.Factory {
            @Suppress("UNCHECKED_CAST")
            override fun <T : ViewModel> create(modelClass: Class<T>): T =
                SettingsViewModel(repository, engine) as T
        }
    }
}
