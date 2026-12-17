package com.woocommerce.android.ui.moremenu

import androidx.lifecycle.SavedStateHandle
import com.woocommerce.android.R
import com.woocommerce.android.analytics.AnalyticsTrackerWrapper
import com.woocommerce.android.notifications.UnseenReviewsCountHandler
import com.woocommerce.android.tools.SelectedSite
import com.woocommerce.android.ui.blaze.BlazeRepository
import com.woocommerce.android.ui.blaze.IsBlazeEnabled
import com.woocommerce.android.ui.google.HasGoogleAdsCampaigns
import com.woocommerce.android.ui.google.IsGoogleForWooEnabled
import com.woocommerce.android.ui.moremenu.domain.MoreMenuRepository
import com.woocommerce.android.ui.payments.taptopay.TapToPayAvailabilityStatus
import com.woocommerce.android.ui.plans.domain.SitePlan
import com.woocommerce.android.ui.plans.repository.SitePlanRepository
import com.woocommerce.android.util.captureValues
import com.woocommerce.android.util.runAndCaptureValues
import com.woocommerce.android.viewmodel.BaseUnitTest
import com.woocommerce.android.viewmodel.MultiLiveEvent
import com.woocommerce.android.viewmodel.ResourceProvider
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.update
import org.assertj.core.api.Assertions.assertThat
import org.junit.Test
import org.mockito.kotlin.any
import org.mockito.kotlin.doReturn
import org.mockito.kotlin.mock
import org.mockito.kotlin.never
import org.mockito.kotlin.verify
import org.mockito.kotlin.whenever
import org.wordpress.android.fluxc.model.AccountModel
import org.wordpress.android.fluxc.model.SiteModel
import org.wordpress.android.fluxc.model.blaze.BlazeBillingSummary
import org.wordpress.android.fluxc.store.AccountStore
import org.wordpress.android.fluxc.store.SiteStore.SiteVisibility
import org.wordpress.android.fluxc.store.blaze.BlazeCampaignsStore
import java.time.ZonedDateTime
import com.woocommerce.android.ui.compose.designsystem.R as DesignSystemR

@ExperimentalCoroutinesApi
class MoreMenuViewModelTests : BaseUnitTest() {
    private val unseenReviewsCountHandler: UnseenReviewsCountHandler = mock {
        on { observeUnseenCount() } doReturn flowOf(0)
    }
    private val selectedSiteFlow = MutableStateFlow(
        SiteModel().apply {
            displayName = "Site"
            url = "url"
        }
    )
    private val selectedSite: SelectedSite = mock {
        on { observe() } doReturn selectedSiteFlow
        on { get() } doReturn selectedSiteFlow.value
    }
    private val moreMenuRepository: MoreMenuRepository = mock {
        on { isInboxEnabled() } doReturn true
    }
    private val accountStore: AccountStore = mock {
        on { account } doReturn AccountModel().apply {
            avatarUrl = "avatar"
        }
    }
    private val planRepository: SitePlanRepository = mock {
        on { fetchCurrentPlanDetails(any()) } doReturn SitePlan(
            name = "",
            expirationDate = ZonedDateTime.now(),
            type = SitePlan.Type.FREE_TRIAL
        )
    }

    private val resourceProvider: ResourceProvider = mock {
        on { getString(R.string.subscription_free_trial) } doReturn "Free Trial"
    }
    private val moreMenuNewFeatureHandler: MoreMenuNewFeatureHandler = mock {
        on { moreMenuPaymentsFeatureWasClicked }.thenReturn(flowOf(true))
    }

    private val isBlazeEnabled: IsBlazeEnabled = mock {
        on { invoke() } doReturn true
    }

    private val isGoogleForWooEnabled: IsGoogleForWooEnabled = mock {
        on { invoke() } doReturn true
    }

    private val hasGoogleAdsCampaigns: HasGoogleAdsCampaigns = mock()

    private val analyticsTrackerWrapper: AnalyticsTrackerWrapper = mock()

    private val blazeCampaignsStore: BlazeCampaignsStore = mock {
        on { getBlazeCampaigns(any()) } doReturn emptyList()
    }
    private val outstandingBalanceFlow = MutableStateFlow<BlazeBillingSummary?>(null)
    private val blazeRepository: BlazeRepository = mock {
        on { outstandingBalance } doReturn outstandingBalanceFlow
    }

    private lateinit var viewModel: MoreMenuViewModel
    private val tapToPayAvailabilityStatus: TapToPayAvailabilityStatus = mock()

    suspend fun setup(setupMocks: suspend () -> Unit = {}) {
        setupMocks()
        viewModel = MoreMenuViewModel(
            savedState = SavedStateHandle(),
            accountStore = accountStore,
            unseenReviewsCountHandler = unseenReviewsCountHandler,
            selectedSite = selectedSite,
            moreMenuRepository = moreMenuRepository,
            moreMenuNewFeatureHandler = moreMenuNewFeatureHandler,
            planRepository = planRepository,
            resourceProvider = resourceProvider,
            blazeCampaignsStore = blazeCampaignsStore,
            blazeRepository = blazeRepository,
            tapToPayAvailabilityStatus = tapToPayAvailabilityStatus,
            isBlazeEnabled = isBlazeEnabled,
            isGoogleForWooEnabled = isGoogleForWooEnabled,
            hasGoogleAdsCampaigns = hasGoogleAdsCampaigns,
            analyticsTrackerWrapper = analyticsTrackerWrapper,
        )
    }

    @Test
    fun `given ttp is available, when building state, then payments icon displayed with badge`() = testBlocking {
        // GIVEN
        val prefsChanges = MutableSharedFlow<Boolean>()
        setup {
            whenever(moreMenuNewFeatureHandler.moreMenuPaymentsFeatureWasClicked).thenReturn(prefsChanges)
            whenever(tapToPayAvailabilityStatus.invoke()).thenReturn(
                TapToPayAvailabilityStatus.Result.Available
            )
        }

        // WHEN
        val states = viewModel.moreMenuViewState.captureValues()
        prefsChanges.emit(false)

        // THEN
        val paymentsButton =
            states.last().menuSections.flatMap { it.items }.first { it.title == R.string.more_menu_button_payments }
        assertThat(paymentsButton.icon).isEqualTo(DesignSystemR.drawable.woo_ds_ic_regular_credit_card_24dp)
        assertThat(paymentsButton.badgeState?.textColor).isEqualTo(
            R.color.color_on_surface
        )
        assertThat(paymentsButton.badgeState?.badgeSize).isEqualTo(
            R.dimen.major_110
        )
        assertThat(paymentsButton.badgeState?.backgroundColor).isEqualTo(
            R.color.color_secondary
        )
        assertThat(paymentsButton.badgeState?.animateAppearance).isEqualTo(true)
        assertThat(paymentsButton.badgeState?.textState?.text).isEqualTo("")
        assertThat(paymentsButton.badgeState?.textState?.fontSize)
            .isEqualTo(R.dimen.text_minor_80)
    }

    @Test
    fun `given ttp is not available, when building state, then payments badge is not displayed`() = testBlocking {
        // GIVEN
        val prefsChanges = MutableSharedFlow<Boolean>()
        setup {
            whenever(tapToPayAvailabilityStatus.invoke()).thenReturn(
                TapToPayAvailabilityStatus.Result.NotAvailable.NfcNotAvailable
            )
            whenever(moreMenuNewFeatureHandler.moreMenuPaymentsFeatureWasClicked).thenReturn(prefsChanges)
        }

        // WHEN
        val states = viewModel.moreMenuViewState.captureValues()
        prefsChanges.emit(false)

        // THEN
        val paymentsButton =
            states.last().menuSections.flatMap { it.items }.first { it.title == R.string.more_menu_button_payments }
        assertThat(paymentsButton.badgeState).isNull()
    }

    @Test
    fun `when building state, then reviews icon displayed`() = testBlocking {
        // GIVEN
        setup {
            whenever(unseenReviewsCountHandler.observeUnseenCount()).thenReturn(flowOf(1))
        }

        // WHEN
        val states = viewModel.moreMenuViewState.captureValues()

        // THEN
        val reviewsButton =
            states.last().menuSections.flatMap { it.items }.first { it.title == R.string.more_menu_button_reviews }
        assertThat(reviewsButton.icon).isEqualTo(DesignSystemR.drawable.woo_ds_ic_regular_star_24dp)
        assertThat(reviewsButton.badgeState?.textColor).isEqualTo(
            R.color.color_on_primary
        )
        assertThat(reviewsButton.badgeState?.badgeSize).isEqualTo(
            R.dimen.major_150
        )
        assertThat(reviewsButton.badgeState?.backgroundColor).isEqualTo(
            R.color.color_primary
        )
        assertThat(reviewsButton.badgeState?.animateAppearance).isEqualTo(false)
        assertThat(reviewsButton.badgeState?.textState?.text).isEqualTo("1")
        assertThat(reviewsButton.badgeState?.textState?.fontSize)
            .isEqualTo(R.dimen.text_minor_80)
    }

    @Test
    fun `given application passwords login, when building state, then store switcher state is disabled `() =
        testBlocking {
            // GIVEN
            selectedSiteFlow.update { it.apply { origin = SiteModel.ORIGIN_XMLRPC } }
            setup()

            // WHEN
            val states = viewModel.moreMenuViewState.captureValues()

            // THEN
            assertThat(states.last().isStoreSwitcherEnabled).isEqualTo(false)
        }

    @Test
    fun `given wpcom login on Jetpack connected site, when building state, then store switcher state is enabled `() =
        testBlocking {
            // GIVEN
            selectedSiteFlow.update {
                it.apply {
                    origin = SiteModel.ORIGIN_WPCOM_REST
                    setIsJetpackConnected(true)
                }
            }

            setup()

            // WHEN
            val states = viewModel.moreMenuViewState.captureValues()

            // THEN
            assertThat(states.last().isStoreSwitcherEnabled).isEqualTo(true)
        }

    @Test
    fun `given wpcom login on Jetpack CP site, when building state, then store switcher state is enabled `() =
        testBlocking {
            // GIVEN
            selectedSiteFlow.update {
                it.apply {
                    origin = SiteModel.ORIGIN_WPCOM_REST
                    setIsJetpackCPConnected(true)
                }
            }

            setup()

            // WHEN
            val states = viewModel.moreMenuViewState.captureValues()

            // THEN
            assertThat(states.last().isStoreSwitcherEnabled).isEqualTo(true)
        }

    @Test
    fun `given site plan is free trial, then free trial name is configured`() = testBlocking {
        // GIVEN
        setup {
            whenever(planRepository.fetchCurrentPlanDetails(any())).thenReturn(
                SitePlan(
                    name = "Test Plan",
                    expirationDate = ZonedDateTime.now(),
                    type = SitePlan.Type.FREE_TRIAL
                )
            )
        }

        // WHEN
        val states = viewModel.moreMenuViewState.captureValues()

        // THEN
        assertThat(states.last().sitePlan).isEqualTo("Free Trial")
    }

    @Test
    fun `given site plan is not free trial, then SitePlan name is used`() = testBlocking {
        // GIVEN
        setup {
            whenever(planRepository.fetchCurrentPlanDetails(any())).thenReturn(
                SitePlan(
                    name = "Test Plan",
                    expirationDate = ZonedDateTime.now(),
                    type = SitePlan.Type.OTHER
                )
            )
        }

        // WHEN
        val states = viewModel.moreMenuViewState.captureValues()

        // THEN
        assertThat(states.last().sitePlan).isEqualTo("Test Plan")
    }

    @Test
    fun `given site plan is WPcom, then SitePlan name is formatted`() = testBlocking {
        // GIVEN
        setup {
            whenever(planRepository.fetchCurrentPlanDetails(any())).thenReturn(
                SitePlan(
                    name = "WordPress.com Test Plan",
                    expirationDate = ZonedDateTime.now(),
                    type = SitePlan.Type.OTHER
                )
            )
        }

        // WHEN
        val states = viewModel.moreMenuViewState.captureValues()

        // THEN
        assertThat(states.last().sitePlan).isEqualTo("Test Plan")
    }

    @Test
    fun `when on view resumed, then new feature handler marks new feature as seen`() = testBlocking {
        // GIVEN
        setup { }

        // WHEN
        viewModel.onViewResumed()

        // THEN
        verify(moreMenuNewFeatureHandler).markNewFeatureAsSeen()
    }

    @Test
    fun `given user never clicked payments and ttp available, when building state, then badge displayed`() =
        testBlocking {
            // GIVEN
            val prefsChanges = MutableSharedFlow<Boolean>()
            setup {
                whenever(tapToPayAvailabilityStatus.invoke()).thenReturn(
                    TapToPayAvailabilityStatus.Result.Available
                )
                whenever(moreMenuNewFeatureHandler.moreMenuPaymentsFeatureWasClicked).thenReturn(prefsChanges)
            }

            // WHEN
            val states = viewModel.moreMenuViewState.captureValues()
            prefsChanges.emit(false)

            // THEN
            assertThat(
                states.last().menuSections.flatMap { it.items }.first {
                    it.title == R.string.more_menu_button_payments
                }.badgeState
            ).isNotNull
        }

    @Test
    fun `given user clicked payments, when building state, then badge is not displayed`() = testBlocking {
        // GIVEN
        val prefsChanges = MutableSharedFlow<Boolean>()
        setup {
            whenever(moreMenuNewFeatureHandler.moreMenuPaymentsFeatureWasClicked).thenReturn(prefsChanges)
        }

        // WHEN
        val states = viewModel.moreMenuViewState.captureValues()
        prefsChanges.emit(true)

        // THEN
        assertThat(
            states.last().menuSections.flatMap { it.items }.first {
                it.title == R.string.more_menu_button_payments
            }.badgeState
        ).isNull()
    }

    @Test
    fun `given site plan is paid Woo Express, then SitePlan name is formatted`() = testBlocking {
        // GIVEN
        setup {
            whenever(planRepository.fetchCurrentPlanDetails(any())).thenReturn(
                SitePlan(
                    name = "Woo Express: Test Plan",
                    expirationDate = ZonedDateTime.now(),
                    type = SitePlan.Type.OTHER
                )
            )
        }

        // WHEN
        val states = viewModel.moreMenuViewState.captureValues()

        // THEN
        assertThat(states.last().sitePlan).isEqualTo("Test Plan")
    }

    @Test
    fun `given site plan is null, then SitePlan name is empty`() = testBlocking {
        // GIVEN
        setup {
            whenever(planRepository.fetchCurrentPlanDetails(any())).thenReturn(null)
        }

        // WHEN
        val states = viewModel.moreMenuViewState.captureValues()

        // THEN
        assertThat(states.last().sitePlan).isEqualTo("")
    }

    @Test
    fun `given no blaze campaigns, when user clicks on blaze, then start campaign creation`() = testBlocking {
        setup {
            whenever(blazeCampaignsStore.getBlazeCampaigns(any())).thenReturn(emptyList())
        }

        val state = viewModel.moreMenuViewState.captureValues().last()
        val button = state.menuSections.flatMap { it.items }.first { it.title == R.string.more_menu_button_blaze }
        val event = viewModel.event.runAndCaptureValues {
            button.onClick()
        }.last()

        assertThat(event).isInstanceOf(MoreMenuEvent.OpenBlazeCampaignCreationEvent::class.java)
    }

    @Test
    fun `given existing blaze campaigns, when user clicks on blaze, then show campaigns list`() = testBlocking {
        setup {
            whenever(blazeCampaignsStore.getBlazeCampaigns(any()))
                .thenReturn(listOf(mock()))
        }

        val state = viewModel.moreMenuViewState.captureValues().last()
        val button = state.menuSections.flatMap { it.items }.first { it.title == R.string.more_menu_button_blaze }
        val event = viewModel.event.runAndCaptureValues {
            button.onClick()
        }.last()

        assertThat(event).isEqualTo(MoreMenuEvent.OpenBlazeCampaignListEvent)
    }

    @Test
    fun `given no blaze campaigns and an outstanding balance, when user clicks on blaze, then show campaigns list`() =
        testBlocking {
            // GIVEN
            outstandingBalanceFlow.value = OUTSTANDING_BALANCE
            setup()
            val state = viewModel.moreMenuViewState.captureValues().last()
            val button = state.menuSections.flatMap { it.items }.first { it.title == R.string.more_menu_button_blaze }

            // WHEN
            val event = viewModel.event.runAndCaptureValues {
                button.onClick()
            }.last()

            // THEN
            assertThat(event).isEqualTo(MoreMenuEvent.OpenBlazeCampaignListEvent)
        }

    @Test
    fun `given blaze is not enabled, when screen loads, then do not fetch outstanding balance`() = testBlocking {
        // WHEN
        setup {
            whenever(isBlazeEnabled.invoke()).thenReturn(false)
        }

        // THEN
        verify(blazeRepository, never()).fetchOutstandingBalance()
    }

    @Test
    fun `when building state, then all optional buttons start with loading state`() = testBlocking {
        // GIVEN
        setup {
            whenever(isBlazeEnabled.invoke()).thenReturn(true)
            whenever(isGoogleForWooEnabled.invoke()).thenReturn(true)
            whenever(moreMenuRepository.isUpgradesEnabled()).thenReturn(true)
            whenever(moreMenuRepository.isInboxEnabled()).thenReturn(true)
        }

        // WHEN
        val states = viewModel.moreMenuViewState.captureValues()

        // THEN
        val items = states.first().menuSections.flatMap { it.items }
        assertThat(items.first { it.title == R.string.more_menu_button_subscriptions }.state)
            .isEqualTo(MoreMenuItemButton.State.Loading)
        assertThat(items.first { it.title == R.string.more_menu_button_google }.state)
            .isEqualTo(MoreMenuItemButton.State.Loading)
        assertThat(items.first { it.title == R.string.more_menu_button_blaze }.state)
            .isEqualTo(MoreMenuItemButton.State.Loading)
        assertThat(items.first { it.title == R.string.more_menu_button_inbox }.state)
            .isEqualTo(MoreMenuItemButton.State.Loading)
    }

    @Test
    fun `when building state, then sections and items use the original hierarchy and order`() = testBlocking {
        // GIVEN
        setup {
            whenever(moreMenuRepository.isUpgradesEnabled()).thenReturn(true)
        }

        // WHEN
        val state = viewModel.moreMenuViewState.captureValues().last()

        // THEN
        assertThat(state.menuSections.map { it.title }).containsExactly(
            R.string.more_menu_settings_section_title,
            R.string.more_menu_general_section_title,
        )
        assertThat(state.menuSections[0].items.map { it.title }).containsExactly(
            R.string.more_menu_button_settings,
            R.string.more_menu_button_subscriptions,
        )
        assertThat(state.menuSections[1].items.map { it.title }).containsExactly(
            R.string.more_menu_button_payments,
            R.string.more_menu_button_google,
            R.string.more_menu_button_blaze,
            R.string.more_menu_button_wс_admin,
            R.string.more_menu_button_store,
            R.string.more_menu_button_coupons,
            R.string.more_menu_button_reviews,
            R.string.more_menu_button_customers,
            R.string.more_menu_button_inbox,
        )
    }

    @Test
    fun `given optional actions are unavailable, when state resolves, then hidden rows are removed in place`() =
        testBlocking {
            // GIVEN
            setup {
                whenever(isBlazeEnabled.invoke()).thenReturn(false)
                whenever(isGoogleForWooEnabled.invoke()).thenReturn(false)
                whenever(moreMenuRepository.isUpgradesEnabled()).thenReturn(false)
                whenever(moreMenuRepository.isInboxEnabled()).thenReturn(false)
            }

            // WHEN
            val state = viewModel.moreMenuViewState.captureValues().last()

            // THEN
            assertThat(state.menuSections.map { it.title }).containsExactly(
                R.string.more_menu_settings_section_title,
                R.string.more_menu_general_section_title,
            )
            assertThat(state.menuSections[0].items.map { it.title }).containsExactly(
                R.string.more_menu_button_settings,
            )
            assertThat(state.menuSections[1].items.map { it.title }).containsExactly(
                R.string.more_menu_button_payments,
                R.string.more_menu_button_wс_admin,
                R.string.more_menu_button_store,
                R.string.more_menu_button_coupons,
                R.string.more_menu_button_reviews,
                R.string.more_menu_button_customers,
            )
        }

    @Test
    fun `given a large unseen review count, when building state, then semantic count is not capped`() = testBlocking {
        // GIVEN
        setup {
            whenever(unseenReviewsCountHandler.observeUnseenCount()).thenReturn(flowOf(1234))
        }

        // WHEN
        val state = viewModel.moreMenuViewState.captureValues().last()

        // THEN
        val reviewBadge = state.menuSections.flatMap { it.items }
            .first { it.title == R.string.more_menu_button_reviews }
            .badgeState
        assertThat(reviewBadge?.textState?.text).isEqualTo("1234")
    }

    @Test
    fun `when admin button clicked, then launch url in authenticated web view`() = testBlocking {
        // GIVEN
        setup()

        // WHEN
        val state = viewModel.moreMenuViewState.captureValues().last()
        val button = state.menuSections.flatMap { it.items }
            .first { it.title == R.string.more_menu_button_wс_admin }
        val event = viewModel.event.runAndCaptureValues {
            button.onClick()
        }.last()

        // THEN
        assertThat(event).isInstanceOf(MultiLiveEvent.Event.LaunchUrlInAuthenticatedWebView::class.java)
    }

    @Test
    fun `given a self-hosted site, when view store clicked, then store url to share is the site url`() =
        testBlocking {
            // GIVEN
            selectedSiteFlow.update {
                it.apply {
                    url = "https://example.com"
                    setIsWPComAtomic(false)
                }
            }
            setup()

            // WHEN
            val event = clickViewStore()

            // THEN
            assertThat(event.url).isEqualTo("https://example.com")
            assertThat(event.storeUrlToShare).isEqualTo("https://example.com")
        }

    @Test
    fun `given a private atomic site, when view store clicked, then store url to share is null`() = testBlocking {
        // GIVEN
        selectedSiteFlow.update {
            it.apply {
                url = "https://example.com"
                setIsWPComAtomic(true)
                publishedStatus = SiteVisibility.PRIVATE.value()
            }
        }
        setup()

        // WHEN
        val event = clickViewStore()

        // THEN
        assertThat(event.url).isEqualTo("https://example.com")
        assertThat(event.storeUrlToShare).isNull()
    }

    @Test
    fun `when building state, then ai assistant entry point is not part of more menu`() = testBlocking {
        // GIVEN
        setup()

        // WHEN
        val state = viewModel.moreMenuViewState.captureValues().last()

        // THEN
        val items = state.menuSections.flatMap { it.items }
        assertThat(MoreMenuItemButton.Type.entries.map { it.name }).doesNotContain("AiAssistant")
        assertThat(items.map { it.title }).doesNotContain(R.string.more_menu_button_ai_assistant)
        assertThat(items.map { it.description }).doesNotContain(R.string.more_menu_button_ai_assistant_description)
        assertThat(items.map { it.icon }).doesNotContain(R.drawable.ic_more_menu_ai_assistant)
    }

    private fun clickViewStore(): MultiLiveEvent.Event.LaunchUrlInAuthenticatedWebView {
        val state = viewModel.moreMenuViewState.captureValues().last()
        val button = state.menuSections.flatMap { it.items }
            .first { it.title == R.string.more_menu_button_store }
        return viewModel.event.runAndCaptureValues {
            button.onClick()
        }.last() as MultiLiveEvent.Event.LaunchUrlInAuthenticatedWebView
    }

    companion object {
        val OUTSTANDING_BALANCE = BlazeBillingSummary(
            debt = 25.05,
            paymentLinks = listOf(
                BlazeBillingSummary.PaymentLink(date = null, amount = 25.05, url = "https://example.com/pay")
            )
        )
    }
}
