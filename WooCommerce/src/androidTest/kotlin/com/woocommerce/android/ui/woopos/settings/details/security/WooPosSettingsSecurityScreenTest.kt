package com.woocommerce.android.ui.woopos.settings.details.security

import android.graphics.Bitmap
import android.view.ContextThemeWrapper
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.platform.WindowInfo
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.DarkMode
import androidx.compose.ui.test.DeviceConfigurationOverride
import androidx.compose.ui.test.FontScale
import androidx.compose.ui.test.ForcedSize
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.WindowInsets
import androidx.compose.ui.test.WindowSize
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertHeightIsAtLeast
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.click
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.hasScrollAction
import androidx.compose.ui.test.isRoot
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onParent
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performFirstLinkClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.then
import androidx.compose.ui.text.LinkAnnotation
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.core.view.WindowInsetsCompat
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.woocommerce.android.R
import com.woocommerce.android.ui.woopos.common.composeui.designsystem.WooPosBreakpoint
import com.woocommerce.android.ui.woopos.common.composeui.designsystem.WooPosSpacing
import com.woocommerce.android.ui.woopos.common.composeui.designsystem.WooPosTheme
import com.woocommerce.android.ui.woopos.common.composeui.designsystem.currentWooPosBreakpoint
import com.woocommerce.android.ui.woopos.common.composeui.modifier.LocalWooPosUserActivity
import com.woocommerce.android.ui.woopos.common.data.WOO_POS_SECURITY_DOC_URL
import com.woocommerce.android.ui.woopos.roles.WooPosLocalRole
import com.woocommerce.android.ui.woopos.roles.lock.WooPosLockPreferences
import org.assertj.core.api.Assertions.assertThat
import org.assertj.core.data.Offset.offset
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File
import androidx.compose.foundation.layout.WindowInsets as LayoutWindowInsets

@RunWith(AndroidJUnit4::class)
class WooPosSettingsSecurityScreenTest {
    @get:Rule
    val composeTestRule = createComposeRule()

    private val context = InstrumentationRegistry.getInstrumentation().targetContext

    @Test
    fun phoneInactivityPickerOpensFromItsTitleAtLargeText() =
        checkPicker(DpSize(412.dp, 915.dp), 2f, true, WooPosBreakpoint.Phone)

    @Test
    fun phoneInactivityPickerOpensFromItsTitle() =
        checkPicker(DpSize(412.dp, 915.dp), 1f, true, WooPosBreakpoint.Phone)

    @Test
    fun tabletInactivityPickerOpensFromItsTitle() =
        checkPicker(DpSize(1024.dp, 680.dp), 1f, false, WooPosBreakpoint.SmallTablet)

    @Test
    fun lockRowsCoverTheCardFromEdgeToEdgeUpToEachDivider() {
        renderSecurity(DpSize(1024.dp, 680.dp), 1f, dark = false, WooPosBreakpoint.SmallTablet)
        val card = composeTestRule.onNodeWithText(context.getString(R.string.woopos_security_lock_settings))
            .onParent()
            .getUnclippedBoundsInRoot()
        val rows = listOf(
            R.string.woopos_security_lock_on_background,
            R.string.woopos_security_lock_after_sale,
            R.string.woopos_security_lock_after,
        ).map {
            composeTestRule.onNodeWithText(context.getString(it)).getUnclippedBoundsInRoot()
        }

        rows.forEach { row ->
            assertThat(row.left).isEqualTo(card.left)
            assertThat(row.right).isEqualTo(card.right)
        }
        rows.zipWithNext { previous, next ->
            assertThat((next.top - previous.bottom).value).isBetween(0f, 2f)
        }
        assertThat(rows.last().bottom.value).isCloseTo(card.bottom.value, offset(1f))
    }

    @Test
    fun inactivityPickerTouchReportsActivityAndSelectsTimeout() {
        var activityReports = 0
        renderSecurity(
            size = DpSize(1024.dp, 680.dp),
            fontScale = 1f,
            dark = false,
            breakpoint = WooPosBreakpoint.SmallTablet,
            onUserActivity = { activityReports++ },
        )

        val never = context.getString(R.string.woopos_security_never)
        composeTestRule.onNodeWithText(context.getString(R.string.woopos_security_lock_after))
            .performScrollTo()
            .performClick()
        composeTestRule.onNodeWithText(never).performTouchInput { click() }

        composeTestRule.runOnIdle { assertThat(activityReports).isEqualTo(1) }
        composeTestRule.onNodeWithText(never).assertIsDisplayed()
    }

    @Test
    fun phoneCashierActionsNormalTextLightInvokeEachCallbackOnce() =
        checkCashierActions(DpSize(412.dp, 915.dp), 1f, false, WooPosBreakpoint.Phone)

    @Test
    fun phoneCashierActionsNormalTextDarkInvokeEachCallbackOnce() =
        checkCashierActions(DpSize(412.dp, 915.dp), 1f, true, WooPosBreakpoint.Phone)

    @Test
    fun phoneCashierActionsLargeTextLightInvokeEachCallbackOnce() =
        checkCashierActions(DpSize(412.dp, 915.dp), 2f, false, WooPosBreakpoint.Phone)

    @Test
    fun phoneCashierActionsLargeTextDarkInvokeEachCallbackOnce() =
        checkCashierActions(DpSize(412.dp, 915.dp), 2f, true, WooPosBreakpoint.Phone)

    @Test
    fun tabletCashierActionsNormalTextLightInvokeEachCallbackOnce() =
        checkCashierActions(DpSize(1024.dp, 680.dp), 1f, false, WooPosBreakpoint.SmallTablet)

    @Test
    fun tabletCashierActionsNormalTextDarkInvokeEachCallbackOnce() =
        checkCashierActions(DpSize(1024.dp, 680.dp), 1f, true, WooPosBreakpoint.SmallTablet)

    @Test
    fun tabletCashierActionsLargeTextLightInvokeEachCallbackOnce() =
        checkCashierActions(DpSize(1024.dp, 680.dp), 2f, false, WooPosBreakpoint.SmallTablet)

    @Test
    fun tabletCashierActionsLargeTextDarkInvokeEachCallbackOnce() =
        checkCashierActions(DpSize(1024.dp, 680.dp), 2f, true, WooPosBreakpoint.SmallTablet)

    @Test
    fun bottomActionStaysVisibleWhileLargeTextScrollsInAShortWindow() {
        val title = context.getString(R.string.woopos_security_setup)
        val message = setupDescription()
        val actionLabel = context.getString(R.string.woopos_security_get_started)
        val requestedRoles = mutableListOf<WooPosLocalRole>()
        val size = DpSize(360.dp, 240.dp)
        var observedBreakpoint: WooPosBreakpoint? = null
        var bottomInset = 0.dp
        var sideInset = 0.dp
        composeTestRule.setContent {
            DeviceConfigurationOverride(
                DeviceConfigurationOverride.ForcedSize(size) then DeviceConfigurationOverride.FontScale(2f)
            ) {
                CompositionLocalProvider(LocalWindowInfo provides rememberWindowInfo(size)) {
                    WooPosTheme {
                        observedBreakpoint = currentWooPosBreakpoint()
                        bottomInset = WooPosSpacing.Medium.value + WooPosSpacing.Small.value +
                            LayoutWindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
                        sideInset = WooPosSpacing.Medium.value
                        Box(Modifier.fillMaxSize().testTag(WINDOW)) {
                            SetupScreen(onSetUpPIN = requestedRoles::add, onLearnMore = {})
                        }
                    }
                }
            }
        }
        composeTestRule.runOnIdle { assertThat(observedBreakpoint).isEqualTo(WooPosBreakpoint.Phone) }
        composeTestRule.onNodeWithText(title)
            .assert(SemanticsMatcher.keyIsDefined(SemanticsProperties.Heading))
        val content = composeTestRule.onNode(hasScrollAction())
        val initialScroll = content.fetchSemanticsNode().config[SemanticsProperties.VerticalScrollAxisRange]
        assertThat(initialScroll.maxValue()).isGreaterThan(0f)
        assertThat(initialScroll.value()).isZero()
        val action = composeTestRule.onNodeWithText(actionLabel).assertIsDisplayed()
        val initialBounds = action.getUnclippedBoundsInRoot()
        val windowBounds = composeTestRule.onNodeWithTag(WINDOW).getUnclippedBoundsInRoot()
        assertThat(initialBounds.bottom.value).isCloseTo((windowBounds.bottom - bottomInset).value, offset(1f))
        assertThat(initialBounds.left.value).isCloseTo((windowBounds.left + sideInset).value, offset(1f))
        assertThat(initialBounds.right.value).isCloseTo((windowBounds.right - sideInset).value, offset(1f))

        // WHEN
        composeTestRule.onNodeWithText(message).performScrollTo().assertIsDisplayed()

        // THEN
        val scrolledContent = content.fetchSemanticsNode().config[SemanticsProperties.VerticalScrollAxisRange]
        assertThat(scrolledContent.value()).isGreaterThan(0f)
        action.assertIsDisplayed()
        assertThat(action.getUnclippedBoundsInRoot()).isEqualTo(initialBounds)
        action.performClick()
        composeTestRule.runOnIdle { assertThat(requestedRoles).containsExactly(WooPosLocalRole.ADMIN) }
    }

    @Test
    fun appPinningSetUpOpensTheGuideWhileAndroidHasNotPinnedPOS() {
        var guideRequests = 0
        setProtectedScreen(isAppPinned = false, onSetUpAppPinning = { guideRequests++ })

        // WHEN
        composeTestRule.onNodeWithContentDescription(context.getString(R.string.woopos_security_set_up_app_pinning))
            .performScrollTo()
            .performClick()

        // THEN
        composeTestRule.runOnIdle { assertThat(guideRequests).isEqualTo(1) }
        composeTestRule.onNodeWithText(context.getString(R.string.woopos_security_app_pinning_active))
            .assertDoesNotExist()
    }

    @Test
    fun appPinningShowsActiveInsteadOfSetUpWhileAndroidPinsPOS() {
        setProtectedScreen(isAppPinned = true, onSetUpAppPinning = {})

        // THEN
        composeTestRule.onNodeWithText(context.getString(R.string.woopos_security_app_pinning_active))
            .performScrollTo()
            .assertIsDisplayed()
        composeTestRule.onNodeWithContentDescription(context.getString(R.string.woopos_security_set_up_app_pinning))
            .assertDoesNotExist()
    }

    @Test
    fun failedPINRemovalShowsTheErrorOutsideTheToggle() {
        setProtectedScreen(isAppPinned = false, onSetUpAppPinning = {}, removalFailed = true)

        val toggle = composeTestRule.onNodeWithText(context.getString(R.string.woopos_security_enable_pin_protection))
        val error = composeTestRule.onNodeWithText(context.getString(R.string.woopos_security_save_failed))
        error.performScrollTo().assertIsDisplayed()
        assertThat(error.getUnclippedBoundsInRoot().top)
            .isGreaterThanOrEqualTo(toggle.getUnclippedBoundsInRoot().bottom)
    }

    @Test
    fun failedLockSettingsSaveShowsAnError() {
        setProtectedScreen(isAppPinned = false, onSetUpAppPinning = {}, lockPreferencesSaveFailed = true)

        composeTestRule.onNodeWithText(context.getString(R.string.woopos_security_lock_settings_save_failed))
            .performScrollTo()
            .assertIsDisplayed()
        saveImage("settings-save-error")
    }

    private fun setupDescription() =
        context.getString(R.string.woopos_security_description) + "\n" +
            context.getString(
                R.string.woopos_security_documentation,
                context.getString(R.string.woopos_scanning_setup_visit_documentation),
            )

    @Test
    fun setupDocumentationLinkOpensTheGuideOnceWithoutStartingSetup() {
        var guideRequests = 0
        val requestedRoles = mutableListOf<WooPosLocalRole>()
        composeTestRule.setContent {
            WooPosTheme {
                SetupScreen(onSetUpPIN = requestedRoles::add, onLearnMore = { guideRequests++ })
            }
        }

        composeTestRule.onNodeWithText(context.getString(R.string.learn_more)).assertDoesNotExist()
        val message = composeTestRule.onNodeWithText(setupDescription()).performScrollTo()
        val text = message.fetchSemanticsNode().config[SemanticsProperties.Text].single()
        val link = text.getLinkAnnotations(0, text.length).single()
        assertThat((link.item as LinkAnnotation.Url).url).isEqualTo(WOO_POS_SECURITY_DOC_URL)
        assertThat(text.text.substring(link.start, link.end))
            .isEqualTo(context.getString(R.string.woopos_scanning_setup_visit_documentation))
        message.performFirstLinkClick()

        composeTestRule.runOnIdle {
            assertThat(guideRequests).isEqualTo(1)
            assertThat(requestedRoles).isEmpty()
        }
    }

    @Test
    fun learnMoreBelowCashierPINOpensTheGuideOnce() {
        var guideRequests = 0
        setProtectedScreen(isAppPinned = false, onSetUpAppPinning = {}, onLearnMore = { guideRequests++ })

        val learnMore = composeTestRule.onNodeWithText(context.getString(R.string.learn_more)).performScrollTo()
        val cashier = composeTestRule.onNodeWithText(context.getString(R.string.woopos_security_cashier_pin))
        assertThat(learnMore.getUnclippedBoundsInRoot().top).isGreaterThan(cashier.getUnclippedBoundsInRoot().bottom)
        learnMore.assertIsDisplayed().performClick()

        composeTestRule.runOnIdle { assertThat(guideRequests).isEqualTo(1) }
    }

    @Composable
    private fun SetupScreen(onSetUpPIN: (WooPosLocalRole) -> Unit, onLearnMore: () -> Unit) {
        WooPosSettingsSecurityScreen(
            state = WooPosSettingsSecurityState.Off,
            onLearnMore = onLearnMore,
            onSetUpPIN = onSetUpPIN,
            onProtectionTurnedOff = {},
            onChangePIN = {},
            onDeleteCashierPIN = {},
            onBackgroundLockChanged = {},
            onAfterSaleLockChanged = {},
            onInactivityTimeoutChanged = {},
            isAppPinned = false,
            onSetUpAppPinning = {},
        )
    }

    private fun setProtectedScreen(
        isAppPinned: Boolean,
        onSetUpAppPinning: () -> Unit,
        lockPreferencesSaveFailed: Boolean = false,
        removalFailed: Boolean = false,
        onLearnMore: () -> Unit = {},
    ) {
        composeTestRule.setContent {
            WooPosTheme {
                WooPosSettingsSecurityScreen(
                    state = WooPosSettingsSecurityState.Protected(
                        hasCashierPIN = false,
                        removalFailed = removalFailed,
                        lockPreferences = WooPosLockPreferences(),
                        lockPreferencesSaveFailed = lockPreferencesSaveFailed,
                    ),
                    onSetUpPIN = {},
                    onProtectionTurnedOff = {},
                    onChangePIN = {},
                    onDeleteCashierPIN = {},
                    onBackgroundLockChanged = {},
                    onAfterSaleLockChanged = {},
                    onInactivityTimeoutChanged = {},
                    isAppPinned = isAppPinned,
                    onLearnMore = onLearnMore,
                    onSetUpAppPinning = onSetUpAppPinning,
                )
            }
        }
    }

    @Composable
    private fun rememberWindowInfo(size: DpSize): WindowInfo {
        val hostWindow = LocalWindowInfo.current
        val pixels = with(LocalDensity.current) { IntSize(size.width.roundToPx(), size.height.roundToPx()) }
        return remember(hostWindow, pixels, size) {
            object : WindowInfo by hostWindow {
                override val containerSize = pixels
                override val containerDpSize = size
            }
        }
    }

    private fun renderSecurity(
        size: DpSize,
        fontScale: Float,
        dark: Boolean,
        breakpoint: WooPosBreakpoint,
        onChangePIN: (WooPosLocalRole) -> Unit = {},
        onDeleteCashierPIN: () -> Unit = {},
        onUserActivity: () -> Unit = {},
    ) {
        var observedBreakpoint: WooPosBreakpoint? = null
        composeTestRule.setContent {
            val configuration = DeviceConfigurationOverride.WindowSize(size) then
                DeviceConfigurationOverride.WindowInsets(WindowInsetsCompat.CONSUMED) then
                DeviceConfigurationOverride.FontScale(fontScale) then DeviceConfigurationOverride.DarkMode(dark) then
                DeviceConfigurationOverride.ForcedSize(size)
            DeviceConfigurationOverride(configuration) {
                val currentContext = LocalContext.current
                val themedContext = remember(currentContext) {
                    ContextThemeWrapper(currentContext, R.style.Theme_WooPos)
                }
                CompositionLocalProvider(
                    LocalContext provides themedContext,
                    LocalWindowInfo provides rememberWindowInfo(size),
                    LocalWooPosUserActivity provides onUserActivity,
                ) {
                    val currentBreakpoint = currentWooPosBreakpoint()
                    SideEffect { observedBreakpoint = currentBreakpoint }
                    WooPosTheme {
                        var preferences by remember { mutableStateOf(WooPosLockPreferences()) }
                        WooPosSettingsSecurityScreen(
                            state = WooPosSettingsSecurityState.Protected(
                                hasCashierPIN = true,
                                removalFailed = false,
                                lockPreferences = preferences,
                            ),
                            onSetUpPIN = {},
                            onProtectionTurnedOff = {},
                            onChangePIN = onChangePIN,
                            onDeleteCashierPIN = onDeleteCashierPIN,
                            onBackgroundLockChanged = { preferences = preferences.copy(locksInBackground = it) },
                            onAfterSaleLockChanged = { preferences = preferences.copy(locksAfterSale = it) },
                            onInactivityTimeoutChanged = { preferences = preferences.copy(inactivityTimeout = it) },
                            isAppPinned = false,
                            onLearnMore = {},
                            onSetUpAppPinning = {},
                        )
                    }
                }
            }
        }
        composeTestRule.runOnIdle { assertThat(observedBreakpoint).isEqualTo(breakpoint) }
    }

    private fun checkCashierActions(size: DpSize, fontScale: Float, dark: Boolean, breakpoint: WooPosBreakpoint) {
        val changedRoles = mutableListOf<WooPosLocalRole>()
        var deletions = 0
        renderSecurity(size, fontScale, dark, breakpoint, changedRoles::add, { deletions++ })
        val menuLabel = context.getString(R.string.woopos_security_cashier_pin_actions)
        val changeLabel = context.getString(R.string.woopos_security_change_cashier_pin)
        val deleteLabel = context.getString(R.string.woopos_security_delete_cashier_pin)
        val menu = composeTestRule.onNodeWithContentDescription(menuLabel)
        val usesMenu = breakpoint != WooPosBreakpoint.Phone || fontScale == 1f
        if (usesMenu) {
            menu.performScrollTo().performClick()
        } else {
            menu.assertDoesNotExist()
        }
        val change = composeTestRule.onNodeWithContentDescription(changeLabel)
        val delete = composeTestRule.onNodeWithContentDescription(deleteLabel)
        if (!usesMenu) change.performScrollTo()
        change.assertIsDisplayed()
        delete.assertIsDisplayed()
        if (usesMenu) {
            val changeBounds = change.getUnclippedBoundsInRoot()
            val deleteBounds = delete.getUnclippedBoundsInRoot()
            change.assertHeightIsAtLeast(48.dp)
            delete.assertHeightIsAtLeast(48.dp)
            assertThat(changeBounds.top).isLessThan(deleteBounds.top)
        }
        saveImage("cashier-actions-${size.width.value}-$fontScale-$dark")
        change.performClick()
        composeTestRule.runOnIdle {
            assertThat(changedRoles).containsExactly(WooPosLocalRole.CASHIER)
            assertThat(deletions).isZero()
        }
        if (usesMenu) {
            change.assertDoesNotExist()
            menu.performClick()
        }
        delete.performClick()
        composeTestRule.runOnIdle {
            assertThat(changedRoles).containsExactly(WooPosLocalRole.CASHIER)
            assertThat(deletions).isEqualTo(1)
        }
        if (usesMenu) delete.assertDoesNotExist()
    }

    private fun checkPicker(size: DpSize, fontScale: Float, dark: Boolean, breakpoint: WooPosBreakpoint) {
        renderSecurity(size, fontScale, dark, breakpoint)
        saveImage("overview-${size.width.value}-$fontScale-$dark")
        val row = composeTestRule.onNodeWithText(context.getString(R.string.woopos_security_lock_after))
        row.performScrollTo().performClick()
        val never = context.getString(R.string.woopos_security_never)
        composeTestRule.onNodeWithText(never).assertIsDisplayed()
        saveImage("picker-${size.width.value}-$fontScale-$dark")
        composeTestRule.onNodeWithText(never).performClick()
        row.assertIsDisplayed()
        composeTestRule.onNodeWithText(never).assertIsDisplayed()
        saveImage("settings-${size.width.value}-$fontScale-$dark")
    }

    private fun saveImage(name: String) {
        val directory = File(context.getExternalFilesDir(null), "security-review").apply { mkdirs() }
        composeTestRule.waitForIdle()
        val image = requireNotNull(InstrumentationRegistry.getInstrumentation().uiAutomation.takeScreenshot())
        File(directory, "$name.png").outputStream().use { stream ->
            image.compress(Bitmap.CompressFormat.PNG, 100, stream)
        }
        if (!name.startsWith("picker-")) {
            val roots = composeTestRule.onAllNodes(isRoot())
            val content = roots[roots.fetchSemanticsNodes().lastIndex].captureToImage().asAndroidBitmap()
            File(directory, "$name-content.png").outputStream().use { stream ->
                content.compress(Bitmap.CompressFormat.PNG, 100, stream)
            }
        }
    }

    private companion object {
        const val WINDOW = "Security window"
    }
}
