package com.phoneinfoga.android.core

import kotlinx.serialization.json.JsonElement

/** Incremental progress emitted while a scan runs. */
sealed interface ScanEvent {
    /** A scanner is about to run. */
    data class Started(val scanner: String) : ScanEvent

    /** A scanner produced a payload. */
    data class Result(val scanner: String, val payload: JsonElement) : ScanEvent

    /** A scanner declined to run, e.g. missing API key or unsupported country. */
    data class Skipped(val scanner: String, val reason: String) : ScanEvent

    /** A scanner ran and failed. */
    data class Failed(val scanner: String, val message: String) : ScanEvent

    /** Every scanner finished; carries the aggregated report. */
    data class Completed(val report: ScanReport) : ScanEvent

    /** The scan never started, e.g. the number could not be parsed. */
    data class Fatal(val message: String) : ScanEvent
}
