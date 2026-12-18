package com.woocommerce.android.ui.barcodescanner

import androidx.compose.foundation.focusable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.key.utf16CodePoint
import com.woocommerce.android.util.WooLog
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import org.wordpress.android.fluxc.utils.CurrentTimeProvider

private const val FIRST_PRINTABLE_CHAR_CODE = 32
private const val MIN_BARCODE_LENGTH = 6

fun Modifier.listenForBarcodes(
    onBarcodeEvent: (BarcodeInputDetector.BarcodeResult) -> Unit,
    enabled: Boolean = true
): Modifier = composed {
    val focusRequester = remember { FocusRequester() }
    val coroutineScope = rememberCoroutineScope()
    val detector = remember {
        BarcodeInputDetector(onBarcodeEvent, CurrentTimeProvider(), coroutineScope, MIN_BARCODE_LENGTH)
    }

    LaunchedEffect(enabled) {
        if (enabled) {
            focusRequester.requestFocus()
        } else {
            detector.clear()
        }
    }

    DisposableEffect(Unit) {
        onDispose {
            detector.clear()
        }
    }

    this
        .focusRequester(focusRequester)
        .focusable(enabled)
        .onKeyEvent { keyEvent ->
            if (!enabled) return@onKeyEvent false

            if (keyEvent.type == KeyEventType.KeyDown) {
                val charCode = keyEvent.utf16CodePoint
                if (charCode.isBarcodeInputChar()) {
                    return@onKeyEvent detector.handleKeyInput(charCode.toChar())
                }
            }

            false
        }
}

fun Int.isBarcodeInputChar(): Boolean {
    val isValidChar = this > 0
    val isPrintableOrNewline = this == '\n'.code ||
        this == '\r'.code ||
        this >= FIRST_PRINTABLE_CHAR_CODE
    return isValidChar && isPrintableOrNewline
}

class BarcodeInputDetector(
    private val onBarcodeEvent: (BarcodeResult) -> Unit,
    private val currentTimeProvider: CurrentTimeProvider,
    private val coroutineScope: CoroutineScope,
    private val minBarcodeLength: Int,
) {

    private companion object {
        const val MAX_SCANNER_INTER_CHAR_DELAY_MS = 200L
    }

    private val barcodeBuffer = StringBuilder()
    private var lastCharTime: Long = -1L
    private var scanStartTime: Long = -1L
    private var timeoutJob: Job? = null

    val hasPendingInput: Boolean
        get() = barcodeBuffer.isNotEmpty()

    fun handleKeyInput(char: Char): Boolean {
        val currentTime = currentTimeProvider.currentDate().time

        when (char) {
            '\n', '\r' -> {
                processBarcodeBuffer()
            }

            else -> {
                if (scanStartTime == -1L) {
                    scanStartTime = currentTime
                }
                lastCharTime = currentTime
                barcodeBuffer.append(char)
                startTimeoutTimer()
            }
        }
        return true
    }

    private fun processBarcodeBuffer() {
        cancelTimeoutTimer()
        val scannedBarcode = barcodeBuffer.toString()
        val currentTime = currentTimeProvider.currentDate().time
        val scanDuration = if (scanStartTime != -1L) currentTime - scanStartTime else 0L

        val event = if (scannedBarcode.length >= minBarcodeLength) {
            BarcodeResult.Success(
                barcode = scannedBarcode,
                scanDurationMs = scanDuration
            )
        } else if (scannedBarcode.isNotEmpty()) {
            BarcodeResult.Error(
                barcode = scannedBarcode,
                scanDurationMs = scanDuration,
                failureReason = FailureReason.TOO_SHORT,
            )
        } else {
            null
        }

        event?.let {
            onBarcodeEvent(it)
            WooLog.d(WooLog.T.BARCODE_SCANNER, "Barcode event: $it")
        }

        clear()
    }

    fun clear() {
        barcodeBuffer.clear()
        lastCharTime = -1
        scanStartTime = -1
        cancelTimeoutTimer()
    }

    private fun startTimeoutTimer() {
        cancelTimeoutTimer()
        timeoutJob = coroutineScope.launch {
            delay(MAX_SCANNER_INTER_CHAR_DELAY_MS)
            if (barcodeBuffer.isNotEmpty()) {
                val currentTime = currentTimeProvider.currentDate().time
                val scanDuration = if (scanStartTime != -1L) currentTime - scanStartTime else 0L
                val event = BarcodeResult.Error(
                    barcode = barcodeBuffer.toString(),
                    scanDurationMs = scanDuration,
                    failureReason = FailureReason.NO_TERMINATOR,
                )
                onBarcodeEvent(event)
                WooLog.d(WooLog.T.BARCODE_SCANNER, "Barcode scanning failed: $event")
                clear()
            }
        }
    }

    private fun cancelTimeoutTimer() {
        timeoutJob?.cancel()
        timeoutJob = null
    }

    sealed class BarcodeResult {
        abstract val scanDurationMs: Long
        abstract val barcode: String

        data class Success(
            override val barcode: String,
            override val scanDurationMs: Long,
        ) : BarcodeResult()

        data class Error(
            override val barcode: String,
            override val scanDurationMs: Long,
            val failureReason: FailureReason,
        ) : BarcodeResult()
    }

    enum class FailureReason(val value: String) {
        TOO_SHORT("too_short"),
        NO_TERMINATOR("no_terminator")
    }
}
