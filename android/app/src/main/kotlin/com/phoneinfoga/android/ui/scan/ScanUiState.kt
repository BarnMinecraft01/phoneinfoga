package com.phoneinfoga.android.ui.scan

import com.phoneinfoga.android.core.NumberInfo
import com.phoneinfoga.android.core.ScanReport
import kotlinx.serialization.json.JsonElement

enum class ScannerStatus { PENDING, RUNNING, SUCCEEDED, SKIPPED, FAILED }

data class ScannerState(
    val name: String,
    val description: String = "",
    val status: ScannerStatus = ScannerStatus.PENDING,
    /** Populated when [status] is [ScannerStatus.SUCCEEDED]. */
    val payload: JsonElement? = null,
    /** Skip reason or error message. */
    val message: String? = null,
)

data class ScanUiState(
    val input: String = "",
    /** True once the user has typed something that cannot be a phone number. */
    val inputInvalid: Boolean = false,
    val isScanning: Boolean = false,
    val number: NumberInfo? = null,
    val scanners: List<ScannerState> = emptyList(),
    val report: ScanReport? = null,
    /** Set when the scan could not start at all. */
    val fatalError: String? = null,
) {
    val canScan: Boolean get() = input.isNotBlank() && !inputInvalid && !isScanning

    val hasOutput: Boolean get() = number != null || scanners.isNotEmpty() || fatalError != null
}
