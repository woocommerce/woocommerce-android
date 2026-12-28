package com.woocommerce.android.ui.woopos.parkedcarts.list

import androidx.arch.core.executor.testing.InstantTaskExecutorRule
import app.cash.turbine.test
import com.woocommerce.android.R
import com.woocommerce.android.ui.woopos.home.ChildToParentEvent
import com.woocommerce.android.ui.woopos.home.WooPosChildrenToParentEventSender
import com.woocommerce.android.ui.woopos.parkedcarts.ResumeError
import com.woocommerce.android.ui.woopos.parkedcarts.ResumeParkedCartException
import com.woocommerce.android.ui.woopos.parkedcarts.SnapshotResult
import com.woocommerce.android.ui.woopos.parkedcarts.WooPosCurrentCart
import com.woocommerce.android.ui.woopos.parkedcarts.WooPosParkCartRequest
import com.woocommerce.android.ui.woopos.parkedcarts.WooPosParkedCart
import com.woocommerce.android.ui.woopos.parkedcarts.WooPosParkedCartSnapshot
import com.woocommerce.android.ui.woopos.parkedcarts.WooPosParkedCartThumbnails
import com.woocommerce.android.ui.woopos.parkedcarts.WooPosParkedCartsRepository
import com.woocommerce.android.ui.woopos.parkedcarts.WooPosParkedCartsRepository.DeleteOutcome
import com.woocommerce.android.ui.woopos.parkedcarts.WooPosResolvedParkedCart
import com.woocommerce.android.ui.woopos.parkedcarts.WooPosResumeParkedCart
import com.woocommerce.android.ui.woopos.root.navigation.WooPosNavigationEvent
import com.woocommerce.android.ui.woopos.util.WooPosCoroutineTestRule
import com.woocommerce.android.ui.woopos.util.analytics.WooPosAnalyticsEvent
import com.woocommerce.android.ui.woopos.util.analytics.WooPosAnalyticsTracker
import com.woocommerce.android.viewmodel.ResourceProvider
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.runTest
import org.assertj.core.api.Assertions.assertThat
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.mockito.kotlin.any
import org.mockito.kotlin.anyOrNull
import org.mockito.kotlin.doSuspendableAnswer
import org.mockito.kotlin.inOrder
import org.mockito.kotlin.mock
import org.mockito.kotlin.never
import org.mockito.kotlin.times
import org.mockito.kotlin.verify
import org.mockito.kotlin.whenever
import java.time.Clock
import java.time.Instant
import java.time.ZoneOffset
import java.util.Date

@OptIn(ExperimentalCoroutinesApi::class)
class WooPosParkedCartsViewModelTest {
    @Rule
    @JvmField
    val coroutinesTestRule = WooPosCoroutineTestRule()

    @Rule
    @JvmField
    val instantTaskRule = InstantTaskExecutorRule()

    private val repository: WooPosParkedCartsRepository = mock()
    private val resumeParkedCart: WooPosResumeParkedCart = mock()
    private val rowFormatter: WooPosParkedCartRowFormatter = mock()
    private val thumbnails: WooPosParkedCartThumbnails = mock()
    private val childrenToParentEventSender: WooPosChildrenToParentEventSender = mock()
    private val analyticsTracker: WooPosAnalyticsTracker = mock()
    private val resourceProvider: ResourceProvider = mock()
    private val now = Instant.parse("2026-12-11T10:00:00Z")
    private val clock = Clock.fixed(now, ZoneOffset.UTC)

    private val olderCart = parkedCart(id = 1L, parkedAt = Date.from(now.minusSeconds(3_600)))
    private val newerCart = parkedCart(id = 2L, parkedAt = Date.from(now.minusSeconds(60)))
    private val resolved = WooPosResolvedParkedCart(rows = emptyList(), missingCouponCodes = emptyList())

    private val emptyCart = request(isCartEmpty = true, canPark = false)
    private val parkableCart = request(isCartEmpty = false, canPark = true)
    private val unparkableCart = request(isCartEmpty = false, canPark = false)
    private val currentCart = WooPosCurrentCart()

    @Before
    fun setUp() = runTest {
        whenever(rowFormatter.format(any(), any())).thenAnswer {
            val cart = it.getArgument<WooPosParkedCart>(0)
            row(cart.id)
        }
        whenever(repository.loadParkedCarts()).thenReturn(Result.success(listOf(olderCart, newerCart)))
        whenever(thumbnails(any())).thenReturn(emptyMap())
        whenever(resourceProvider.getString(R.string.woopos_parked_carts_resume_already_resumed))
            .thenReturn("Already resumed")
        whenever(resourceProvider.getString(R.string.woopos_parked_carts_resume_failed)).thenReturn("Resume failed")
        whenever(resourceProvider.getString(R.string.woopos_parked_carts_resume_unsupported)).thenReturn("Unsupported")
        whenever(resourceProvider.getString(R.string.woopos_parked_carts_resume_park_current_failed))
            .thenReturn("Park current failed")
        whenever(resourceProvider.getString(R.string.woopos_parked_carts_resume_failed_after_parking))
            .thenReturn("Failed after parking")
        whenever(resourceProvider.getString(R.string.woopos_parked_carts_delete_failed)).thenReturn("Delete failed")
        whenever(resourceProvider.getString(R.string.woopos_orders_loading_error_message)).thenReturn("Load error")
    }

    @Test
    fun `when created, then loads and shows rows newest first`() = runTest {
        // WHEN
        val viewModel = createStartedViewModel()

        // THEN
        assertThat(viewModel.state.value).isEqualTo(
            WooPosParkedCartsState.Content(
                rows = listOf(row(2L), row(1L)),
                isRefreshing = false,
                resumingCartId = null,
            )
        )
        verify(rowFormatter).format(newerCart, Date.from(now))
    }

    @Test
    fun `given no carts, when created, then Empty`() = runTest {
        // GIVEN
        whenever(repository.loadParkedCarts()).thenReturn(Result.success(emptyList()))

        // WHEN
        val viewModel = createStartedViewModel()

        // THEN
        assertThat(viewModel.state.value).isEqualTo(WooPosParkedCartsState.Empty)
    }

    @Test
    fun `given load fails, when created, then Error`() = runTest {
        // GIVEN
        whenever(repository.loadParkedCarts()).thenReturn(Result.failure(Exception("boom")))

        // WHEN
        val viewModel = createStartedViewModel()

        // THEN
        assertThat(viewModel.state.value).isEqualTo(WooPosParkedCartsState.Error("Load error"))
    }

    @Test
    fun `given load failed, when Retry, then loads again and shows rows`() = runTest {
        // GIVEN
        whenever(repository.loadParkedCarts())
            .thenReturn(Result.failure(Exception("boom")))
            .thenReturn(Result.success(listOf(newerCart)))
        val viewModel = createStartedViewModel()

        // WHEN
        viewModel.onUIEvent(WooPosParkedCartsUIEvent.RetryClicked)

        // THEN
        assertThat((viewModel.state.value as WooPosParkedCartsState.Content).rows).containsExactly(row(2L))
    }

    @Test
    fun `given content, when refresh fails, then content is kept and message shown`() = runTest {
        // GIVEN
        val viewModel = createStartedViewModel()
        whenever(repository.loadParkedCarts()).thenReturn(Result.failure(Exception("boom")))

        viewModel.message.test {
            // WHEN
            viewModel.onUIEvent(WooPosParkedCartsUIEvent.PullToRefresh)

            // THEN
            assertThat(awaitItem()).isEqualTo("Load error")
        }
        val state = viewModel.state.value as WooPosParkedCartsState.Content
        assertThat(state.rows).containsExactly(row(2L), row(1L))
        assertThat(state.isRefreshing).isFalse()
    }

    @Test
    fun `given empty cart, when row tapped, then resumes and sends ParkedCartResumed and GoBack`() = runTest {
        // GIVEN
        whenever(resumeParkedCart(newerCart)).thenReturn(Result.success(resolved))
        val viewModel = createStartedViewModel(emptyCart)

        viewModel.navigationEvent.test {
            // WHEN
            viewModel.onUIEvent(WooPosParkedCartsUIEvent.RowClicked(2L))

            // THEN
            assertThat(awaitItem()).isEqualTo(WooPosNavigationEvent.GoBack)
        }
        verify(childrenToParentEventSender).sendToParent(ChildToParentEvent.ParkedCartResumed(resolved))
        verify(analyticsTracker).track(WooPosAnalyticsEvent.Event.ParkedCartResumed)
        assertThat(viewModel.dialog.value).isNull()
    }

    @Test
    fun `given no current cart, when row tapped, then Replace dialog`() = runTest {
        // GIVEN
        val viewModel = createStartedViewModel(cart = null)

        // WHEN
        viewModel.onUIEvent(WooPosParkedCartsUIEvent.RowClicked(2L))

        // THEN
        assertThat(viewModel.dialog.value).isEqualTo(ResumeDialog.Replace(cartId = 2L))
        verify(resumeParkedCart, never()).invoke(any())
    }

    @Test
    fun `given parkable cart, when row tapped, then ParkFirst dialog`() = runTest {
        // GIVEN
        val viewModel = createStartedViewModel(parkableCart)

        // WHEN
        viewModel.onUIEvent(WooPosParkedCartsUIEvent.RowClicked(2L))

        // THEN
        assertThat(viewModel.dialog.value).isEqualTo(ResumeDialog.ParkFirst(cartId = 2L))
        verify(resumeParkedCart, never()).invoke(any())
    }

    @Test
    fun `given the cart became parkable after the list opened, when row tapped, then ParkFirst dialog`() = runTest {
        // GIVEN
        val viewModel = createStartedViewModel(unparkableCart)
        currentCart.update(parkableCart)

        // WHEN
        viewModel.onUIEvent(WooPosParkedCartsUIEvent.RowClicked(2L))

        // THEN
        assertThat(viewModel.dialog.value).isEqualTo(ResumeDialog.ParkFirst(cartId = 2L))
    }

    @Test
    fun `given non-empty unparkable cart, when row tapped, then Replace dialog`() = runTest {
        // GIVEN
        val viewModel = createStartedViewModel(unparkableCart)

        // WHEN
        viewModel.onUIEvent(WooPosParkedCartsUIEvent.RowClicked(2L))

        // THEN
        assertThat(viewModel.dialog.value).isEqualTo(ResumeDialog.Replace(cartId = 2L))
        verify(resumeParkedCart, never()).invoke(any())
    }

    @Test
    fun `given Replace dialog, when Replace clicked, then dialog closed and cart resumed without parking`() = runTest {
        // GIVEN
        whenever(resumeParkedCart(newerCart)).thenReturn(Result.success(resolved))
        val viewModel = createStartedViewModel(unparkableCart)
        viewModel.onUIEvent(WooPosParkedCartsUIEvent.RowClicked(2L))

        // WHEN
        viewModel.onUIEvent(WooPosParkedCartsUIEvent.ReplaceClicked)

        // THEN
        assertThat(viewModel.dialog.value).isNull()
        verify(resumeParkedCart).invoke(newerCart)
        verify(repository, never()).park(any(), anyOrNull())
    }

    @Test
    fun `given dialog, when dismissed, then dialog closed and nothing resumed`() = runTest {
        // GIVEN
        val viewModel = createStartedViewModel(parkableCart)
        viewModel.onUIEvent(WooPosParkedCartsUIEvent.RowClicked(2L))

        // WHEN
        viewModel.onUIEvent(WooPosParkedCartsUIEvent.DialogDismissed)

        // THEN
        assertThat(viewModel.dialog.value).isNull()
        verify(resumeParkedCart, never()).invoke(any())
    }

    @Test
    fun `given resume in progress, when another row tapped, then resume called once`() = runTest {
        // GIVEN
        val resumeResult = CompletableDeferred<Result<WooPosResolvedParkedCart>>()
        whenever(resumeParkedCart(any())).doSuspendableAnswer { resumeResult.await() }
        val viewModel = createStartedViewModel(emptyCart)
        viewModel.onUIEvent(WooPosParkedCartsUIEvent.RowClicked(2L))
        assertThat((viewModel.state.value as WooPosParkedCartsState.Content).resumingCartId).isEqualTo(2L)

        // WHEN
        viewModel.onUIEvent(WooPosParkedCartsUIEvent.RowClicked(1L))
        viewModel.onUIEvent(WooPosParkedCartsUIEvent.RowClicked(2L))
        resumeResult.complete(Result.failure(ResumeParkedCartException(ResumeError.Failed)))

        // THEN
        verify(resumeParkedCart, times(1)).invoke(any())
        assertThat((viewModel.state.value as WooPosParkedCartsState.Content).resumingCartId).isNull()
    }

    @Test
    fun `given resume in progress, when BackClicked, then GoBack is not sent`() = runTest {
        // GIVEN
        val resumeResult = CompletableDeferred<Result<WooPosResolvedParkedCart>>()
        whenever(resumeParkedCart(any())).doSuspendableAnswer { resumeResult.await() }
        val viewModel = createStartedViewModel(emptyCart)
        viewModel.onUIEvent(WooPosParkedCartsUIEvent.RowClicked(2L))

        viewModel.navigationEvent.test {
            // WHEN
            viewModel.onUIEvent(WooPosParkedCartsUIEvent.BackClicked)

            // THEN
            expectNoEvents()
        }
        resumeResult.complete(Result.failure(ResumeParkedCartException(ResumeError.Failed)))
    }

    @Test
    fun `given AlreadyResumed, when row tapped, then message and list reloaded`() = runTest {
        // GIVEN
        whenever(resumeParkedCart(newerCart))
            .thenReturn(Result.failure(ResumeParkedCartException(ResumeError.AlreadyResumed)))
        val viewModel = createStartedViewModel(emptyCart)
        whenever(repository.loadParkedCarts()).thenReturn(Result.success(listOf(olderCart)))

        viewModel.message.test {
            // WHEN
            viewModel.onUIEvent(WooPosParkedCartsUIEvent.RowClicked(2L))

            // THEN
            assertThat(awaitItem()).isEqualTo("Already resumed")
        }
        verify(repository, times(2)).loadParkedCarts()
        assertThat((viewModel.state.value as WooPosParkedCartsState.Content).rows).containsExactly(row(1L))
        verify(childrenToParentEventSender, never()).sendToParent(any())
    }

    @Test
    fun `given UnsupportedSnapshot, when row tapped, then unsupported message`() = runTest {
        // GIVEN
        whenever(resumeParkedCart(newerCart))
            .thenReturn(Result.failure(ResumeParkedCartException(ResumeError.UnsupportedSnapshot)))
        val viewModel = createStartedViewModel(emptyCart)

        viewModel.message.test {
            // WHEN
            viewModel.onUIEvent(WooPosParkedCartsUIEvent.RowClicked(2L))

            // THEN
            assertThat(awaitItem()).isEqualTo("Unsupported")
        }
    }

    @Test
    fun `given resume Failed, when row tapped, then resume failed message`() = runTest {
        // GIVEN
        whenever(resumeParkedCart(newerCart))
            .thenReturn(Result.failure(ResumeParkedCartException(ResumeError.Failed)))
        val viewModel = createStartedViewModel(emptyCart)

        viewModel.message.test {
            // WHEN
            viewModel.onUIEvent(WooPosParkedCartsUIEvent.RowClicked(2L))

            // THEN
            assertThat(awaitItem()).isEqualTo("Resume failed")
        }
    }

    @Test
    fun `when park and resume, then parks the current cart without a name, sends CartParked and resumes`() = runTest {
        // GIVEN
        whenever(repository.park(parkableCart, null)).thenReturn(Result.success(Unit))
        whenever(resumeParkedCart(newerCart)).thenReturn(Result.success(resolved))
        val viewModel = createStartedViewModel(parkableCart)
        viewModel.onUIEvent(WooPosParkedCartsUIEvent.RowClicked(2L))

        viewModel.navigationEvent.test {
            // WHEN
            viewModel.onUIEvent(WooPosParkedCartsUIEvent.ParkAndResumeClicked)

            // THEN
            assertThat(awaitItem()).isEqualTo(WooPosNavigationEvent.GoBack)
        }
        verify(repository).park(parkableCart, null)
        verify(analyticsTracker).track(WooPosAnalyticsEvent.Event.CartParked)
        inOrder(childrenToParentEventSender) {
            verify(childrenToParentEventSender).sendToParent(ChildToParentEvent.CartParked)
            verify(childrenToParentEventSender).sendToParent(ChildToParentEvent.ParkedCartResumed(resolved))
        }
        assertThat(viewModel.dialog.value).isNull()
    }

    @Test
    fun `when park and resume and park fails, then park-current-failed message and no resume`() = runTest {
        // GIVEN
        whenever(repository.park(any(), anyOrNull())).thenReturn(Result.failure(Exception("boom")))
        val viewModel = createStartedViewModel(parkableCart)
        viewModel.onUIEvent(WooPosParkedCartsUIEvent.RowClicked(2L))

        viewModel.message.test {
            // WHEN
            viewModel.onUIEvent(WooPosParkedCartsUIEvent.ParkAndResumeClicked)

            // THEN
            assertThat(awaitItem()).isEqualTo("Park current failed")
        }
        verify(resumeParkedCart, never()).invoke(any())
        verify(childrenToParentEventSender, never()).sendToParent(ChildToParentEvent.CartParked)
        verify(analyticsTracker, never()).track(WooPosAnalyticsEvent.Event.CartParked)
        assertThat((viewModel.state.value as WooPosParkedCartsState.Content).resumingCartId).isNull()
    }

    @Test
    fun `when park and resume and resume fails, then CartParked sent and failed-after-parking message`() = runTest {
        // GIVEN
        whenever(repository.park(any(), anyOrNull())).thenReturn(Result.success(Unit))
        whenever(resumeParkedCart(newerCart))
            .thenReturn(Result.failure(ResumeParkedCartException(ResumeError.Failed)))
        val viewModel = createStartedViewModel(parkableCart)
        viewModel.onUIEvent(WooPosParkedCartsUIEvent.RowClicked(2L))

        viewModel.message.test {
            // WHEN
            viewModel.onUIEvent(WooPosParkedCartsUIEvent.ParkAndResumeClicked)

            // THEN
            assertThat(awaitItem()).isEqualTo("Failed after parking")
        }
        verify(childrenToParentEventSender).sendToParent(ChildToParentEvent.CartParked)
        verify(childrenToParentEventSender, never()).sendToParent(ChildToParentEvent.ParkedCartResumed(resolved))
    }

    @Test
    fun `given current cart was parked and resume failed, when row tapped again, then resumes without a dialog`() =
        runTest {
            // GIVEN
            whenever(repository.park(any(), anyOrNull())).thenReturn(Result.success(Unit))
            whenever(resumeParkedCart(newerCart))
                .thenReturn(Result.failure(ResumeParkedCartException(ResumeError.Failed)))
                .thenReturn(Result.success(resolved))
            // Home clears the parked cart, which empties the current cart
            whenever(childrenToParentEventSender.sendToParent(ChildToParentEvent.CartParked)).thenAnswer {
                currentCart.update(emptyCart)
            }
            val viewModel = createStartedViewModel(parkableCart)
            viewModel.onUIEvent(WooPosParkedCartsUIEvent.RowClicked(2L))
            viewModel.onUIEvent(WooPosParkedCartsUIEvent.ParkAndResumeClicked)

            // WHEN
            viewModel.onUIEvent(WooPosParkedCartsUIEvent.RowClicked(2L))

            // THEN
            assertThat(viewModel.dialog.value).isNull()
            verify(repository, times(1)).park(any(), anyOrNull())
            verify(resumeParkedCart, times(2)).invoke(newerCart)
        }

    @Test
    fun `when delete tapped, then delete dialog shown and nothing deleted`() = runTest {
        // GIVEN
        val viewModel = createStartedViewModel()

        // WHEN
        viewModel.onUIEvent(WooPosParkedCartsUIEvent.DeleteClicked(2L))

        // THEN
        assertThat(viewModel.deleteDialog.value).isEqualTo(DeleteDialog(cartId = 2L, isDeleting = false))
        verify(repository, never()).deleteIfStillParked(any())
    }

    @Test
    fun `given delete dialog, when dismissed, then dialog closed and nothing deleted`() = runTest {
        // GIVEN
        val viewModel = createStartedViewModel()
        viewModel.onUIEvent(WooPosParkedCartsUIEvent.DeleteClicked(2L))

        // WHEN
        viewModel.onUIEvent(WooPosParkedCartsUIEvent.DeleteDismissed)

        // THEN
        assertThat(viewModel.deleteDialog.value).isNull()
        verify(repository, never()).deleteIfStillParked(any())
        assertThat((viewModel.state.value as WooPosParkedCartsState.Content).rows).containsExactly(row(2L), row(1L))
    }

    @Test
    fun `given delete confirmed, when the store has not answered, then dialog loading and row disabled`() = runTest {
        // GIVEN
        val deleteResult = CompletableDeferred<Result<DeleteOutcome>>()
        whenever(repository.deleteIfStillParked(2L)).doSuspendableAnswer { deleteResult.await() }
        val viewModel = createStartedViewModel()
        viewModel.onUIEvent(WooPosParkedCartsUIEvent.DeleteClicked(2L))

        // WHEN
        viewModel.onUIEvent(WooPosParkedCartsUIEvent.DeleteConfirmed)

        // THEN
        assertThat(viewModel.deleteDialog.value).isEqualTo(DeleteDialog(cartId = 2L, isDeleting = true))
        assertThat(viewModel.deletingCartIds()).containsExactly(2L)
        deleteResult.complete(Result.success(DeleteOutcome.DELETED))
    }

    @Test
    fun `given delete loading, when dismissed, then dialog stays open`() = runTest {
        // GIVEN
        val deleteResult = CompletableDeferred<Result<DeleteOutcome>>()
        whenever(repository.deleteIfStillParked(2L)).doSuspendableAnswer { deleteResult.await() }
        val viewModel = createStartedViewModel()
        viewModel.onUIEvent(WooPosParkedCartsUIEvent.DeleteClicked(2L))
        viewModel.onUIEvent(WooPosParkedCartsUIEvent.DeleteConfirmed)

        // WHEN
        viewModel.onUIEvent(WooPosParkedCartsUIEvent.DeleteDismissed)

        // THEN
        assertThat(viewModel.deleteDialog.value).isEqualTo(DeleteDialog(cartId = 2L, isDeleting = true))
        deleteResult.complete(Result.success(DeleteOutcome.DELETED))
    }

    @Test
    fun `given delete loading, when confirmed again, then delete called once`() = runTest {
        // GIVEN
        val deleteResult = CompletableDeferred<Result<DeleteOutcome>>()
        whenever(repository.deleteIfStillParked(2L)).doSuspendableAnswer { deleteResult.await() }
        val viewModel = createStartedViewModel()
        viewModel.onUIEvent(WooPosParkedCartsUIEvent.DeleteClicked(2L))
        viewModel.onUIEvent(WooPosParkedCartsUIEvent.DeleteConfirmed)

        // WHEN
        viewModel.onUIEvent(WooPosParkedCartsUIEvent.DeleteConfirmed)
        deleteResult.complete(Result.success(DeleteOutcome.DELETED))

        // THEN
        verify(repository, times(1)).deleteIfStillParked(2L)
    }

    @Test
    fun `given still parked, when delete confirmed, then dialog closed, row removed and ParkedCartDeleted tracked`() =
        runTest {
            // GIVEN
            whenever(repository.deleteIfStillParked(2L)).thenReturn(Result.success(DeleteOutcome.DELETED))
            val viewModel = createStartedViewModel()

            // WHEN
            viewModel.deleteCart(2L)

            // THEN
            assertThat(viewModel.deleteDialog.value).isNull()
            assertThat((viewModel.state.value as WooPosParkedCartsState.Content).rows).containsExactly(row(1L))
            assertThat(viewModel.deletingCartIds()).isEmpty()
            verify(analyticsTracker).track(WooPosAnalyticsEvent.Event.ParkedCartDeleted)
        }

    @Test
    fun `when the last cart is deleted, then Empty`() = runTest {
        // GIVEN
        whenever(repository.loadParkedCarts()).thenReturn(Result.success(listOf(newerCart)))
        whenever(repository.deleteIfStillParked(2L)).thenReturn(Result.success(DeleteOutcome.DELETED))
        val viewModel = createStartedViewModel()

        // WHEN
        viewModel.deleteCart(2L)

        // THEN
        assertThat(viewModel.state.value).isEqualTo(WooPosParkedCartsState.Empty)
    }

    @Test
    fun `when delete or its re-read fails, then dialog closed, row kept and delete message shown`() = runTest {
        // GIVEN
        whenever(repository.deleteIfStillParked(2L)).thenReturn(Result.failure(Exception("boom")))
        val viewModel = createStartedViewModel()

        viewModel.message.test {
            // WHEN
            viewModel.deleteCart(2L)

            // THEN
            assertThat(awaitItem()).isEqualTo("Delete failed")
        }
        assertThat(viewModel.deleteDialog.value).isNull()
        assertThat(viewModel.deletingCartIds()).isEmpty()
        assertThat((viewModel.state.value as WooPosParkedCartsState.Content).rows).containsExactly(row(2L), row(1L))
        verify(analyticsTracker, never()).track(WooPosAnalyticsEvent.Event.ParkedCartDeleted)
    }

    @Test
    fun `given the order is no longer parked, when delete confirmed, then row removed silently`() = runTest {
        // GIVEN
        whenever(repository.deleteIfStillParked(2L)).thenReturn(Result.success(DeleteOutcome.NO_LONGER_PARKED))
        val viewModel = createStartedViewModel()

        viewModel.message.test {
            // WHEN
            viewModel.deleteCart(2L)

            // THEN
            expectNoEvents()
        }
        assertThat(viewModel.deleteDialog.value).isNull()
        assertThat((viewModel.state.value as WooPosParkedCartsState.Content).rows).containsExactly(row(1L))
        verify(repository, never()).delete(any())
        verify(analyticsTracker, never()).track(WooPosAnalyticsEvent.Event.ParkedCartDeleted)
    }

    @Test
    fun `given delete in progress, when the list refreshes, then the row still shows as deleting`() = runTest {
        // GIVEN
        val deleteResult = CompletableDeferred<Result<DeleteOutcome>>()
        whenever(repository.deleteIfStillParked(2L)).doSuspendableAnswer { deleteResult.await() }
        val viewModel = createStartedViewModel()
        viewModel.deleteCart(2L)

        // WHEN
        viewModel.onUIEvent(WooPosParkedCartsUIEvent.PullToRefresh)

        // THEN
        verify(repository, times(2)).loadParkedCarts()
        assertThat(viewModel.deletingCartIds()).containsExactly(2L)
        deleteResult.complete(Result.success(DeleteOutcome.DELETED))
    }

    @Test
    fun `given delete in progress, when the same row is tapped, then it is not resumed`() = runTest {
        // GIVEN
        val deleteResult = CompletableDeferred<Result<DeleteOutcome>>()
        whenever(repository.deleteIfStillParked(2L)).doSuspendableAnswer { deleteResult.await() }
        val viewModel = createStartedViewModel()
        viewModel.deleteCart(2L)

        // WHEN
        viewModel.onUIEvent(WooPosParkedCartsUIEvent.RowClicked(2L))

        // THEN
        verify(resumeParkedCart, never()).invoke(any())
        assertThat(viewModel.dialog.value).isNull()
        deleteResult.complete(Result.success(DeleteOutcome.DELETED))
    }

    @Test
    fun `given resume in progress, when delete tapped, then no delete dialog`() = runTest {
        // GIVEN
        val resumeResult = CompletableDeferred<Result<WooPosResolvedParkedCart>>()
        whenever(resumeParkedCart(newerCart)).doSuspendableAnswer { resumeResult.await() }
        val viewModel = createStartedViewModel()
        viewModel.onUIEvent(WooPosParkedCartsUIEvent.RowClicked(2L))

        // WHEN
        viewModel.onUIEvent(WooPosParkedCartsUIEvent.DeleteClicked(1L))

        // THEN
        assertThat(viewModel.deleteDialog.value).isNull()
        resumeResult.complete(Result.success(resolved))
    }

    @Test
    fun `given a delete failed, when the row is deleted again, then delete is retried`() = runTest {
        // GIVEN
        whenever(repository.deleteIfStillParked(2L))
            .thenReturn(Result.failure(Exception("boom")))
            .thenReturn(Result.success(DeleteOutcome.DELETED))
        val viewModel = createStartedViewModel()
        viewModel.deleteCart(2L)

        // WHEN
        viewModel.deleteCart(2L)

        // THEN
        verify(repository, times(2)).deleteIfStillParked(2L)
        assertThat((viewModel.state.value as WooPosParkedCartsState.Content).rows).containsExactly(row(1L))
    }

    @Test
    fun `given thumbnails found, when loaded, then rows show their images`() = runTest {
        // GIVEN
        whenever(thumbnails(any())).thenReturn(mapOf(1L to listOf("https://a.test/p1.jpg", null)))

        // WHEN
        val viewModel = createStartedViewModel()

        // THEN
        val rows = (viewModel.state.value as WooPosParkedCartsState.Content).rows
        assertThat(rows).containsExactly(row(2L), row(1L).copy(imageUrls = listOf("https://a.test/p1.jpg", null)))
        verify(thumbnails).invoke(listOf(newerCart, olderCart))
    }

    @Test
    fun `given thumbnails still loading, when loaded, then rows show without images`() = runTest {
        // GIVEN
        val lookup = CompletableDeferred<Map<Long, List<String?>>>()
        whenever(thumbnails(any())).doSuspendableAnswer { lookup.await() }

        // WHEN
        val viewModel = createStartedViewModel()

        // THEN
        val rows = (viewModel.state.value as WooPosParkedCartsState.Content).rows
        assertThat(rows).containsExactly(row(2L), row(1L))
        lookup.complete(emptyMap())
    }

    @Test
    fun `given thumbnails loaded, when a cart is deleted, then the remaining rows keep their images`() = runTest {
        // GIVEN
        whenever(thumbnails(any())).thenReturn(mapOf(1L to listOf("https://a.test/p1.jpg")))
        whenever(repository.deleteIfStillParked(2L)).thenReturn(Result.success(DeleteOutcome.DELETED))
        val viewModel = createStartedViewModel()

        // WHEN
        viewModel.deleteCart(2L)

        // THEN
        val rows = (viewModel.state.value as WooPosParkedCartsState.Content).rows
        assertThat(rows).containsExactly(row(1L).copy(imageUrls = listOf("https://a.test/p1.jpg")))
    }

    @Test
    fun `given already started, when started again, then does not load again`() = runTest {
        // GIVEN
        val viewModel = createStartedViewModel()

        // WHEN
        viewModel.start()

        // THEN
        verify(repository, times(1)).loadParkedCarts()
    }

    private fun createStartedViewModel(cart: WooPosParkCartRequest? = emptyCart) =
        WooPosParkedCartsViewModel(
            repository = repository,
            currentCart = currentCart.apply { update(cart) },
            resumeParkedCart = resumeParkedCart,
            rowFormatter = rowFormatter,
            thumbnails = thumbnails,
            childrenToParentEventSender = childrenToParentEventSender,
            analyticsTracker = analyticsTracker,
            resourceProvider = resourceProvider,
            clock = clock,
        ).apply { start() }

    private fun WooPosParkedCartsViewModel.deleteCart(cartId: Long) {
        onUIEvent(WooPosParkedCartsUIEvent.DeleteClicked(cartId))
        onUIEvent(WooPosParkedCartsUIEvent.DeleteConfirmed)
    }

    private fun WooPosParkedCartsViewModel.deletingCartIds() =
        (state.value as WooPosParkedCartsState.Content).deletingCartIds

    private fun row(id: Long) = WooPosParkedCartsState.Row(
        id = id,
        title = "Cart $id",
        total = "$id.00",
        itemNames = null,
        countAndAge = "count and age $id",
    )

    private fun parkedCart(id: Long, parkedAt: Date) = WooPosParkedCart(
        id = id,
        name = null,
        parkedAt = parkedAt,
        total = "$id.00",
        currency = "USD",
        itemNames = listOf("Apples"),
        itemCount = 1,
        snapshot = SnapshotResult.Missing,
    )

    private fun request(isCartEmpty: Boolean, canPark: Boolean) = WooPosParkCartRequest(
        items = emptyList(),
        snapshot = WooPosParkedCartSnapshot(rows = emptyList()),
        itemCount = if (isCartEmpty) 0 else 1,
        heldOrder = null,
        isCartEmpty = isCartEmpty,
        canPark = canPark,
    )
}
