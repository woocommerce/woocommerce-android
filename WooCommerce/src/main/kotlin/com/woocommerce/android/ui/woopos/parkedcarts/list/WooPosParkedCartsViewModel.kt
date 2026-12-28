package com.woocommerce.android.ui.woopos.parkedcarts.list

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.woocommerce.android.R
import com.woocommerce.android.ui.woopos.home.ChildToParentEvent
import com.woocommerce.android.ui.woopos.home.WooPosChildrenToParentEventSender
import com.woocommerce.android.ui.woopos.parkedcarts.ResumeError
import com.woocommerce.android.ui.woopos.parkedcarts.ResumeParkedCartException
import com.woocommerce.android.ui.woopos.parkedcarts.WooPosCurrentCart
import com.woocommerce.android.ui.woopos.parkedcarts.WooPosParkedCart
import com.woocommerce.android.ui.woopos.parkedcarts.WooPosParkedCartThumbnails
import com.woocommerce.android.ui.woopos.parkedcarts.WooPosParkedCartsRepository
import com.woocommerce.android.ui.woopos.parkedcarts.WooPosParkedCartsRepository.DeleteOutcome
import com.woocommerce.android.ui.woopos.parkedcarts.WooPosResumeParkedCart
import com.woocommerce.android.ui.woopos.root.navigation.WooPosNavigationEvent
import com.woocommerce.android.ui.woopos.util.analytics.WooPosAnalyticsEvent
import com.woocommerce.android.ui.woopos.util.analytics.WooPosAnalyticsTracker
import com.woocommerce.android.viewmodel.ResourceProvider
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Job
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.time.Clock
import java.util.Date
import javax.inject.Inject

@HiltViewModel
@Suppress("LongParameterList")
class WooPosParkedCartsViewModel @Inject constructor(
    private val repository: WooPosParkedCartsRepository,
    private val currentCart: WooPosCurrentCart,
    private val resumeParkedCart: WooPosResumeParkedCart,
    private val rowFormatter: WooPosParkedCartRowFormatter,
    private val thumbnails: WooPosParkedCartThumbnails,
    private val childrenToParentEventSender: WooPosChildrenToParentEventSender,
    private val analyticsTracker: WooPosAnalyticsTracker,
    private val resourceProvider: ResourceProvider,
    private val clock: Clock,
) : ViewModel() {
    private var isStarted = false
    private var carts: List<WooPosParkedCart> = emptyList()
    private var deletingCartIds: Set<Long> = emptySet()
    private var thumbnailUrls: Map<Long, List<String?>> = emptyMap()
    private var thumbnailsJob: Job? = null

    private val _state = MutableStateFlow<WooPosParkedCartsState>(WooPosParkedCartsState.Loading)
    val state: StateFlow<WooPosParkedCartsState> = _state.asStateFlow()

    private val _dialog = MutableStateFlow<ResumeDialog?>(null)
    val dialog: StateFlow<ResumeDialog?> = _dialog.asStateFlow()

    private val _deleteDialog = MutableStateFlow<DeleteDialog?>(null)
    val deleteDialog: StateFlow<DeleteDialog?> = _deleteDialog.asStateFlow()

    private val _message = MutableSharedFlow<String>()
    val message: SharedFlow<String> = _message.asSharedFlow()

    // A channel keeps GoBack until the screen collects it, so a resume that ends during recreation still closes it.
    private val _navigationEvent = Channel<WooPosNavigationEvent>(Channel.BUFFERED)
    val navigationEvent: Flow<WooPosNavigationEvent> = _navigationEvent.receiveAsFlow()

    private val resumingCartId: Long?
        get() = (_state.value as? WooPosParkedCartsState.Content)?.resumingCartId

    fun start() {
        if (isStarted) return
        isStarted = true
        load()
    }

    fun onUIEvent(event: WooPosParkedCartsUIEvent) {
        when (event) {
            is WooPosParkedCartsUIEvent.RowClicked -> onRowClicked(event.cartId)
            is WooPosParkedCartsUIEvent.DeleteClicked -> onDeleteClicked(event.cartId)
            WooPosParkedCartsUIEvent.DeleteConfirmed -> onDeleteConfirmed()
            WooPosParkedCartsUIEvent.DeleteDismissed -> onDeleteDismissed()
            WooPosParkedCartsUIEvent.PullToRefresh -> load()
            WooPosParkedCartsUIEvent.RetryClicked -> {
                _state.value = WooPosParkedCartsState.Loading
                load()
            }
            WooPosParkedCartsUIEvent.ParkAndResumeClicked -> onDialogAction(parkCurrentCart = true)
            WooPosParkedCartsUIEvent.ReplaceClicked -> onDialogAction(parkCurrentCart = false)
            WooPosParkedCartsUIEvent.DialogDismissed -> _dialog.value = null
            WooPosParkedCartsUIEvent.BackClicked -> goBack()
        }
    }

    private fun load() {
        _state.update { if (it is WooPosParkedCartsState.Content) it.copy(isRefreshing = true) else it }
        viewModelScope.launch {
            repository.loadParkedCarts().fold(
                onSuccess = { loaded ->
                    carts = loaded.sortedByDescending { it.parkedAt }
                    showCarts()
                    loadThumbnails()
                },
                onFailure = {
                    val message = resourceProvider.getString(R.string.woopos_orders_loading_error_message)
                    val content = _state.value as? WooPosParkedCartsState.Content
                    if (content != null) {
                        _state.value = content.copy(isRefreshing = false)
                        _message.emit(message)
                    } else {
                        _state.value = WooPosParkedCartsState.Error(message)
                    }
                }
            )
        }
    }

    private fun showCarts() {
        if (carts.isEmpty()) {
            _state.value = WooPosParkedCartsState.Empty
            return
        }
        val now = Date.from(clock.instant())
        _state.value = WooPosParkedCartsState.Content(
            rows = carts.map { rowFormatter.format(it, now).copy(imageUrls = imageUrls(it.id)) },
            isRefreshing = false,
            resumingCartId = resumingCartId,
            deletingCartIds = deletingCartIds,
        )
    }

    private fun imageUrls(cartId: Long) =
        thumbnailUrls[cartId] ?: WooPosParkedCartsState.Row.PLACEHOLDER_ONLY

    // Images are decoration, so the rows show first and the images fill in when the catalog lookup ends.
    private fun loadThumbnails() {
        thumbnailsJob?.cancel()
        val cartsToLookUp = carts
        thumbnailsJob = viewModelScope.launch {
            thumbnailUrls = thumbnails(cartsToLookUp)
            _state.update { state ->
                if (state is WooPosParkedCartsState.Content) {
                    state.copy(rows = state.rows.map { it.copy(imageUrls = imageUrls(it.id)) })
                } else {
                    state
                }
            }
        }
    }

    private fun onRowClicked(cartId: Long) {
        // A second tap can arrive before the rows redraw as disabled.
        if (resumingCartId != null || cartId in deletingCartIds) return
        val cart = carts.firstOrNull { it.id == cartId } ?: return
        // Read when tapped, so a cart that left checkout as the list opened is already editable. Null means its
        // contents are unknown, so resuming asks before replacing it.
        val request = currentCart.request.value
        when {
            request == null -> _dialog.value = ResumeDialog.Replace(cartId)
            request.isCartEmpty -> resume(cart, parkCurrentCart = false)
            request.canPark -> _dialog.value = ResumeDialog.ParkFirst(cartId)
            else -> _dialog.value = ResumeDialog.Replace(cartId)
        }
    }

    private fun onDialogAction(parkCurrentCart: Boolean) {
        val dialog = _dialog.value ?: return
        _dialog.value = null
        val cart = carts.firstOrNull { it.id == dialog.cartId } ?: return
        resume(cart, parkCurrentCart)
    }

    private fun resume(cart: WooPosParkedCart, parkCurrentCart: Boolean) {
        if (resumingCartId != null) return
        setResumingCartId(cart.id)
        viewModelScope.launch {
            if (parkCurrentCart && !parkCurrentCart()) {
                setResumingCartId(null)
                return@launch
            }
            resumeParkedCart(cart).fold(
                onSuccess = { resolved ->
                    childrenToParentEventSender.sendToParent(ChildToParentEvent.ParkedCartResumed(resolved))
                    analyticsTracker.track(WooPosAnalyticsEvent.Event.ParkedCartResumed)
                    _navigationEvent.send(WooPosNavigationEvent.GoBack)
                },
                onFailure = { error -> onResumeFailed(error, parkedCurrentCart = parkCurrentCart) }
            )
            setResumingCartId(null)
        }
    }

    private suspend fun parkCurrentCart(): Boolean {
        val request = currentCart.request.value ?: return true
        if (repository.park(request, null).isFailure) {
            _message.emit(resourceProvider.getString(R.string.woopos_parked_carts_resume_park_current_failed))
            return false
        }
        // The home screen clears the cart once it is parked, which empties the current cart, so a later resume needs no
        // dialog.
        childrenToParentEventSender.sendToParent(ChildToParentEvent.CartParked)
        analyticsTracker.track(WooPosAnalyticsEvent.Event.CartParked)
        return true
    }

    private suspend fun onResumeFailed(error: Throwable, parkedCurrentCart: Boolean) {
        val resumeError = (error as? ResumeParkedCartException)?.error
        val message = when {
            resumeError == ResumeError.AlreadyResumed -> R.string.woopos_parked_carts_resume_already_resumed
            resumeError == ResumeError.UnsupportedSnapshot -> R.string.woopos_parked_carts_resume_unsupported
            parkedCurrentCart -> R.string.woopos_parked_carts_resume_failed_after_parking
            else -> R.string.woopos_parked_carts_resume_failed
        }
        _message.emit(resourceProvider.getString(message))
        // The list is out of date when the cart was resumed elsewhere, or when the current cart was just parked.
        if (resumeError == ResumeError.AlreadyResumed || parkedCurrentCart) load()
    }

    private fun onDeleteClicked(cartId: Long) {
        if (resumingCartId != null || cartId in deletingCartIds || _deleteDialog.value != null) return
        if (carts.none { it.id == cartId }) return
        _deleteDialog.value = DeleteDialog(cartId)
    }

    private fun onDeleteDismissed() {
        // The delete cannot be cancelled once it is sent, so the dialog stays until the store answers.
        if (_deleteDialog.value?.isDeleting == true) return
        _deleteDialog.value = null
    }

    private fun onDeleteConfirmed() {
        val dialog = _deleteDialog.value ?: return
        if (dialog.isDeleting) return
        val cartId = dialog.cartId
        _deleteDialog.value = dialog.copy(isDeleting = true)
        setDeletingCartIds(deletingCartIds + cartId)
        viewModelScope.launch {
            val result = repository.deleteIfStillParked(cartId)
            setDeletingCartIds(deletingCartIds - cartId)
            _deleteDialog.value = null
            result.fold(
                onSuccess = { outcome ->
                    // A cart resumed or paid elsewhere is already gone, so its row just goes without a message
                    carts = carts.filterNot { it.id == cartId }
                    showCarts()
                    if (outcome == DeleteOutcome.DELETED) {
                        analyticsTracker.track(WooPosAnalyticsEvent.Event.ParkedCartDeleted)
                    }
                },
                onFailure = {
                    _message.emit(resourceProvider.getString(R.string.woopos_parked_carts_delete_failed))
                }
            )
        }
    }

    private fun setDeletingCartIds(cartIds: Set<Long>) {
        deletingCartIds = cartIds
        _state.update { if (it is WooPosParkedCartsState.Content) it.copy(deletingCartIds = cartIds) else it }
    }

    private fun setResumingCartId(cartId: Long?) {
        _state.update { if (it is WooPosParkedCartsState.Content) it.copy(resumingCartId = cartId) else it }
    }

    // Leaving while resuming would cancel the resume half way, after the parked order may already be deleted.
    private fun goBack() {
        if (resumingCartId != null) return
        viewModelScope.launch { _navigationEvent.send(WooPosNavigationEvent.GoBack) }
    }
}
