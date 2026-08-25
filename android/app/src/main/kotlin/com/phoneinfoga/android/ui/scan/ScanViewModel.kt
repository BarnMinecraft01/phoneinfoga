package com.phoneinfoga.android.ui.scan

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.phoneinfoga.android.core.PhoneInfogaEngine
import com.phoneinfoga.android.core.PrettyJson
import com.phoneinfoga.android.core.ScanEvent
import com.phoneinfoga.android.core.ScannerInfo
import com.phoneinfoga.android.data.Settings
import com.phoneinfoga.android.data.SettingsRepository
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.serialization.encodeToString

class ScanViewModel(
    private val engine: PhoneInfogaEngine,
    private val settings: SettingsRepository,
) : ViewModel() {

    private val _uiState = MutableStateFlow(ScanUiState())
    val uiState: StateFlow<ScanUiState> = _uiState.asStateFlow()

    private var scanJob: Job? = null

    /** Descriptions are fetched once and reused to label the result cards. */
    private var scannerCatalog: List<ScannerInfo> = emptyList()

    init {
        viewModelScope.launch {
            engine.scanners().onSuccess { scannerCatalog = it }
        }
    }

    fun onInputChanged(value: String) {
        _uiState.update {
            it.copy(
                input = value,
                // Only flag genuinely impossible input while typing; full
                // validation happens when the scan starts.
                inputInvalid = value.isNotBlank() && !engine.isWellFormed(value),
            )
        }
    }

    fun clear() {
        scanJob?.cancel()
        scanJob = null
        _uiState.value = ScanUiState()
    }

    fun cancelScan() {
        scanJob?.cancel()
        scanJob = null
        _uiState.update { state ->
            state.copy(
                isScanning = false,
                scanners = state.scanners.map { scanner ->
                    if (scanner.status == ScannerStatus.RUNNING ||
                        scanner.status == ScannerStatus.PENDING
                    ) {
                        scanner.copy(status = ScannerStatus.SKIPPED, message = "Cancelled")
                    } else {
                        scanner
                    }
                },
            )
        }
    }

    fun scan() {
        val input = _uiState.value.input.trim()
        if (input.isBlank() || scanJob?.isActive == true) return

        scanJob?.cancel()
        scanJob = viewModelScope.launch {
            val current = settings.settings.first()
            val options = current.toScanOptions()

            _uiState.update {
                it.copy(
                    isScanning = true,
                    number = null,
                    report = null,
                    fatalError = null,
                    scanners = pendingScanners(current),
                )
            }

            engine.parse(input).onSuccess { info ->
                _uiState.update { it.copy(number = info) }
            }

            engine.scan(input, options).collect { event -> reduce(event) }

            _uiState.update { it.copy(isScanning = false) }
        }
    }

    private fun reduce(event: ScanEvent) {
        when (event) {
            is ScanEvent.Started -> updateScanner(event.scanner) {
                it.copy(status = ScannerStatus.RUNNING, message = null)
            }

            is ScanEvent.Result -> updateScanner(event.scanner) {
                it.copy(status = ScannerStatus.SUCCEEDED, payload = event.payload, message = null)
            }

            is ScanEvent.Skipped -> updateScanner(event.scanner) {
                it.copy(status = ScannerStatus.SKIPPED, message = event.reason)
            }

            is ScanEvent.Failed -> updateScanner(event.scanner) {
                it.copy(status = ScannerStatus.FAILED, message = event.message)
            }

            is ScanEvent.Completed -> _uiState.update {
                it.copy(number = event.report.number, report = event.report)
            }

            is ScanEvent.Fatal -> _uiState.update {
                it.copy(fatalError = event.message, scanners = emptyList())
            }
        }
    }

    /**
     * Seeds one card per enabled scanner so the list does not jump around as
     * results arrive out of order.
     */
    private fun pendingScanners(settings: Settings): List<ScannerState> {
        val catalog = scannerCatalog.ifEmpty {
            // Fall back to bare names if the catalog lookup has not landed yet.
            DEFAULT_SCANNER_ORDER.map { ScannerInfo(it, "") }
        }
        return catalog
            .filterNot { it.name in settings.disabledScanners }
            .sortedBy { DEFAULT_SCANNER_ORDER.indexOf(it.name).takeIf { i -> i >= 0 } ?: Int.MAX_VALUE }
            .map { ScannerState(name = it.name, description = it.description) }
    }

    private fun updateScanner(name: String, transform: (ScannerState) -> ScannerState) {
        _uiState.update { state ->
            val existing = state.scanners.firstOrNull { it.name == name }
            val scanners = if (existing == null) {
                // A plugin the catalog did not know about; append it.
                state.scanners + transform(ScannerState(name = name))
            } else {
                state.scanners.map { if (it.name == name) transform(it) else it }
            }
            state.copy(scanners = scanners)
        }
    }

    /** Raw report as pretty JSON, for the copy and share actions. */
    fun reportAsJson(): String? {
        val report = _uiState.value.report ?: return null
        return runCatching { PrettyJson.encodeToString(report) }.getOrNull()
    }

    companion object {
        private val DEFAULT_SCANNER_ORDER = listOf(
            "local", "numverify", "ovh", "googlesearch", "googlecse",
        )

        fun factory(
            engine: PhoneInfogaEngine,
            settings: SettingsRepository,
        ): ViewModelProvider.Factory = object : ViewModelProvider.Factory {
            @Suppress("UNCHECKED_CAST")
            override fun <T : ViewModel> create(modelClass: Class<T>): T =
                ScanViewModel(engine, settings) as T
        }
    }
}
