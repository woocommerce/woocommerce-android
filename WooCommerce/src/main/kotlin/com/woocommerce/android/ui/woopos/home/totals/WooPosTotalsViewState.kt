package com.woocommerce.android.ui.woopos.home.totals

import android.os.Parcelable
import com.woocommerce.android.ui.woopos.cardreader.remote.WooPosRemoteReaderPaymentFlow.UnconfirmedPayment
import kotlinx.parcelize.Parcelize

@Parcelize
sealed class WooPosTotalsViewState : Parcelable {
    val isPaymentInProgress: Boolean
        get() = when (this) {
            is Checkout ->
                tapToPayProgress != null ||
                    readerStatus is ReaderStatus.Preparing ||
                    readerStatus is ReaderStatus.CheckingOrder ||
                    readerStatus is ReaderStatus.ReadyForPayment
            is PaymentInProgress -> true
            else -> false
        }

    data object Idle : WooPosTotalsViewState()

    data object Loading : WooPosTotalsViewState()

    data class Checkout(
        val totals: Totals,
        val readerStatus: ReaderStatus,
        val isCardPaymentEnabledForCountry: Boolean = true,
        val isTapToPayAvailable: Boolean = false,
        val isScanToPayEnabled: Boolean = false,
        val isMarkOrderAsPaidEnabled: Boolean = false,
        val isAllPaymentMethodsBottomSheetVisible: Boolean = false,
        // UI-only rendering hint covering the TTP loading window. `Preparing` is the
        // pre-overlay phase (location lookup + SDK init + reader connect); `SdkActive`
        // is set once the Stripe overlay surfaces. Mirrors the VM-side `isTapToPayPayment`
        // for the duration the in-app loading affordance is visible.
        val tapToPayProgress: TapToPayProgress? = null,
    ) : WooPosTotalsViewState() {
        val paymentButtonsState: PaymentButtonsState
            get() = if (tapToPayProgress != null) PaymentButtonsState.Disabled else PaymentButtonsState.Enabled
    }

    sealed class TapToPayProgress : Parcelable {
        @Parcelize
        data object Preparing : TapToPayProgress()

        @Parcelize
        data object SdkActive : TapToPayProgress()
    }

    @Parcelize
    enum class PaymentButtonsState : Parcelable {
        Enabled,
        Disabled,
    }

    sealed class Totals : Parcelable {
        @Parcelize
        data object Hidden : Totals()

        @Parcelize
        data class Visible(
            val orderDiscountText: String?,
            val orderSubtotalText: String,
            val orderCustomAmountsText: String?,
            val orderTaxText: String,
            val orderTotalText: String,
        ) : Totals()
    }

    data class PaymentSuccess(val orderTotalText: String) : WooPosTotalsViewState()

    sealed class ReaderStatus : Parcelable {
        @Parcelize
        data class Preparing(
            val title: String,
            val subtitle: String,
        ) : ReaderStatus()

        @Parcelize
        data class CheckingOrder(
            val title: String,
            val subtitle: String,
        ) : ReaderStatus()

        @Parcelize
        data class ReadyForPayment(
            val title: String,
            val subtitle: String,
        ) : ReaderStatus()

        @Parcelize
        data class Disconnected(
            val title: String,
        ) : ReaderStatus()

        @Parcelize
        object Unavailable : ReaderStatus()
    }

    data class PaymentInProgress(
        val title: String,
        val subtitle: String,
    ) : WooPosTotalsViewState()

    data class PaymentFailed(
        val title: String,
        val subtitle: String,
        val retryPaymentButtonLabel: String,
        val isReturnToCheckoutButtonVisible: Boolean = false,
        val outcome: Outcome,
    ) : WooPosTotalsViewState() {
        @Parcelize
        sealed class Outcome : Parcelable {
            data object NotPaid : Outcome()

            data object Unconfirmed : Outcome()

            data class UnconfirmedRemote(val payment: UnconfirmedPayment) : Outcome()
        }
    }

    data class Error(val message: String) : WooPosTotalsViewState()

    data class InvalidCouponError(
        val message: String,
        val reason: String,
    ) : WooPosTotalsViewState()

    data class ProductNotFoundError(
        val message: String,
        val reason: String,
        val isRemoveProductSupported: Boolean,
    ) : WooPosTotalsViewState()
}
