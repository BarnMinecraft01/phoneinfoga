package com.phoneinfoga.android.core

import com.phoneinfoga.mobile.Mobile
import com.phoneinfoga.mobile.ScanCallback
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.channels.trySendBlocking
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.withContext
import kotlinx.serialization.decodeFromString
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.JsonElement

/**
 * Kotlin façade over the gomobile bindings in `mobile/phoneinfoga.go`.
 *
 * Every call crosses into Go and blocks, so all of them are dispatched onto
 * [io]. Structured payloads travel as JSON strings because gomobile only
 * supports a narrow set of types across the boundary.
 */
class PhoneInfogaEngine(
    private val io: CoroutineDispatcher = Dispatchers.IO,
) {

    /** Version of the Go engine this build was compiled against. */
    fun version(): String = Mobile.getVersion()

    /**
     * Cheap syntactic check: does the input look like a phone number at all?
     * Safe to call on every keystroke.
     */
    fun isWellFormed(input: String): Boolean = Mobile.isWellFormed(input)

    /**
     * Full libphonenumber validation. Still offline, but heavier than
     * [isWellFormed], so it runs off the main thread.
     */
    suspend fun isValid(input: String): Boolean = withContext(io) { Mobile.isValid(input) }

    /** Parses and normalises a number without contacting anything. */
    suspend fun parse(input: String): Result<NumberInfo> = withContext(io) {
        runCatching { PhoneInfogaJson.decodeFromString<NumberInfo>(Mobile.parse(input)) }
    }

    /** Lists the scanners that would run under [options]. */
    suspend fun scanners(options: ScanOptions = ScanOptions()): Result<List<ScannerInfo>> =
        withContext(io) {
            runCatching {
                val payload = Mobile.listScanners(PhoneInfogaJson.encodeToString(options))
                PhoneInfogaJson.decodeFromString<List<ScannerInfo>>(payload)
            }
        }

    /**
     * Runs every enabled scanner, emitting each outcome as it lands so the UI
     * can fill in progressively.
     *
     * Cancelling the returned flow stops delivery of further events, but the
     * underlying Go call is a blocking JNI invocation with no cancellation
     * hook: in-flight HTTP requests run to completion in the background and
     * their results are discarded.
     */
    fun scan(input: String, options: ScanOptions = ScanOptions()): Flow<ScanEvent> = callbackFlow {
        val callback = object : ScanCallback {
            override fun onScannerStarted(name: String) {
                trySendBlocking(ScanEvent.Started(name))
            }

            override fun onScannerResult(name: String, resultJSON: String) {
                val payload = runCatching {
                    PhoneInfogaJson.decodeFromString<JsonElement>(resultJSON)
                }.getOrElse {
                    trySendBlocking(
                        ScanEvent.Failed(name, "Malformed scanner payload: ${it.message}"),
                    )
                    return
                }
                trySendBlocking(ScanEvent.Result(name, payload))
            }

            override fun onScannerError(name: String, message: String) {
                trySendBlocking(ScanEvent.Failed(name, message))
            }

            override fun onScannerSkipped(name: String, reason: String) {
                trySendBlocking(ScanEvent.Skipped(name, reason))
            }

            override fun onComplete(reportJSON: String) {
                val report = runCatching {
                    PhoneInfogaJson.decodeFromString<ScanReport>(reportJSON)
                }.getOrElse {
                    trySendBlocking(ScanEvent.Fatal("Malformed report: ${it.message}"))
                    return
                }
                trySendBlocking(ScanEvent.Completed(report))
            }

            override fun onFailure(message: String) {
                trySendBlocking(ScanEvent.Fatal(message))
            }
        }

        withContext(io) {
            Mobile.scanWithCallback(input, PhoneInfogaJson.encodeToString(options), callback)
        }

        close()
        awaitClose { /* Nothing to unregister: the Go call has already returned. */ }
    }.flowOn(io)
}
