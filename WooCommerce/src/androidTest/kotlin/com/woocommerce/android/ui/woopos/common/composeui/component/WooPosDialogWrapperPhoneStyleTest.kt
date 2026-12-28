package com.woocommerce.android.ui.woopos.common.composeui.component

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.DeviceConfigurationOverride
import androidx.compose.ui.test.ForcedSize
import androidx.compose.ui.test.WindowInsets
import androidx.compose.ui.test.WindowSize
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.click
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.isDisplayed
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeDown
import androidx.compose.ui.test.then
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.core.view.WindowInsetsCompat
import androidx.test.espresso.Espresso
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.woocommerce.android.R
import com.woocommerce.android.ui.woopos.common.composeui.designsystem.WooPosTheme
import com.woocommerce.android.ui.woopos.common.composeui.designsystem.WooPosTypography
import com.woocommerce.android.ui.woopos.common.composeui.modifier.LocalWooPosUserActivity
import com.woocommerce.android.ui.woopos.root.LocalWooPosLocked
import org.assertj.core.api.Assertions.assertThat
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class WooPosDialogWrapperPhoneStyleTest {

    @get:Rule
    val composeTestRule = createComposeRule()

    private val context = InstrumentationRegistry.getInstrumentation().targetContext

    private var behindClicks = 0
    private var backClicks = 0
    private var closeClicks = 0
    private var dismissRequests = 0
    private var contentClicks = 0

    @Test
    fun fullScreen_tapDuringSlideIn_doesNotReachContentBehind() {
        val isVisible = mutableStateOf(false)
        setContent(phoneStyle = WooPosPhoneModalStyle.FullScreen, isVisible = isVisible)
        composeTestRule.mainClock.autoAdvance = false

        isVisible.value = true
        composeTestRule.mainClock.advanceTimeBy(MID_TRANSITION_MS)
        composeTestRule.onNodeWithTag(BEHIND_TAG).performClick()

        assertThat(behindClicks).isZero()
    }

    @Test
    fun fullScreen_afterExit_tapReachesContentBehind() {
        val isVisible = mutableStateOf(true)
        setContent(phoneStyle = WooPosPhoneModalStyle.FullScreen, isVisible = isVisible)
        composeTestRule.mainClock.autoAdvance = false

        isVisible.value = false
        composeTestRule.mainClock.advanceTimeBy(MID_TRANSITION_MS)
        composeTestRule.onNodeWithTag(BEHIND_TAG).performClick()
        composeTestRule.mainClock.advanceTimeBy(AFTER_TRANSITION_MS)
        composeTestRule.onNodeWithTag(BEHIND_TAG).performClick()

        assertThat(behindClicks).isEqualTo(1)
        composeTestRule.onNodeWithText(TITLE).assertDoesNotExist()
    }

    @Test
    fun fullScreen_headerBackAndClose_runSeparateActions() {
        setContent(
            phoneStyle = WooPosPhoneModalStyle.FullScreen,
            header = mutableStateOf(backAndClose())
        )

        composeTestRule.onNodeWithContentDescription(context.getString(R.string.back)).performClick()
        composeTestRule.onNodeWithContentDescription(context.getString(R.string.close)).performClick()

        assertThat(backClicks).isEqualTo(1)
        assertThat(closeClicks).isEqualTo(1)
        assertThat(dismissRequests).isZero()
    }

    @Test
    fun fullScreen_backAppears_titleKeepsItsBounds() {
        val header = mutableStateOf<WooPosModalHeader>(close())
        setContent(phoneStyle = WooPosPhoneModalStyle.FullScreen, header = header)
        val closeOnlyBounds = composeTestRule.onNodeWithText(TITLE).getUnclippedBoundsInRoot()

        header.value = backAndClose()
        composeTestRule.waitForIdle()

        assertThat(composeTestRule.onNodeWithText(TITLE).getUnclippedBoundsInRoot()).isEqualTo(closeOnlyBounds)
    }

    @Test
    fun fullScreen_systemBackWithStepBack_runsStepBack() {
        setContent(
            phoneStyle = WooPosPhoneModalStyle.FullScreen,
            header = mutableStateOf(backAndClose())
        )

        Espresso.pressBack()
        composeTestRule.waitForIdle()

        assertThat(backClicks).isEqualTo(1)
        assertThat(dismissRequests).isZero()
    }

    @Test
    fun fullScreen_systemBackWithoutStepBack_requestsDismiss() {
        setContent(phoneStyle = WooPosPhoneModalStyle.FullScreen)

        Espresso.pressBack()
        composeTestRule.waitForIdle()

        assertThat(dismissRequests).isEqualTo(1)
        composeTestRule.onNodeWithContentDescription(context.getString(R.string.back)).assertDoesNotExist()
    }

    @Test
    fun bottomSheet_withCloseHeader_showsCloseButton() {
        setContent(phoneStyle = WooPosPhoneModalStyle.BottomSheet, showClose = true)

        composeTestRule.onNodeWithText(CONTENT).assertExists()
        composeTestRule.onNodeWithContentDescription(context.getString(R.string.close)).assertIsDisplayed()
    }

    @Test
    fun bottomSheet_lockDismissesOnce() {
        val locked = mutableStateOf(false)
        setContent(phoneStyle = WooPosPhoneModalStyle.BottomSheet, locked = locked)

        composeTestRule.runOnIdle { locked.value = true }
        composeTestRule.runOnIdle { assertThat(dismissRequests).isEqualTo(1) }
    }

    @Test
    fun bottomSheet_contentTouch_reportsActivityAndRunsAction() {
        var activityReports = 0
        var buttonClicks = 0
        composeTestRule.setContent {
            CompositionLocalProvider(LocalWooPosUserActivity provides { activityReports++ }) {
                WooPosTheme {
                    WooPosBottomSheet(isVisible = true, canDismiss = true, onDismissRequest = {}) {
                        WooPosButton(text = CONTENT, onClick = { buttonClicks++ })
                    }
                }
            }
        }

        val action = composeTestRule.onNodeWithText(CONTENT)
        composeTestRule.waitUntil(timeoutMillis = 5_000) { action.isDisplayed() }
        action.performTouchInput { click() }

        composeTestRule.runOnIdle {
            assertThat(buttonClicks).isEqualTo(1)
            assertThat(activityReports).isEqualTo(1)
        }
    }

    @Test
    fun bottomSheet_systemBack_requestsDismiss() {
        setContent(phoneStyle = WooPosPhoneModalStyle.BottomSheet)

        Espresso.pressBack()
        composeTestRule.waitForIdle()

        assertThat(dismissRequests).isEqualTo(1)
    }

    @Test
    fun bottomSheet_dismissNotAllowed_staysUntilTheCallerHidesIt() {
        val isVisible = mutableStateOf(true)
        val canDismiss = mutableStateOf(true)
        setBottomSheet(isVisible, canDismiss)
        composeTestRule.runOnIdle { canDismiss.value = false }

        Espresso.pressBack()
        composeTestRule.onNodeWithText(CONTENT).performTouchInput { swipeDown(endY = bottom + SWIPE_DISTANCE) }
        composeTestRule.waitForIdle()

        assertThat(dismissRequests).isZero()
        composeTestRule.onNodeWithText(CONTENT).assertIsDisplayed()

        composeTestRule.runOnIdle { isVisible.value = false }
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithText(CONTENT).assertDoesNotExist()
        assertThat(dismissRequests).isZero()
    }

    @Test
    fun bottomSheet_reopenedWhileHiding_isShownAgain() {
        val isVisible = mutableStateOf(true)
        setBottomSheet(isVisible)
        composeTestRule.waitForIdle()
        val openBounds = composeTestRule.onNodeWithText(CONTENT).getUnclippedBoundsInRoot()

        composeTestRule.mainClock.autoAdvance = false
        isVisible.value = false
        composeTestRule.mainClock.advanceTimeBy(MID_TRANSITION_MS)
        isVisible.value = true
        composeTestRule.mainClock.autoAdvance = true
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithText(CONTENT).assertIsDisplayed()
        assertThat(composeTestRule.onNodeWithText(CONTENT).getUnclippedBoundsInRoot()).isEqualTo(openBounds)
    }

    @Test
    fun bottomSheet_tapWhileHiding_isIgnored() {
        val isVisible = mutableStateOf(true)
        setBottomSheet(isVisible)
        composeTestRule.waitForIdle()

        composeTestRule.mainClock.autoAdvance = false
        isVisible.value = false
        composeTestRule.mainClock.advanceTimeBy(HIDE_STARTED_MS)
        composeTestRule.onNodeWithText(CONTENT).performTouchInput { click() }
        composeTestRule.mainClock.autoAdvance = true
        composeTestRule.waitForIdle()

        assertThat(contentClicks).isZero()
        composeTestRule.onNodeWithText(CONTENT).assertDoesNotExist()
    }

    private fun setBottomSheet(
        isVisible: MutableState<Boolean>,
        canDismiss: MutableState<Boolean> = mutableStateOf(true),
    ) {
        composeTestRule.setContent {
            WooPosTheme {
                WooPosBottomSheet(
                    isVisible = isVisible.value,
                    canDismiss = canDismiss.value,
                    onDismissRequest = { dismissRequests++ },
                ) {
                    WooPosButton(text = CONTENT, onClick = { contentClicks++ })
                }
            }
        }
    }

    @Test
    fun tablet_fullScreenStyle_showsCenterDialogWithHeaderButtonsAndTitle() {
        setContent(
            phoneStyle = WooPosPhoneModalStyle.FullScreen,
            size = TABLET_SIZE,
            header = mutableStateOf(backAndClose()),
        )

        composeTestRule.onNodeWithText(CONTENT).assertExists()
        composeTestRule.onNodeWithText(TITLE).assertExists()
        composeTestRule.onNodeWithContentDescription(context.getString(R.string.back)).performClick()
        composeTestRule.onNodeWithContentDescription(context.getString(R.string.close)).performClick()

        assertThat(backClicks).isEqualTo(1)
        assertThat(closeClicks).isEqualTo(1)
    }

    @Test
    fun tablet_bottomSheetStyle_showsCenterDialogWithClose() {
        setContent(phoneStyle = WooPosPhoneModalStyle.BottomSheet, size = TABLET_SIZE, showClose = true)

        composeTestRule.onNodeWithText(CONTENT).assertExists()
        composeTestRule.onNodeWithContentDescription(context.getString(R.string.close)).performClick()

        assertThat(closeClicks).isEqualTo(1)
    }

    @Test
    fun tablet_fixedHeight_longerStep_keepsTheButtonInPlace() {
        val text = mutableStateOf(CONTENT)
        composeTestRule.setContent {
            ForcedWindow(TABLET_SIZE) {
                WooPosDialogWrapper(
                    isVisible = true,
                    dialogBackgroundContentDescription = SCRIM_DESCRIPTION,
                    size = WooPosModalSize.Medium,
                    height = WooPosModalHeight.Fixed,
                    header = close(),
                    onDismissRequest = {},
                ) {
                    WooPosModalStepTransition(step = text.value, label = "step") { stepText ->
                        WooPosConnectionDialogContent(
                            actions = { WooPosButton(text = ACTION, onClick = {}) },
                        ) {
                            WooPosText(text = stepText, style = WooPosTypography.BodyLarge)
                        }
                    }
                }
            }
        }
        val shortStepBounds = composeTestRule.onNodeWithText(ACTION).getUnclippedBoundsInRoot()

        text.value = List(size = 6) { CONTENT }.joinToString("\n")
        composeTestRule.waitForIdle()

        assertThat(composeTestRule.onNodeWithText(ACTION).getUnclippedBoundsInRoot()).isEqualTo(shortStepBounds)
    }

    @Test
    fun tablet_titleHeader_showsTitleWithoutButtons() {
        setContent(
            phoneStyle = WooPosPhoneModalStyle.Dialog,
            size = TABLET_SIZE,
            header = mutableStateOf(WooPosModalHeader.Title(TITLE)),
        )

        composeTestRule.onNodeWithText(TITLE).assertExists()
        composeTestRule.onNodeWithContentDescription(context.getString(R.string.close)).assertDoesNotExist()
        composeTestRule.onNodeWithContentDescription(context.getString(R.string.back)).assertDoesNotExist()
    }

    @Test
    fun tablet_noneHeader_showsNoTitle() {
        setContent(
            phoneStyle = WooPosPhoneModalStyle.Dialog,
            size = TABLET_SIZE,
            header = mutableStateOf(WooPosModalHeader.None),
        )

        composeTestRule.onNodeWithText(CONTENT).assertExists()
        composeTestRule.onNodeWithText(TITLE).assertDoesNotExist()
    }

    @Test
    fun tablet_titleHeader_systemBack_requestsDismiss() {
        setContent(
            phoneStyle = WooPosPhoneModalStyle.Dialog,
            size = TABLET_SIZE,
            header = mutableStateOf(WooPosModalHeader.Title(TITLE)),
        )

        Espresso.pressBack()
        composeTestRule.waitForIdle()

        assertThat(dismissRequests).isEqualTo(1)
    }

    private fun setContent(
        phoneStyle: WooPosPhoneModalStyle,
        isVisible: MutableState<Boolean> = mutableStateOf(true),
        size: DpSize = PHONE_SIZE,
        showClose: Boolean = phoneStyle !is WooPosPhoneModalStyle.BottomSheet,
        header: MutableState<WooPosModalHeader> = mutableStateOf(
            when (showClose) {
                true -> close()
                false -> WooPosModalHeader.None
            }
        ),
        locked: MutableState<Boolean> = mutableStateOf(false),
    ) {
        composeTestRule.setContent {
            CompositionLocalProvider(LocalWooPosLocked provides locked.value) {
                ForcedWindow(size) {
                    Box(modifier = Modifier.fillMaxSize()) {
                        WooPosButton(
                            modifier = Modifier.testTag(BEHIND_TAG),
                            text = "Behind",
                            onClick = { behindClicks++ },
                        )
                        WooPosDialogWrapper(
                            isVisible = isVisible.value,
                            dialogBackgroundContentDescription = SCRIM_DESCRIPTION,
                            size = WooPosModalSize.Medium,
                            height = WooPosModalHeight.Hug,
                            phoneStyle = phoneStyle,
                            header = header.value,
                            onDismissRequest = { dismissRequests++ },
                        ) {
                            WooPosText(text = CONTENT, style = WooPosTypography.BodyLarge)
                        }
                    }
                }
            }
        }
    }

    @Composable
    private fun ForcedWindow(size: DpSize, content: @Composable () -> Unit) {
        val configuration = DeviceConfigurationOverride.ForcedSize(size) then
            DeviceConfigurationOverride.WindowSize(size) then
            DeviceConfigurationOverride.WindowInsets(WindowInsetsCompat.CONSUMED)
        DeviceConfigurationOverride(configuration) { WooPosTheme(content = content) }
    }

    private fun close() = WooPosModalHeader.Close(WooPosModalHeader.Action(onClick = { closeClicks++ }), title = TITLE)

    private fun backAndClose() = WooPosModalHeader.BackAndClose(
        back = WooPosModalHeader.Action(onClick = { backClicks++ }),
        close = WooPosModalHeader.Action(onClick = { closeClicks++ }),
        title = TITLE,
    )

    private companion object {
        const val TITLE = "Modal title"
        const val CONTENT = "Modal content"
        const val ACTION = "Next"
        const val BEHIND_TAG = "behind"
        const val SCRIM_DESCRIPTION = "Scrim"
        const val MID_TRANSITION_MS = 100L
        const val HIDE_STARTED_MS = 32L
        const val SWIPE_DISTANCE = 600f
        const val AFTER_TRANSITION_MS = 1_000L
        val PHONE_SIZE = DpSize(400.dp, 800.dp)
        val TABLET_SIZE = DpSize(1280.dp, 800.dp)
    }
}
