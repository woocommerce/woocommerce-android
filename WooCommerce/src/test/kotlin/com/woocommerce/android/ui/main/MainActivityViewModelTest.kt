package com.woocommerce.android.ui.main

import androidx.lifecycle.SavedStateHandle
import com.woocommerce.android.AppPrefs
import com.woocommerce.android.FakeDispatcher
import com.woocommerce.android.R
import com.woocommerce.android.analytics.AnalyticsEvent
import com.woocommerce.android.analytics.AnalyticsEvent.REVIEW_OPEN
import com.woocommerce.android.analytics.AnalyticsTracker
import com.woocommerce.android.analytics.AnalyticsTrackerWrapper
import com.woocommerce.android.media.SharedImagesFilter
import com.woocommerce.android.model.FeatureAnnouncement
import com.woocommerce.android.model.FeatureAnnouncementItem
import com.woocommerce.android.network.StoreConnectionErrorMonitor
import com.woocommerce.android.notifications.NotificationChannelType
import com.woocommerce.android.notifications.UnseenReviewsCountHandler
import com.woocommerce.android.notifications.WooNotificationType
import com.woocommerce.android.notifications.push.NotificationMessageHandler
import com.woocommerce.android.notifications.push.NotificationTestUtils
import com.woocommerce.android.tools.SelectedSite
import com.woocommerce.android.ui.ageeligibility.AgeEligibilityChecker
import com.woocommerce.android.ui.ageeligibility.AgeEligibilityDecision
import com.woocommerce.android.ui.login.AccountRepository
import com.woocommerce.android.ui.main.MainActivityViewModel.MoreMenuBadgeState.Hidden
import com.woocommerce.android.ui.main.MainActivityViewModel.MoreMenuBadgeState.UnseenReviews
import com.woocommerce.android.ui.main.MainActivityViewModel.RestartActivityForPushNotification
import com.woocommerce.android.ui.main.MainActivityViewModel.ShortcutOpenOrderCreation
import com.woocommerce.android.ui.main.MainActivityViewModel.ShortcutOpenPayments
import com.woocommerce.android.ui.main.MainActivityViewModel.ShowFeatureAnnouncement
import com.woocommerce.android.ui.main.MainActivityViewModel.ViewBlazeCampaignDetail
import com.woocommerce.android.ui.main.MainActivityViewModel.ViewBlazeCampaignList
import com.woocommerce.android.ui.main.MainActivityViewModel.ViewMyStoreStats
import com.woocommerce.android.ui.main.MainActivityViewModel.ViewOrderDetail
import com.woocommerce.android.ui.main.MainActivityViewModel.ViewOrderList
import com.woocommerce.android.ui.main.MainActivityViewModel.ViewProductDetail
import com.woocommerce.android.ui.main.MainActivityViewModel.ViewReviewDetail
import com.woocommerce.android.ui.main.MainActivityViewModel.ViewReviewList
import com.woocommerce.android.ui.main.MainActivityViewModel.ViewTapToPay
import com.woocommerce.android.ui.main.MainActivityViewModel.ViewUrlInWebView
import com.woocommerce.android.ui.moremenu.MoreMenuNewFeatureHandler
import com.woocommerce.android.ui.whatsnew.FeatureAnnouncementRepository
import com.woocommerce.android.util.BuildConfigWrapper
import com.woocommerce.android.util.SystemVersionUtilsWrapper
import com.woocommerce.android.util.advanceTimeAndRun
import com.woocommerce.android.util.runAndCaptureValues
import com.woocommerce.android.viewmodel.BaseUnitTest
import com.woocommerce.android.viewmodel.MultiLiveEvent.Event
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runCurrent
import org.assertj.core.api.Assertions.assertThat
import org.junit.Before
import org.junit.Test
import org.mockito.Mockito.lenient
import org.mockito.kotlin.any
import org.mockito.kotlin.atLeastOnce
import org.mockito.kotlin.clearInvocations
import org.mockito.kotlin.doAnswer
import org.mockito.kotlin.doReturn
import org.mockito.kotlin.doSuspendableAnswer
import org.mockito.kotlin.eq
import org.mockito.kotlin.mock
import org.mockito.kotlin.never
import org.mockito.kotlin.spy
import org.mockito.kotlin.verify
import org.mockito.kotlin.whenever
import org.wordpress.android.fluxc.model.SiteModel
import org.wordpress.android.fluxc.store.SiteStore
import org.wordpress.android.fluxc.store.SiteStore.OnSiteChanged
import org.wordpress.android.fluxc.utils.CurrentTimeProvider
import java.util.Date

@ExperimentalCoroutinesApi
class MainActivityViewModelTest : BaseUnitTest() {
    companion object {
        private const val TEST_REMOTE_SITE_ID_1 = 1023456789L
        private const val TEST_REMOTE_SITE_ID_2 = 9876543210L

        private const val TEST_NEW_ORDER_REMOTE_NOTE_ID = 5473011602
        private const val TEST_NEW_ORDER_ID_1 = 1915L
        private const val TEST_NEW_ORDER_ID_2 = 1915L

        private const val TEST_NEW_REVIEW_REMOTE_NOTE_ID = 5604993863
        private const val TEST_NEW_REVIEW_ID_1 = 4418L
        private const val TEST_NEW_REVIEW_ID_2 = 4418L

        private const val TEST_STOCK_REMOTE_NOTE_ID = 5604993865
        private const val TEST_STOCK_PRODUCT_ID = 1234L

        private const val TEST_BLAZE_REMOTE_NOTE_ID = 5604993864
        private const val TEST_BLAZE_CAMPAIGN_ID_1 = 4418L
        private const val NOW = 1_000_000L
        private const val ONE_DAY_MILLIS = 24 * 60 * 60 * 1000L
    }

    private lateinit var viewModel: MainActivityViewModel
    private val savedStateHandle: SavedStateHandle = SavedStateHandle()
    private val selectedSiteFlow = MutableStateFlow<SiteModel?>(null)
    private val selectedSite: SelectedSite = mock {
        on { observe() } doReturn selectedSiteFlow
        on { getOrNull() } doAnswer { selectedSiteFlow.value }
    }
    private val analyticsTrackerWrapper: AnalyticsTrackerWrapper = mock()
    private val invalidSignatureFlow = MutableStateFlow<Long?>(null)
    private val applicationPasswordRejectionFlow =
        MutableStateFlow<StoreConnectionErrorMonitor.ApplicationPasswordRejection?>(null)
    private val storeConnectionErrorMonitor: StoreConnectionErrorMonitor = mock {
        on { invalidSignatureDetected } doReturn invalidSignatureFlow
        on { applicationPasswordRejected } doReturn applicationPasswordRejectionFlow
    }
    private val accountRepository: AccountRepository = mock()

    private val siteStore: SiteStore = mock()
    private val siteModel: SiteModel = SiteModel().apply {
        id = 1
        siteId = TEST_REMOTE_SITE_ID_1
        origin = SiteModel.ORIGIN_WPCOM_REST
        setIsJetpackConnected(true)
    }

    private val notificationMessageHandler: NotificationMessageHandler = mock()
    private val testOrderNotification = NotificationTestUtils.generateTestNotification(
        remoteNoteId = TEST_NEW_ORDER_REMOTE_NOTE_ID,
        remoteSiteId = siteModel.siteId,
        uniqueId = TEST_NEW_ORDER_ID_1,
        channelType = NotificationChannelType.NEW_ORDER,
        noteType = WooNotificationType.NewOrder
    )

    private val testReviewNotification = NotificationTestUtils.generateTestNotification(
        remoteNoteId = TEST_NEW_REVIEW_REMOTE_NOTE_ID,
        remoteSiteId = siteModel.siteId,
        uniqueId = TEST_NEW_REVIEW_ID_1,
        channelType = NotificationChannelType.REVIEW,
        noteType = WooNotificationType.ProductReview
    )

    private val testStockNotification = NotificationTestUtils.generateTestNotification(
        remoteNoteId = TEST_STOCK_REMOTE_NOTE_ID,
        remoteSiteId = siteModel.siteId,
        uniqueId = TEST_STOCK_PRODUCT_ID,
        channelType = NotificationChannelType.STOCK,
        noteType = WooNotificationType.Stock
    )

    private val testBlazeNotification = NotificationTestUtils.generateTestNotification(
        remoteNoteId = TEST_BLAZE_REMOTE_NOTE_ID,
        remoteSiteId = siteModel.siteId,
        uniqueId = TEST_BLAZE_CAMPAIGN_ID_1,
        channelType = NotificationChannelType.OTHER,
        noteType = WooNotificationType.BlazeStatusUpdate.BlazeApprovedNote
    )

    private val featureAnnouncementRepository: FeatureAnnouncementRepository = mock()
    private val buildConfigWrapper: BuildConfigWrapper = mock()
    private val prefsChanges = MutableSharedFlow<Unit>(extraBufferCapacity = 1)
    private var httpsWarningDismissedAt = 0L
    private val prefs: AppPrefs = mock {
        on { observePrefs() } doReturn prefsChanges
        on { getHttpsConfigurationWarningDismissedAt(any()) } doAnswer { httpsWarningDismissedAt }
        on { setHttpsConfigurationWarningDismissedAt(any(), any()) } doAnswer { invocation ->
            httpsWarningDismissedAt = invocation.getArgument(1)
            prefsChanges.tryEmit(Unit)
            Unit
        }
    }
    private var currentTimeMillis = NOW
    private val currentTimeProvider: CurrentTimeProvider = mock {
        on { currentDate() } doAnswer { Date(currentTimeMillis) }
    }
    private val dispatcher = FakeDispatcher()
    private val systemVersionUtilsWrapper: SystemVersionUtilsWrapper = mock()
    private val moreMenuNewFeatureHandler: MoreMenuNewFeatureHandler = mock()
    private val unseenReviewsCountHandler: UnseenReviewsCountHandler = mock {
        on { observeUnseenCount() } doReturn MutableStateFlow(1)
    }

    private val testAnnouncement = FeatureAnnouncement(
        minimumAppVersion = "14.2",
        maximumAppVersion = "14.3",
        appVersionTargets = listOf("alpha-centauri-1", "alpha-centauri-2"),
        detailsUrl = "https://woocommerce.com/mobile/pos/learn-more",
        isLocalized = true,
        features = listOf(
            FeatureAnnouncementItem(
                title = "Super Publishing",
                subtitle = "Super Publishing is here! Publish using the power of your mind.",
                iconBase64 = "",
                iconUrl = "https://s0.wordpress.com/i/store/mobile/plans-personal.png"
            ),
            FeatureAnnouncementItem(
                title = "Amazing Feature",
                subtitle = "That's right! They are right in the app! They require pets right now.",
                iconBase64 = "",
                iconUrl = "https://s0.wordpress.com/i/store/mobile/plans-premium.png"
            ),
            FeatureAnnouncementItem(
                title = "Third feature",
                subtitle = "Sorry we forgot to include an image here!",
                iconBase64 = "",
                iconUrl = ""
            )
        )
    )

    private val filterSharedImages: SharedImagesFilter = mock()
    private val resolveAppLink: ResolveAppLink = mock()
    private val ageEligibilityChecker: AgeEligibilityChecker = mock {
        on { ageEligibilityState } doReturn MutableStateFlow(
            AgeEligibilityChecker.AgeEligibilityState(
                decision = AgeEligibilityDecision.Allowed,
                ageRestrictedTitle = 0,
                ageRestrictedMessage = 0
            )
        )
    }

    @Before
    fun setup() {
        createViewModel()

        clearInvocations(
            viewModel,
            siteStore,
            selectedSite,
            notificationMessageHandler
        )

        lenient().doReturn(siteModel).whenever(siteStore).getSiteBySiteId(any())
        lenient().doReturn(siteModel).whenever(selectedSite).get()
    }

    @Test
    fun `when a blank notification is clicked, then the my store tab is opened`() {
        val localPushId = 1000
        var event: ViewMyStoreStats? = null
        viewModel.event.observeForever {
            if (it is ViewMyStoreStats) event = it
        }

        viewModel.onPushNotificationTapped(localPushId, null)
        assertThat(event).isEqualTo(ViewMyStoreStats)
    }

    @Test
    fun `when a new order notification is clicked, then the order detail screen for that order is opened`() {
        val localPushId = 1000
        var event: ViewOrderDetail? = null
        viewModel.event.observeForever {
            if (it is ViewOrderDetail) event = it
        }

        viewModel.onPushNotificationTapped(localPushId, testOrderNotification)

        verify(notificationMessageHandler, atLeastOnce()).markNotificationTapped(eq(localPushId))
        verify(notificationMessageHandler, atLeastOnce())
            .removeTappedNotificationAndSummaryIfNeeded(eq(localPushId), eq(testOrderNotification))
        assertThat(event).isEqualTo(ViewOrderDetail(testOrderNotification.uniqueId))
    }

    @Test
    fun `when a new review notification is clicked, then the review detail screen for that review is opened`() {
        val localPushId = 1001
        var event: ViewReviewDetail? = null
        viewModel.event.observeForever {
            if (it is ViewReviewDetail) event = it
        }

        viewModel.onPushNotificationTapped(localPushId, testReviewNotification)

        verify(notificationMessageHandler, atLeastOnce())
            .markNotificationTapped(eq(localPushId))
        verify(notificationMessageHandler, atLeastOnce())
            .removeTappedNotificationAndSummaryIfNeeded(eq(localPushId), eq(testReviewNotification))
        assertThat(event).isEqualTo(ViewReviewDetail(testReviewNotification.uniqueId))
    }

    @Test
    fun `when a new review notification is clicked, then review open event tracked`() {
        val localPushId = 1001

        viewModel.onPushNotificationTapped(localPushId, testReviewNotification)

        verify(analyticsTrackerWrapper).track(REVIEW_OPEN)
    }

    @Test
    fun `when a stock notification is clicked, then the product detail screen is opened`() {
        val localPushId = 1002
        var event: ViewProductDetail? = null
        viewModel.event.observeForever {
            if (it is ViewProductDetail) event = it
        }

        viewModel.onPushNotificationTapped(localPushId, testStockNotification)

        verify(notificationMessageHandler, atLeastOnce()).markNotificationTapped(eq(localPushId))
        verify(notificationMessageHandler, atLeastOnce())
            .removeTappedNotificationAndSummaryIfNeeded(eq(localPushId), eq(testStockNotification))
        assertThat(event).isEqualTo(ViewProductDetail(testStockNotification.uniqueId))
    }

    @Test
    fun `when multiple order notifications for the same store is clicked, then the order list screen is opened`() {
        val groupOrderPushId = testOrderNotification.getGroupPushId()
        var event: ViewOrderList? = null
        viewModel.event.observeForever {
            if (it is ViewOrderList) event = it
        }

        viewModel.onPushNotificationTapped(groupOrderPushId, testOrderNotification)

        verify(selectedSite, never()).set(any())
        verify(notificationMessageHandler, atLeastOnce()).markNotificationsOfTypeTapped(
            eq(testOrderNotification.channelType)
        )
        verify(notificationMessageHandler, atLeastOnce()).removeNotificationsOfTypeFromSystemsBar(
            eq(testOrderNotification.channelType),
            eq(testOrderNotification.remoteSiteId)
        )
        assertThat(event).isEqualTo(ViewOrderList)
    }

    @Test
    fun `when multiple review notifications for the same store is clicked, then the review list screen is opened`() {
        val reviewPushId = testReviewNotification.getGroupPushId()
        var event: ViewReviewList? = null
        viewModel.event.observeForever {
            if (it is ViewReviewList) event = it
        }

        viewModel.onPushNotificationTapped(reviewPushId, testReviewNotification)

        verify(selectedSite, never()).set(any())
        verify(notificationMessageHandler, atLeastOnce()).markNotificationsOfTypeTapped(
            eq(testReviewNotification.channelType)
        )
        verify(notificationMessageHandler, atLeastOnce()).removeNotificationsOfTypeFromSystemsBar(
            eq(testReviewNotification.channelType),
            eq(testReviewNotification.remoteSiteId)
        )
        assertThat(event).isEqualTo(ViewReviewList)
    }

    @Test
    fun `when order notifications for a second store is clicked then switch to the this store and restart activity`() {
        val orderNotification2 = testOrderNotification.copy(
            remoteSiteId = TEST_REMOTE_SITE_ID_2,
            uniqueId = TEST_NEW_ORDER_ID_2
        )
        val groupOrderPushId = orderNotification2.getGroupPushId()

        viewModel.onPushNotificationTapped(groupOrderPushId, orderNotification2)

        verify(selectedSite, atLeastOnce()).set(any())
        assertThat(viewModel.event.value)
            .isEqualTo(RestartActivityForPushNotification(groupOrderPushId, orderNotification2))
    }

    @Test
    fun `when review notifications for second store is clicked then switch to the this store and restart activity`() {
        val reviewNotification2 = testReviewNotification.copy(
            remoteSiteId = TEST_REMOTE_SITE_ID_2,
            uniqueId = TEST_NEW_REVIEW_ID_2
        )
        val reviewPushId = reviewNotification2.getGroupPushId()

        viewModel.onPushNotificationTapped(reviewPushId, reviewNotification2)

        verify(selectedSite, atLeastOnce()).set(any())
        assertThat(viewModel.event.value).isEqualTo(
            RestartActivityForPushNotification(
                reviewPushId,
                reviewNotification2
            )
        )
    }

    @Test
    fun `when notification of non existing store is clicked, then show default screen`() {
        doReturn(null).whenever(siteStore).getSiteBySiteId(any())
        val notification = testOrderNotification.copy(remoteSiteId = TEST_REMOTE_SITE_ID_2)

        viewModel.onPushNotificationTapped(1000, notification)

        assertThat(viewModel.event.value).isEqualTo(ViewMyStoreStats)
    }

    @Test
    fun `given another store is selected, when selecting a store, then switch to it`() {
        val otherSite = SiteModel().apply { id = 2 }
        whenever(selectedSite.getSelectedSiteId()).thenReturn(siteModel.id)
        whenever(siteStore.getSiteByLocalId(otherSite.id)).thenReturn(otherSite)

        assertThat(viewModel.selectStore(otherSite.id)).isTrue()

        verify(selectedSite).set(otherSite)
    }

    @Test
    fun `given the store is already selected, when selecting it, then keep it`() {
        whenever(selectedSite.getSelectedSiteId()).thenReturn(siteModel.id)
        whenever(siteStore.getSiteByLocalId(siteModel.id)).thenReturn(siteModel)

        assertThat(viewModel.selectStore(siteModel.id)).isTrue()

        verify(selectedSite, never()).set(any())
    }

    @Test
    fun `given the selected store no longer exists, when selecting it, then report that it's missing`() {
        lenient().doReturn(siteModel.id).whenever(selectedSite).getSelectedSiteId()

        assertThat(viewModel.selectStore(siteModel.id)).isFalse()

        verify(selectedSite, never()).set(any())
    }

    @Test
    fun `given announcement is available on remote, when app is upgraded and announcement is valid, then show announcement`() =
        testBlocking {
            doReturn(
                testAnnouncement
            ).whenever(featureAnnouncementRepository).getLatestFeatureAnnouncement(fromCache = false)
            doReturn("14.0").whenever(prefs).getLastVersionWithAnnouncement()
            doReturn("14.2").whenever(buildConfigWrapper).versionName

            viewModel.showFeatureAnnouncementIfNeeded()
            assertThat(viewModel.event.value).isEqualTo(ShowFeatureAnnouncement(testAnnouncement))
        }

    @Test
    fun `given announcement is available on remote, when app is upgraded and announcement is valid, then track event is tracked`() =
        testBlocking {
            doReturn(
                testAnnouncement
            ).whenever(featureAnnouncementRepository).getLatestFeatureAnnouncement(fromCache = false)
            doReturn("14.0").whenever(prefs).getLastVersionWithAnnouncement()
            doReturn("14.2").whenever(buildConfigWrapper).versionName

            viewModel.showFeatureAnnouncementIfNeeded()

            verify(analyticsTrackerWrapper).track(
                AnalyticsEvent.FEATURE_ANNOUNCEMENT_SHOWN,
                mapOf(
                    AnalyticsTracker.KEY_ANNOUNCEMENT_VIEW_SOURCE to
                        AnalyticsTracker.VALUE_ANNOUNCEMENT_SOURCE_UPGRADE
                )
            )
        }

    @Test
    fun `when app version changes, then fetch fresh announcements from API`() = testBlocking {
        doReturn("19.0").whenever(prefs).getLastVersionWithAnnouncement()
        doReturn("20.0").whenever(buildConfigWrapper).versionName

        viewModel.showFeatureAnnouncementIfNeeded()

        verify(featureAnnouncementRepository).getLatestFeatureAnnouncement(fromCache = false)
    }

    @Test
    fun `when app version unchanged, then do not fetch announcements`() = testBlocking {
        doReturn("20.0").whenever(prefs).getLastVersionWithAnnouncement()
        doReturn("20.0").whenever(buildConfigWrapper).versionName

        viewModel.showFeatureAnnouncementIfNeeded()

        verify(featureAnnouncementRepository, never()).getLatestFeatureAnnouncement(any())
    }

    @Test
    fun `given zero unseen reviews and no new features, when listening badge state, then hidden returned`() =
        testBlocking {
            // GIVEN
            whenever(unseenReviewsCountHandler.observeUnseenCount()).thenReturn(flowOf(0))
            whenever(moreMenuNewFeatureHandler.moreMenuNewFeaturesAvailable).thenReturn(MutableStateFlow(emptyList()))
            createViewModel()

            // WHEN
            viewModel.moreMenuBadgeState.observeForever { }

            // THEN
            assertThat(viewModel.moreMenuBadgeState.value).isEqualTo(Hidden)
        }

    @Test
    fun `given unseen reviews and no new features, when listening badge state, then unseen reviews returned`() =
        testBlocking {
            // GIVEN
            whenever(unseenReviewsCountHandler.observeUnseenCount()).thenReturn(flowOf(1))
            whenever(moreMenuNewFeatureHandler.moreMenuNewFeaturesAvailable).thenReturn(
                MutableStateFlow(emptyList())
            )
            createViewModel()

            // WHEN
            viewModel.moreMenuBadgeState.observeForever {}

            // THEN
            assertThat(viewModel.moreMenuBadgeState.value).isEqualTo(UnseenReviews(1))
        }

    @Test
    fun `given tap to pay url, when app opened, then trigger ViewTapToPay event`() {
        testBlocking {
            // GIVEN
            whenever(resolveAppLink.invoke(any())).thenReturn(ResolveAppLink.Action.ViewTapToPay)
            createViewModel()

            // WHEN
            viewModel.handleIncomingAppLink(mock())

            // THEN
            assertThat(viewModel.event.value).isInstanceOf(ViewTapToPay::class.java)
        }
    }

    @Test
    fun `given view url in web view, when app opened, then trigger ViewUrlInWebView event`() {
        testBlocking {
            // GIVEN
            val url = "https://woocommerce.com"
            whenever(resolveAppLink.invoke(any())).thenReturn(ResolveAppLink.Action.ViewUrlInWebView(url))
            createViewModel()

            // WHEN
            viewModel.handleIncomingAppLink(mock())

            // THEN
            assertThat(viewModel.event.value).isEqualTo(ViewUrlInWebView(url))
        }
    }

    @Test
    fun `given payments shortcut, when app opened, then trigger ViewPayments event`() {
        testBlocking {
            // GIVEN
            whenever(selectedSite.exists()).thenReturn(true)
            createViewModel()

            // WHEN
            viewModel.handleShortcutAction("com.woocommerce.android.payments")

            // THEN
            assertThat(viewModel.event.value).isInstanceOf(ShortcutOpenPayments::class.java)
        }
    }

    @Test
    fun `given order creation shortcut, when app opened, then trigger OpenOrderCreation event`() {
        testBlocking {
            // GIVEN
            whenever(selectedSite.exists()).thenReturn(true)
            createViewModel()

            // WHEN
            viewModel.handleShortcutAction("com.woocommerce.android.ordercreation")

            // THEN
            assertThat(viewModel.event.value).isInstanceOf(ShortcutOpenOrderCreation::class.java)
        }
    }

    @Test
    fun `given irrelevant shortcut, when app opened, then do not trigger any event`() {
        testBlocking {
            // GIVEN
            whenever(selectedSite.exists()).thenReturn(true)
            createViewModel()

            // WHEN
            viewModel.handleShortcutAction("com.woocommerce.android.irrelevant")

            // THEN
            assertThat(viewModel.event.value).isNull()
        }
    }

    @Test
    fun `given payments shortcut, when app opened, then track payments opened event`() {
        testBlocking {
            // GIVEN
            whenever(selectedSite.exists()).thenReturn(true)
            createViewModel()

            // WHEN
            viewModel.handleShortcutAction("com.woocommerce.android.payments")

            // THEN
            verify(analyticsTrackerWrapper).track(
                AnalyticsEvent.SHORTCUT_PAYMENTS_TAPPED
            )
        }
    }

    @Test
    fun `given order creation shortcut, when app opened, then track orders add new event`() {
        testBlocking {
            // GIVEN
            whenever(selectedSite.exists()).thenReturn(true)
            createViewModel()

            // WHEN
            viewModel.handleShortcutAction("com.woocommerce.android.ordercreation")

            // THEN
            verify(analyticsTrackerWrapper).track(
                AnalyticsEvent.SHORTCUT_ORDERS_ADD_NEW
            )
        }
    }

    @Test
    fun `given no selected site, when shortcut used, then skip it`() {
        testBlocking {
            // GIVEN
            whenever(selectedSite.exists()).thenReturn(false)
            createViewModel()

            // WHEN
            viewModel.handleShortcutAction("com.woocommerce.android.ordercreation")

            // THEN
            assertThat(viewModel.event.value).isNull()
        }
    }

    @Test
    fun `given selected site reset due to error, when view model created, then it recovers into the site picker`() {
        whenever(selectedSite.exists()).thenReturn(false)
        whenever(prefs.sitePickerErrorMessage).thenReturn(R.string.site_picker_unknown_blog_error)
        createViewModel()

        assertThat(viewModel.startDestination).isEqualTo(R.id.nav_graph_site_picker)
        assertThat(viewModel.isRecoveringSelectedSite).isTrue()
    }

    @Test
    fun `given no pending error and no selected site, when view model created, then it is not recovering`() {
        whenever(selectedSite.exists()).thenReturn(false)
        whenever(prefs.sitePickerErrorMessage).thenReturn(0)
        createViewModel()

        assertThat(viewModel.isRecoveringSelectedSite).isFalse()
    }

    @Test
    fun `given a selected site, when view model created, then it is not recovering`() {
        whenever(selectedSite.exists()).thenReturn(true)
        createViewModel()

        assertThat(viewModel.startDestination).isEqualTo(R.id.dashboard)
        assertThat(viewModel.isRecoveringSelectedSite).isFalse()
    }

    @Test
    fun `given server requires HTTPS configuration, when observing warning, then show it`() = testBlocking {
        selectedSiteFlow.value = httpsWarningSite(SiteModel.HTTPS_CONFIGURATION_REQUIRES_HTTPS)
        createViewModel()

        viewModel.httpsConfigurationWarningVisible.runAndCaptureValues { runCurrent() }

        assertThat(viewModel.httpsConfigurationWarningVisible.value).isTrue()
    }

    @Test
    fun `given server reports secure configuration, when selected URL was HTTP, then hide warning`() = testBlocking {
        selectedSiteFlow.value = httpsWarningSite(SiteModel.HTTPS_CONFIGURATION_SECURE).apply {
            url = "http://test.com"
        }
        createViewModel()

        viewModel.httpsConfigurationWarningVisible.runAndCaptureValues { runCurrent() }

        assertThat(viewModel.httpsConfigurationWarningVisible.value).isFalse()
    }

    @Test
    fun `given unknown server state and HTTP selected address, when observing warning, then show fallback`() =
        testBlocking {
            selectedSiteFlow.value = httpsWarningSite(SiteModel.HTTPS_CONFIGURATION_UNKNOWN).apply {
                url = "http://test.com"
            }
            createViewModel()

            viewModel.httpsConfigurationWarningVisible.runAndCaptureValues { runCurrent() }

            assertThat(viewModel.httpsConfigurationWarningVisible.value).isTrue()
        }

    @Test
    fun `given unknown server state and stored HTTP login address, when observing warning, then show fallback`() =
        testBlocking {
            selectedSiteFlow.value = httpsWarningSite(SiteModel.HTTPS_CONFIGURATION_UNKNOWN)
            whenever(prefs.getLoginSiteAddress()).thenReturn("http://test.com")
            createViewModel()

            viewModel.httpsConfigurationWarningVisible.runAndCaptureValues { runCurrent() }

            assertThat(viewModel.httpsConfigurationWarningVisible.value).isTrue()
        }

    @Test
    fun `given warning dismissed, when 24 hours elapse in foreground, then show at exact expiry`() = testBlocking {
        selectedSiteFlow.value = httpsWarningSite(SiteModel.HTTPS_CONFIGURATION_REQUIRES_HTTPS)
        createViewModel()

        viewModel.httpsConfigurationWarningVisible.runAndCaptureValues {
            runCurrent()
            viewModel.onHttpsConfigurationWarningDismissed()
            runCurrent()
            assertThat(viewModel.httpsConfigurationWarningVisible.value).isFalse()

            currentTimeMillis += ONE_DAY_MILLIS - 1
            advanceTimeAndRun(ONE_DAY_MILLIS - 1)
            assertThat(viewModel.httpsConfigurationWarningVisible.value).isFalse()

            currentTimeMillis += 1
            advanceTimeAndRun(1)
            assertThat(viewModel.httpsConfigurationWarningVisible.value).isTrue()
        }
    }

    @Test
    fun `given visible warning, when switching to secure store, then hide it`() = testBlocking {
        selectedSiteFlow.value = httpsWarningSite(SiteModel.HTTPS_CONFIGURATION_REQUIRES_HTTPS)
        createViewModel()

        viewModel.httpsConfigurationWarningVisible.runAndCaptureValues {
            runCurrent()
            selectedSiteFlow.value = httpsWarningSite(SiteModel.HTTPS_CONFIGURATION_SECURE).apply { id = 2 }
            runCurrent()
        }

        assertThat(viewModel.httpsConfigurationWarningVisible.value).isFalse()
    }

    @Test
    fun `given visible warning, when fresh FluxC update reports secure, then hide it`() = testBlocking {
        selectedSiteFlow.value = httpsWarningSite(SiteModel.HTTPS_CONFIGURATION_REQUIRES_HTTPS)
        createViewModel()

        viewModel.httpsConfigurationWarningVisible.runAndCaptureValues {
            runCurrent()
            dispatcher.emitChange(
                OnSiteChanged(updatedSites = listOf(httpsWarningSite(SiteModel.HTTPS_CONFIGURATION_SECURE)))
            )
            runCurrent()
        }

        assertThat(viewModel.httpsConfigurationWarningVisible.value).isFalse()
    }

    @Test
    fun `given visible warning, when failed FluxC update has no fresh state, then retain it`() = testBlocking {
        val selected = httpsWarningSite(SiteModel.HTTPS_CONFIGURATION_REQUIRES_HTTPS)
        selectedSiteFlow.value = selected
        whenever(siteStore.getSiteByLocalId(selected.id)).thenReturn(selected)
        createViewModel()

        viewModel.httpsConfigurationWarningVisible.runAndCaptureValues {
            runCurrent()
            dispatcher.emitChange(OnSiteChanged())
            runCurrent()
        }

        assertThat(viewModel.httpsConfigurationWarningVisible.value).isTrue()
    }

    @Test
    fun `given image uris when app opened, then a product creation is triggered using the images`() = testBlocking {
        // GIVEN
        createViewModel()

        var event: MainActivityViewModel.CreateNewProductUsingImages? = null
        viewModel.event.observeForever {
            if (it is MainActivityViewModel.CreateNewProductUsingImages) event = it
        }

        val uri = "content://media/images/1"
        whenever(filterSharedImages(listOf(uri))).thenReturn(listOf(uri))

        // WHEN
        viewModel.handleIncomingImages(listOf(uri))

        // THEN
        assertThat(event).isEqualTo(MainActivityViewModel.CreateNewProductUsingImages(listOf(uri)))
    }

    @Test
    fun `given only unsupported files, when app opened, then no product is created and a message is shown`() =
        testBlocking {
            // GIVEN
            createViewModel()
            val events = mutableListOf<Event>()
            viewModel.event.observeForever { events += it }
            whenever(filterSharedImages(any())).thenReturn(emptyList())

            // WHEN
            viewModel.handleIncomingImages(listOf("content://documents/1"))

            // THEN
            assertThat(events).containsExactly(Event.ShowSnackbar(R.string.shared_images_unsupported_file))
            verify(analyticsTrackerWrapper, never()).track(AnalyticsEvent.PRODUCT_CREATED_USING_SHARED_IMAGES)
        }

    @Test
    fun `given a mix of images and other files, when app opened, then only the images are used`() = testBlocking {
        // GIVEN
        createViewModel()
        val events = mutableListOf<Event>()
        viewModel.event.observeForever { events += it }
        val image = "content://media/images/1"
        val document = "content://documents/1"
        whenever(filterSharedImages(listOf(image, document))).thenReturn(listOf(image))

        // WHEN
        viewModel.handleIncomingImages(listOf(image, document))

        // THEN
        assertThat(events).containsExactly(
            Event.ShowSnackbar(R.string.shared_images_unsupported_file),
            MainActivityViewModel.CreateNewProductUsingImages(listOf(image))
        )
    }

    @Test
    fun `given a Blaze push notification, when tapping on it, then open campaign details event is triggered`() {
        val localPushId = 1001
        var event: ViewBlazeCampaignDetail? = null
        viewModel.event.observeForever {
            if (it is ViewBlazeCampaignDetail) event = it
        }

        viewModel.onPushNotificationTapped(localPushId, testBlazeNotification)

        verify(notificationMessageHandler, atLeastOnce())
            .markNotificationTapped(eq(localPushId))
        verify(notificationMessageHandler, atLeastOnce())
            .removeTappedNotificationAndSummaryIfNeeded(eq(localPushId), eq(testBlazeNotification))
        assertThat(event).isEqualTo(
            ViewBlazeCampaignDetail(
                testBlazeNotification.uniqueId.toString()
            )
        )
    }

    @Test
    fun `given a Blaze push notifications group, when tapping on it, then open campaign list event is triggered`() {
        val blazePushId = testBlazeNotification.getGroupPushId()
        var event: ViewBlazeCampaignList? = null
        viewModel.event.observeForever {
            if (it is ViewBlazeCampaignList) event = it
        }

        viewModel.onPushNotificationTapped(blazePushId, testBlazeNotification)

        verify(notificationMessageHandler, atLeastOnce())
            .markNotificationsOfTypeTapped(eq(testBlazeNotification.channelType))
        verify(notificationMessageHandler, atLeastOnce())
            .removeNotificationsOfTypeFromSystemsBar(
                eq(testBlazeNotification.channelType),
                eq(testBlazeNotification.remoteSiteId)
            )
        assertThat(event).isEqualTo(ViewBlazeCampaignList)
    }

    @Test
    fun `given an App Passwords site, when order notification for a different remote site is tapped, then open order detail without switching sites`() {
        // GIVEN
        val appPasswordsSite = applicationPasswordsSite()
        lenient().doReturn(appPasswordsSite).whenever(selectedSite).get()
        val orderNotification = testOrderNotification.copy(remoteSiteId = TEST_REMOTE_SITE_ID_2)

        // WHEN
        viewModel.onPushNotificationTapped(1000, orderNotification)

        // THEN
        verify(selectedSite, never()).set(any())
        assertThat(viewModel.event.value).isEqualTo(ViewOrderDetail(orderNotification.uniqueId))
    }

    @Test
    fun `when notifications permission bar allow tapped, then track allow tapped event`() {
        viewModel.onNotificationsPermissionBarAllowButtonTapped()

        verify(analyticsTrackerWrapper).track(AnalyticsEvent.NOTIFICATIONS_RATIONALE_ALLOW_TAPPED)
    }

    @Test
    fun `when notifications permission bar dismiss tapped, then dismiss state is stored through prefs`() {
        viewModel.onNotificationsPermissionBarDismissButtonTapped()

        verify(analyticsTrackerWrapper).track(AnalyticsEvent.NOTIFICATIONS_RATIONALE_DISMISS_TAPPED)
        verify(prefs).setWasNotificationsPermissionBarDismissed(true)
        assertThat(viewModel.isNotificationsPermissionCardVisible.value).isFalse()
    }

    @Test
    fun `given Android 13 app passwords site without notifications permission, when checking notifications permission, then show permission card`() =
        testBlocking {
            // GIVEN
            whenever(systemVersionUtilsWrapper.isAtLeastT()).thenReturn(true)
            whenever(prefs.getWasNotificationsPermissionBarDismissed()).thenReturn(false)
            lenient().doReturn(applicationPasswordsSite()).whenever(selectedSite).get()
            createViewModel()
            viewModel.isNotificationsPermissionCardVisible.observeForever {}

            // WHEN
            viewModel.checkForNotificationsPermission(hasNotificationsPermission = false)

            // THEN
            assertThat(viewModel.isNotificationsPermissionCardVisible.value).isTrue()
            verify(analyticsTrackerWrapper).track(AnalyticsEvent.NOTIFICATIONS_RATIONALE_SHOWN)
        }

    @Test
    fun `given Android 13 Jetpack connection package site without notifications permission, when checking notifications permission, then show permission card`() =
        testBlocking {
            // GIVEN
            whenever(systemVersionUtilsWrapper.isAtLeastT()).thenReturn(true)
            whenever(prefs.getWasNotificationsPermissionBarDismissed()).thenReturn(false)
            lenient().doReturn(jetpackConnectionPackageSite()).whenever(selectedSite).get()
            createViewModel()
            viewModel.isNotificationsPermissionCardVisible.observeForever {}

            // WHEN
            viewModel.checkForNotificationsPermission(hasNotificationsPermission = false)

            // THEN
            assertThat(viewModel.isNotificationsPermissionCardVisible.value).isTrue()
            verify(analyticsTrackerWrapper).track(AnalyticsEvent.NOTIFICATIONS_RATIONALE_SHOWN)
        }

    @Test
    fun `when OS alert allowed, then track allowed event`() {
        viewModel.onNotificationOSAlertAllowed()

        verify(analyticsTrackerWrapper).track(AnalyticsEvent.PUSH_NOTIFICATION_OS_ALERT_ALLOWED)
    }

    @Test
    fun `when OS alert denied, then track denied event`() {
        viewModel.onNotificationOSAlertDenied()

        verify(analyticsTrackerWrapper).track(AnalyticsEvent.PUSH_NOTIFICATION_OS_ALERT_DENIED)
    }

    @Test
    fun `given store has invalid signature, when it is detected, then show the connection error dialog`() =
        testBlocking {
            whenever(selectedSite.observe()).thenReturn(flowOf(SiteModel().apply { siteId = 42L }))
            createViewModel()
            var shown: MainActivityViewModel.StoreConnectionErrorDialogState? = null
            viewModel.storeConnectionErrorDialogState.observeForever { shown = it }

            invalidSignatureFlow.value = 42L
            advanceUntilIdle()

            assertThat(shown).isEqualTo(MainActivityViewModel.StoreConnectionErrorDialogState.InvalidSignature)
        }

    @Test
    fun `given dialog is shown, when the error resolves, then hide the dialog`() = testBlocking {
        whenever(selectedSite.observe()).thenReturn(flowOf(SiteModel().apply { siteId = 42L }))
        createViewModel()
        var shown: MainActivityViewModel.StoreConnectionErrorDialogState? = null
        viewModel.storeConnectionErrorDialogState.observeForever { shown = it }

        invalidSignatureFlow.value = 42L
        advanceUntilIdle()
        invalidSignatureFlow.value = null
        advanceUntilIdle()

        assertThat(shown).isNull()
    }

    @Test
    fun `given dialog is shown, when cancelled, then hide the dialog`() = testBlocking {
        whenever(selectedSite.observe()).thenReturn(flowOf(SiteModel().apply { siteId = 42L }))
        createViewModel()
        var shown: MainActivityViewModel.StoreConnectionErrorDialogState? = null
        viewModel.storeConnectionErrorDialogState.observeForever { shown = it }

        invalidSignatureFlow.value = 42L
        advanceUntilIdle()
        viewModel.onStoreConnectionErrorDismissed()
        advanceUntilIdle()

        assertThat(shown).isNull()
    }

    @Test
    fun `given dialog was dismissed, when app goes to background and store still unreachable, then show again`() =
        testBlocking {
            whenever(selectedSite.observe()).thenReturn(flowOf(SiteModel().apply { siteId = 42L }))
            createViewModel()
            var shown: MainActivityViewModel.StoreConnectionErrorDialogState? = null
            viewModel.storeConnectionErrorDialogState.observeForever { shown = it }

            invalidSignatureFlow.value = 42L
            advanceUntilIdle()
            viewModel.onStoreConnectionErrorDismissed()
            advanceUntilIdle()
            viewModel.onAppBackgrounded()
            advanceUntilIdle()

            assertThat(shown).isEqualTo(MainActivityViewModel.StoreConnectionErrorDialogState.InvalidSignature)
        }

    @Test
    fun `given dialog is shown, when contact support is tapped, then keep dialog and emit support event`() =
        testBlocking {
            whenever(selectedSite.observe()).thenReturn(flowOf(SiteModel().apply { siteId = 42L }))
            createViewModel()
            var shown: MainActivityViewModel.StoreConnectionErrorDialogState? = null
            viewModel.storeConnectionErrorDialogState.observeForever { shown = it }
            var event: MainActivityViewModel.ContactSupportForStoreConnection? = null
            viewModel.event.observeForever {
                if (it is MainActivityViewModel.ContactSupportForStoreConnection) event = it
            }

            invalidSignatureFlow.value = 42L
            advanceUntilIdle()
            viewModel.onStoreConnectionErrorContactSupportClicked()
            advanceUntilIdle()

            assertThat(shown).isEqualTo(MainActivityViewModel.StoreConnectionErrorDialogState.InvalidSignature)
            assertThat(event).isEqualTo(MainActivityViewModel.ContactSupportForStoreConnection)
        }

    @Test
    fun `given application password rejected for another store, when detected, then do not show the dialog`() =
        testBlocking {
            whenever(selectedSite.observe()).thenReturn(flowOf(applicationPasswordsSite().apply { id = 1 }))
            createViewModel()
            var shown: MainActivityViewModel.StoreConnectionErrorDialogState? = null
            viewModel.storeConnectionErrorDialogState.observeForever { shown = it }

            applicationPasswordRejectionFlow.value = rejectionFor(localSiteId = 99)
            advanceUntilIdle()

            assertThat(shown).isNull()
        }

    @Test
    fun `given the application password rejection is cleared, when it resolves, then hide the dialog`() =
        testBlocking {
            whenever(selectedSite.observe()).thenReturn(flowOf(applicationPasswordsSite().apply { id = 1 }))
            createViewModel()
            var shown: MainActivityViewModel.StoreConnectionErrorDialogState? = null
            viewModel.storeConnectionErrorDialogState.observeForever { shown = it }

            applicationPasswordRejectionFlow.value = rejectionFor(localSiteId = 1)
            advanceUntilIdle()
            applicationPasswordRejectionFlow.value = null
            advanceUntilIdle()

            assertThat(shown).isNull()
        }

    @Test
    fun `given application password rejected, when contact support is tapped, then emit the rejection support event`() =
        testBlocking {
            whenever(selectedSite.observe()).thenReturn(flowOf(applicationPasswordsSite().apply { id = 1 }))
            createViewModel()
            var event: MainActivityViewModel.ContactSupportForApplicationPasswordRejected? = null
            viewModel.event.observeForever {
                if (it is MainActivityViewModel.ContactSupportForApplicationPasswordRejected) event = it
            }

            applicationPasswordRejectionFlow.value = rejectionFor(localSiteId = 1)
            advanceUntilIdle()
            viewModel.onStoreConnectionErrorContactSupportClicked()
            advanceUntilIdle()

            assertThat(event).isEqualTo(
                MainActivityViewModel.ContactSupportForApplicationPasswordRejected(apiErrorCode = "custom_plugin_code")
            )
        }

    @Test
    fun `given application password rejected, when log out is tapped, then log out and show the login screen`() =
        testBlocking {
            whenever(selectedSite.observe()).thenReturn(flowOf(applicationPasswordsSite().apply { id = 1 }))
            createViewModel()
            var event: MainActivityViewModel.ShowLoginScreen? = null
            viewModel.event.observeForever {
                if (it is MainActivityViewModel.ShowLoginScreen) event = it
            }

            applicationPasswordRejectionFlow.value = rejectionFor(localSiteId = 1)
            advanceUntilIdle()
            whenever(accountRepository.logout()).thenReturn(true)
            viewModel.onStoreConnectionErrorLogOutClicked()
            advanceUntilIdle()

            verify(accountRepository).logout()
            assertThat(event).isNotNull()
        }

    @Test
    fun `given log out fails, when log out is tapped, then do not show the login screen`() = testBlocking {
        whenever(selectedSite.observe()).thenReturn(flowOf(applicationPasswordsSite().apply { id = 1 }))
        whenever(accountRepository.logout()).thenReturn(false)
        createViewModel()
        var event: MainActivityViewModel.ShowLoginScreen? = null
        viewModel.event.observeForever {
            if (it is MainActivityViewModel.ShowLoginScreen) event = it
        }

        applicationPasswordRejectionFlow.value = rejectionFor(localSiteId = 1)
        advanceUntilIdle()
        viewModel.onStoreConnectionErrorLogOutClicked()
        advanceUntilIdle()

        assertThat(event).isNull()
    }

    @Test
    fun `given log out is in progress, when log out is tapped again, then log out only once`() = testBlocking {
        whenever(selectedSite.observe()).thenReturn(flowOf(applicationPasswordsSite().apply { id = 1 }))
        val logoutGate = CompletableDeferred<Boolean>()
        whenever(accountRepository.logout()).doSuspendableAnswer { logoutGate.await() }
        createViewModel()

        applicationPasswordRejectionFlow.value = rejectionFor(localSiteId = 1)
        advanceUntilIdle()
        viewModel.onStoreConnectionErrorLogOutClicked()
        advanceUntilIdle()
        viewModel.onStoreConnectionErrorLogOutClicked()
        advanceUntilIdle()
        logoutGate.complete(true)
        advanceUntilIdle()

        verify(accountRepository).logout()
    }

    @Test
    fun `given application password rejection was dismissed, when app goes to background, then show it again`() =
        testBlocking {
            whenever(selectedSite.observe()).thenReturn(flowOf(applicationPasswordsSite().apply { id = 1 }))
            createViewModel()
            var shown: MainActivityViewModel.StoreConnectionErrorDialogState? = null
            viewModel.storeConnectionErrorDialogState.observeForever { shown = it }

            applicationPasswordRejectionFlow.value = rejectionFor(localSiteId = 1)
            advanceUntilIdle()
            viewModel.onStoreConnectionErrorDismissed()
            advanceUntilIdle()
            assertThat(shown).isNull()

            viewModel.onAppBackgrounded()
            advanceUntilIdle()

            assertThat(shown).isEqualTo(
                MainActivityViewModel.StoreConnectionErrorDialogState.ApplicationPasswordRejected(
                    serverMessage = "Blocked by a plugin",
                    apiErrorCode = "custom_plugin_code",
                )
            )
        }

    @Test
    fun `given application password rejection for the previous store, when the selected store changes, then hide it`() =
        testBlocking {
            val siteFlow = MutableStateFlow(applicationPasswordsSite().apply { id = 1 })
            whenever(selectedSite.observe()).thenReturn(siteFlow)
            createViewModel()
            var shown: MainActivityViewModel.StoreConnectionErrorDialogState? = null
            viewModel.storeConnectionErrorDialogState.observeForever { shown = it }

            applicationPasswordRejectionFlow.value = rejectionFor(localSiteId = 1)
            advanceUntilIdle()
            assertThat(shown).isEqualTo(
                MainActivityViewModel.StoreConnectionErrorDialogState.ApplicationPasswordRejected(
                    serverMessage = "Blocked by a plugin",
                    apiErrorCode = "custom_plugin_code",
                )
            )

            siteFlow.value = applicationPasswordsSite().apply { id = 2 }
            advanceUntilIdle()

            assertThat(shown).isNull()
        }

    private fun rejectionFor(localSiteId: Int) = StoreConnectionErrorMonitor.ApplicationPasswordRejection(
        localSiteId = localSiteId,
        serverMessage = "Blocked by a plugin",
        apiErrorCode = "custom_plugin_code",
    )

    private fun createViewModel() {
        viewModel = spy(
            MainActivityViewModel(
                savedState = savedStateHandle,
                dispatcher = dispatcher,
                siteStore = siteStore,
                selectedSite = selectedSite,
                storeConnectionErrorMonitor = storeConnectionErrorMonitor,
                notificationHandler = notificationMessageHandler,
                featureAnnouncementRepository = featureAnnouncementRepository,
                buildConfigWrapper = buildConfigWrapper,
                prefs = prefs,
                analyticsTrackerWrapper = analyticsTrackerWrapper,
                resolveAppLink = resolveAppLink,
                privacyRepository = mock(),
                systemVersionUtilsWrapper = systemVersionUtilsWrapper,
                currentTimeProvider = currentTimeProvider,
                moreMenuNewFeatureHandler = moreMenuNewFeatureHandler,
                unseenReviewsCountHandler = unseenReviewsCountHandler,
                determineTrialStatusBarState = mock {
                    on { invoke(any()) } doReturn emptyFlow()
                },
                ageEligibilityChecker = ageEligibilityChecker,
                accountRepository = accountRepository,
                filterSharedImages = filterSharedImages,
            )
        )
    }

    private fun httpsWarningSite(@SiteModel.HttpsConfigurationState state: Int) = SiteModel().apply {
        id = 1
        url = "https://test.com"
        httpsConfigurationState = state
    }

    private fun applicationPasswordsSite() = SiteModel().apply {
        siteId = TEST_REMOTE_SITE_ID_1
        origin = SiteModel.ORIGIN_XMLRPC
        setIsJetpackConnected(false)
        setIsJetpackCPConnected(false)
    }

    private fun jetpackConnectionPackageSite() = SiteModel().apply {
        siteId = TEST_REMOTE_SITE_ID_1
        origin = SiteModel.ORIGIN_WPCOM_REST
        setIsJetpackConnected(false)
        setIsJetpackCPConnected(true)
    }
}
