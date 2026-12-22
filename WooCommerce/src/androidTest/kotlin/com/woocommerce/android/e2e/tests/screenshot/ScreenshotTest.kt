package com.woocommerce.android.e2e.tests.screenshot

import android.Manifest
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.test.ext.junit.rules.ActivityScenarioRule
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.rule.GrantPermissionRule
import androidx.test.uiautomator.By
import androidx.test.uiautomator.SearchCondition
import androidx.test.uiautomator.UiDevice
import androidx.test.uiautomator.Until
import com.woocommerce.android.AppPrefs
import com.woocommerce.android.e2e.helpers.InitializationRule
import com.woocommerce.android.e2e.helpers.TestBase
import com.woocommerce.android.e2e.screens.TabNavComponent
import com.woocommerce.android.e2e.screens.login.WelcomeScreen
import com.woocommerce.android.e2e.screens.mystore.DashboardScreen
import com.woocommerce.android.e2e.screens.notifications.NotificationsScreen
import com.woocommerce.android.e2e.screens.orders.CardReaderPaymentScreen
import com.woocommerce.android.e2e.screens.orders.UnifiedOrderScreen
import com.woocommerce.android.e2e.screens.products.ProductListScreen
import com.woocommerce.android.e2e.tests.FAKE_PASSWORD
import com.woocommerce.android.e2e.tests.FAKE_URL
import com.woocommerce.android.e2e.tests.FAKE_USERNAME
import com.woocommerce.android.notifications.WooNotificationBuilder
import com.woocommerce.android.ui.main.MainActivity
import com.woocommerce.android.util.FeatureFlag
import dagger.hilt.android.testing.HiltAndroidRule
import dagger.hilt.android.testing.HiltAndroidTest
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import tools.fastlane.screengrab.Screengrab
import tools.fastlane.screengrab.UiAutomatorScreenshotStrategy
import tools.fastlane.screengrab.locale.LocaleTestRule
import javax.inject.Inject

@HiltAndroidTest
class ScreenshotTest : TestBase(failOnUnmatchedWireMockRequests = false) {
    @get:Rule(order = 0)
    val rule = HiltAndroidRule(this)

    @get:Rule(order = 1)
    val initRule = InitializationRule()

    @get:Rule(order = 2)
    val composeTestRule = createComposeRule()

    @get:Rule(order = 3)
    val localeTestRule = LocaleTestRule()

    @get:Rule(order = 4)
    var locationPermissionRule: GrantPermissionRule? = GrantPermissionRule
        .grant(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION)

    @get:Rule(order = 5)
    var bluetoothConnectPermissionRule: GrantPermissionRule? = GrantPermissionRule
        .grant(Manifest.permission.BLUETOOTH_CONNECT)

    @get:Rule(order = 6)
    var bluetoothScanPermissionRule: GrantPermissionRule? = GrantPermissionRule
        .grant(Manifest.permission.BLUETOOTH_SCAN)

    @get:Rule(order = 7)
    var notificationsPermissionRule: GrantPermissionRule? = GrantPermissionRule
        .grant(Manifest.permission.POST_NOTIFICATIONS)

    @get:Rule(order = 8)
    var activityRule = ActivityScenarioRule(MainActivity::class.java)

    @Inject
    lateinit var wooNotificationBuilder: WooNotificationBuilder

    @Before
    fun setUp() {
        cleanStatusBar()
        rule.inject()
        // The assistant card pushes the top performers card out of the dashboard screenshot
        AppPrefs.setFeatureFlagOverride(FeatureFlag.AI_ASSISTANT, false)
    }

    @Test
    fun screenshots() {
        val testedTheme: String? = InstrumentationRegistry.getArguments().getString("theme")
        Screengrab.setDefaultScreenshotStrategy(UiAutomatorScreenshotStrategy())

        WelcomeScreen
            .skipCarouselIfNeeded()
            .selectLogin()
            .proceedWith(FAKE_URL)
            .proceedWith(FAKE_USERNAME)
            .proceedWith(FAKE_PASSWORD)

        if (testedTheme == "light" || testedTheme == "dark") {
            TabNavComponent()
                .gotoMoreMenuScreen()
                .openSettings(composeTestRule)
                .setTheme(testedTheme)
                .goBackToMoreMenuScreen()
            TabNavComponent().gotoMyStoreScreen()
        }

        // My Store
        DashboardScreen()
            .stats.switchToStatsDashboardMonthTab(composeTestRule)
            .then<DashboardScreen> { revealTopPerformers() }
            .thenTakeScreenshot<DashboardScreen>("order-dashboard")

        // Create Orders
        TabNavComponent()
            .gotoOrdersScreen()
            .createFABTap()
            .thenTakeScreenshot<UnifiedOrderScreen>("add-order")
            .goBackToOrdersScreen()

        // Capture In-Person Payment
        AppPrefs.setCardReaderWelcomeDialogShown() // Skip card reader welcome screen
        AppPrefs.setShowCardReaderConnectedTutorial(false) // Skip card reader tutorial
        TabNavComponent()
            .gotoOrdersScreen()
            .selectOrderById(2787)
            .tapOnCollectPayment()
            .chooseCardPayment()
            .thenTakeScreenshot<CardReaderPaymentScreen>("in-person-payments")
            .goBackToPaymentSelection()
            .goBackToOrderDetails()
            .goBackToOrdersScreen()

        // Create Products
        TabNavComponent()
            .gotoProductsScreen()
            .tapOnCreateProduct()
            .tapOnAddManually(composeTestRule)
            .thenTakeScreenshot<ProductListScreen>("add-product")
            .goBackToProductList()

        NotificationsScreen(wooNotificationBuilder)
            .thenTakeScreenshot<NotificationsScreen>("push-notifications")
            .goBackToApp()
    }

    private fun revealTopPerformers() {
        val device = UiDevice.getInstance(InstrumentationRegistry.getInstrumentation())
        val centerX = device.displayWidth / 2
        // Slow enough to not fling, which would scroll the performance card away
        device.swipe(centerX, device.displayHeight / 2, centerX, device.displayHeight * 2 / 5, 400)
        composeTestRule.waitForIdle()
    }

    // Sent through the shell because the app isn't granted the DUMP permission demo mode requires
    private fun cleanStatusBar() {
        val device = UiDevice.getInstance(InstrumentationRegistry.getInstrumentation())
        fun execute(command: String) {
            device.executeShellCommand(command)
            device.waitForIdle()
        }
        fun sendDemoCommand(command: String) = execute("am broadcast -a com.android.systemui.demo -e command $command")
        fun waitFor(condition: SearchCondition<Boolean>) =
            check(device.wait(condition, SYSTEM_UI_TIMEOUT)) { "Timed out waiting for System UI: $condition" }
        fun systemUi(id: String) = By.res("com.android.systemui", id)

        execute("settings put global sysui_demo_allowed 1")
        // System UI saves the name of this tile, which can then show up in the language of a previous run
        execute("cmd statusbar remove-tile com.google.android.gms/.nearby.sharing.SharingTileService")
        // System UI keeps margins, colors, dates and demo connections of the previous locale and theme until it
        // restarts. This needs root, which the lane enables.
        execute("killall com.android.systemui")
        waitFor(Until.hasObject(systemUi("status_bar")))

        // After a restart, the notification shade hides its date until the density changes while it's open
        device.openQuickSettings()
        waitFor(Until.hasObject(systemUi("quick_settings_container")))
        execute("wm density ${appContext.resources.configuration.densityDpi + 1}")
        execute("wm density reset")
        waitFor(Until.hasObject(systemUi("date")))

        sendDemoCommand("clock -e hhmm 1230")
        sendDemoCommand("battery -e level 100 -e plugged false")
        sendDemoCommand("notifications -e visible false")
        // The mobile data tile is unavailable without a connection. Slot 1 would show the real SIM, and System UI
        // sometimes loses the details of a new slot and calls it "Demo Carrier", so this tries slots until one works.
        MOBILE_SLOTS.first { slot ->
            sendDemoCommand("network -e mobile show -e slot $slot -e level 4 -e datatype 5g -e networkname Woo")
            val tileName = By.pkg("com.android.systemui").textContains("Woo")
            val isValid = device.wait(Until.hasObject(tileName), MOBILE_TILE_TIMEOUT)
            // Only removes the icon from the status bar, the tile keeps the connection
            sendDemoCommand("network -e mobile hide -e slot $slot")
            isValid
        }
        // Sent last because the Wi-Fi tile shows the same name, which would pass the check above
        sendDemoCommand("network -e satellite hide -e wifi show -e level 4 -e fully true -e ssid Woo")

        execute("cmd statusbar collapse")
        waitFor(Until.gone(systemUi("notification_panel")))
    }

    private companion object {
        const val SYSTEM_UI_TIMEOUT = 10_000L
        const val MOBILE_TILE_TIMEOUT = 3_000L
        val MOBILE_SLOTS = 2..20
    }
}
