package com.woocommerce.android.e2e.helpers.util

import android.graphics.Point
import android.graphics.Rect
import androidx.compose.ui.test.ComposeTimeoutException
import androidx.compose.ui.test.junit4.ComposeTestRule
import androidx.test.espresso.Espresso
import androidx.test.platform.app.InstrumentationRegistry.getInstrumentation
import androidx.test.uiautomator.By
import androidx.test.uiautomator.BySelector
import androidx.test.uiautomator.Condition
import androidx.test.uiautomator.StaleObjectException
import androidx.test.uiautomator.UiDevice
import androidx.test.uiautomator.UiObject2
import java.util.regex.Pattern

internal class ComposeUiAutomator(
    private val composeTestRule: ComposeTestRule? = null,
) {
    private val device = UiDevice.getInstance(getInstrumentation())

    fun find(selector: BySelector): UiObject2? = device.findObject(selector)

    fun waitFor(
        selector: BySelector,
        description: String,
        timeoutMillis: Long = DEFAULT_TIMEOUT_MS,
    ): UiObject2 {
        var result: UiObject2? = null
        waitUntil(
            timeoutMillis = timeoutMillis,
            condition = {
                result = find(selector)
                result != null
            },
            failureMessage = { "$description was not found" },
        )
        return checkNotNull(result) { "$description was not found" }
    }

    fun waitForTag(
        tag: String,
        description: String = "Compose node with tag '$tag'",
    ): UiObject2 = waitFor(By.res(tag), description)

    fun waitForAtLeast(
        selector: BySelector,
        minimumCount: Int,
        description: String,
    ): List<UiObject2> {
        var results = emptyList<UiObject2>()
        waitUntil(
            condition = {
                results = device.findObjects(selector)
                results.size >= minimumCount
            },
            failureMessage = {
                "Expected at least $minimumCount $description, found ${results.size}"
            },
        )
        return results
    }

    fun waitUntil(
        timeoutMillis: Long = DEFAULT_TIMEOUT_MS,
        condition: () -> Boolean,
        failureMessage: () -> String,
    ) {
        if (composeTestRule != null) {
            try {
                composeTestRule.waitUntil(timeoutMillis = timeoutMillis, condition = condition)
            } catch (error: ComposeTimeoutException) {
                throw AssertionError(failureMessage(), error)
            }
        } else {
            check(
                device.wait(
                    Condition<UiDevice, Boolean> {
                        Espresso.onIdle()
                        condition()
                    },
                    timeoutMillis,
                )
            ) {
                failureMessage()
            }
        }
    }

    fun scrollTextIntoView(listTag: String, text: String) {
        scrollIntoView(listTag, By.text(text))
    }

    fun scrollTagIntoView(listTag: String, targetTag: String) {
        scrollIntoView(listTag, By.res(targetTag))
    }

    private fun scrollIntoView(listTag: String, target: BySelector) {
        waitForTag(listTag)
        val listBounds = findVisibleBounds(By.res(listTag)) ?: return
        val initialBounds = findVisibleBounds(target)
        if (initialBounds != null && isTargetVisible(initialBounds, listBounds)) return

        // Never swipe backward at the top of the list: that pulls WCPullToRefreshBox.
        val targetIsClippedAtTop = initialBounds != null && !initialBounds.isEmpty &&
            initialBounds.top <= listBounds.top && initialBounds.height() < EDGE_TOLERANCE_PX
        val scrollDownFirst = !targetIsClippedAtTop
        if (!scrollUntilFound(listTag, target, scrollDown = scrollDownFirst)) {
            scrollUntilFound(listTag, target, scrollDown = !scrollDownFirst)
        }
    }

    private fun scrollUntilFound(listTag: String, target: BySelector, scrollDown: Boolean): Boolean {
        var attempts = 0
        var unchangedSwipes = 0
        while (attempts++ < MAX_SCROLL_SWIPES) {
            val listBounds = findVisibleBounds(By.res(listTag)) ?: return false
            if (listBounds.height() <= 2 * EDGE_TOLERANCE_PX) return false

            val targetBounds = findVisibleBounds(target)
            if (targetBounds != null && isTargetVisible(targetBounds, listBounds)) return true

            val before = viewportSignature(listTag)
            swipeViewport(listBounds, scrollDown)
            waitForIdle()

            val after = viewportSignature(listTag)
            unchangedSwipes = if (before != null && after != null && after == before) unchangedSwipes + 1 else 0
            if (unchangedSwipes >= MAX_UNCHANGED_SWIPES) break
        }
        // A target sitting at the list's end cannot move any further, so accept it when it is still on screen.
        return findVisibleBounds(target)?.isEmpty == false
    }

    private fun isTargetVisible(bounds: Rect, listBounds: Rect): Boolean {
        if (bounds.isEmpty) return false
        val fillsViewport = bounds.top <= listBounds.top + EDGE_TOLERANCE_PX &&
            bounds.bottom >= listBounds.bottom - EDGE_TOLERANCE_PX
        val fitsWithinViewport = bounds.top >= listBounds.top &&
            bounds.bottom <= listBounds.bottom - EDGE_TOLERANCE_PX &&
            bounds.height() >= EDGE_TOLERANCE_PX
        return fillsViewport || fitsWithinViewport
    }

    private fun findVisibleBounds(selector: BySelector): Rect? = try {
        find(selector)?.visibleBounds
    } catch (_: StaleObjectException) {
        null
    }

    private fun viewportSignature(listTag: String): String? = try {
        val list = find(By.res(listTag))
        if (list == null) {
            null
        } else {
            val signatureParts = mutableListOf<String>()
            collectSignatureNodes(list, list.visibleBounds, depth = 0, out = signatureParts)
            signatureParts.joinToString("|")
        }
    } catch (_: StaleObjectException) {
        null
    }

    // Descends into a card that fills the viewport, so scrolling inside it still changes the signature.
    private fun collectSignatureNodes(node: UiObject2, listBounds: Rect, depth: Int, out: MutableList<String>) {
        for (child in node.children) {
            val bounds = child.visibleBounds
            if (bounds.isEmpty) continue
            val fillsViewport = bounds.top <= listBounds.top && bounds.bottom >= listBounds.bottom
            if (fillsViewport && depth < MAX_SIGNATURE_DEPTH && child.children.isNotEmpty()) {
                collectSignatureNodes(child, listBounds, depth + 1, out)
            } else {
                val text = child.firstTextOrNull().orEmpty()
                out += "${child.resourceName.orEmpty()}:$text:${bounds.top}:${bounds.bottom}"
            }
        }
    }

    private fun swipeViewport(listBounds: Rect, scrollDown: Boolean) {
        val margin = (listBounds.height() * SWIPE_MARGIN_FRACTION).toInt()
        val centerX = listBounds.centerX()
        val startY = if (scrollDown) listBounds.bottom - margin else listBounds.top + margin
        val endY = if (scrollDown) listBounds.top + margin else listBounds.bottom - margin
        if (startY == endY) return
        // The third point holds at endY so the drag ends at zero velocity and does not fling.
        device.swipe(
            arrayOf(Point(centerX, startY), Point(centerX, endY), Point(centerX, endY)),
            SWIPE_SEGMENT_STEPS,
        )
    }

    private fun waitForIdle() {
        if (composeTestRule != null) composeTestRule.waitForIdle() else Espresso.onIdle()
    }

    private companion object {
        const val DEFAULT_TIMEOUT_MS = 10_000L
        const val EDGE_TOLERANCE_PX = 16
        const val MAX_SCROLL_SWIPES = 15
        const val MAX_UNCHANGED_SWIPES = 2
        const val MAX_SIGNATURE_DEPTH = 4
        const val SWIPE_MARGIN_FRACTION = 0.25f
        const val SWIPE_SEGMENT_STEPS = 25
    }
}

internal fun composeTestTagWithNumericSuffix(prefix: String): BySelector = By.res(
    Pattern.compile("${Pattern.quote(prefix)}[0-9]+")
)

internal fun UiObject2.allText(): List<String> = buildList {
    text?.takeIf(String::isNotEmpty)?.let(::add)
    contentDescription?.takeIf(String::isNotEmpty)?.let(::add)
    children.forEach { addAll(it.allText()) }
}

private fun UiObject2.firstTextOrNull(): String? =
    text?.takeIf(String::isNotEmpty)
        ?: contentDescription?.takeIf(String::isNotEmpty)
        ?: children.firstNotNullOfOrNull { it.firstTextOrNull() }
