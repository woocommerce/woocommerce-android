package com.woocommerce.android.ui.woopos.home.cart

import android.os.Parcelable
import androidx.compose.runtime.Immutable
import com.woocommerce.android.ui.woopos.home.items.WooPosItemsViewModel
import com.woocommerce.android.ui.woopos.parkedcarts.WooPosHeldOrder
import com.woocommerce.android.ui.woopos.parkedcarts.WooPosParkedCartWarning
import kotlinx.parcelize.Parcelize
import java.math.BigDecimal

@Parcelize
data class WooPosCartState(
    val cartStatus: WooPosCartStatus = WooPosCartStatus.EDITABLE,
    val toolbar: Toolbar = Toolbar(),
    val body: Body = Body.Empty,
    val areItemsRemovable: Boolean = true,
    val checkoutButtonState: CheckoutButtonState = CheckoutButtonState.Enabled,
    val isCustomAmountDiscountNotAppliedNoteVisible: Boolean = false,
    val heldOrder: WooPosHeldOrder? = null,
    /** The current cart is being saved before a saved cart replaces it, so the cart can't be used yet. */
    val isSavingBeforeResume: Boolean = false,
    val parkedCartWarning: WooPosParkedCartWarning? = null,
) : Parcelable {
    /**
     * Replaces the cart's rows. The held order no longer matches the cart once a row is added, removed or edited, so
     * it is dropped. Use `copy(body = ...)` only for changes that keep the same rows, such as marking a coupon invalid.
     */
    fun withBody(body: Body): WooPosCartState = copy(body = body, heldOrder = null)

    @Parcelize
    sealed class Body : Parcelable {
        abstract val amountOfItems: Int

        @Parcelize
        data object Empty : Body(), Parcelable {
            override val amountOfItems: Int
                get() = 0
        }

        @Parcelize
        data class WithItems(val itemsInCart: List<WooPosCartItemViewState>) : Body(), Parcelable {
            override val amountOfItems: Int
                get() = itemsInCart.size
        }
    }

    @Parcelize
    data class Toolbar(
        val backIconVisible: Boolean = false,
        val itemsCount: String? = null,
        val isClearAllButtonVisible: Boolean = false,
        val isParkButtonVisible: Boolean = false,
    ) : Parcelable

    enum class CheckoutButtonState {
        Enabled,
        Disabled,
        Invisible
    }
}

fun WooPosCartState.toItemClickedDataList(): List<WooPosItemsViewModel.ItemClickedData> =
    (body as? WooPosCartState.Body.WithItems)?.itemsInCart?.mapNotNull {
        when (it) {
            is WooPosCartItemViewState.Product.Simple -> WooPosItemsViewModel.ItemClickedData.Product.Simple(it.id)
            is WooPosCartItemViewState.Product.Variation -> WooPosItemsViewModel.ItemClickedData.Product.Variation(
                productId = it.id,
                id = it.variationId
            )

            is WooPosCartItemViewState.Coupon -> WooPosItemsViewModel.ItemClickedData.Coupon(it.id, it.name)
            is WooPosCartItemViewState.CustomAmount -> WooPosItemsViewModel.ItemClickedData.CustomAmount(
                id = it.itemNumber.toLong(),
                name = it.name,
                amount = it.amount,
                isTaxable = it.isTaxable,
            )
            is WooPosCartItemViewState.Loading -> null
            is WooPosCartItemViewState.Error -> null
        }
    } ?: emptyList()

enum class WooPosCartStatus {
    EDITABLE, CHECKOUT, EMPTY,
}

@Immutable
@Parcelize
sealed class WooPosCartItemViewState(open val itemNumber: Int, open val name: String) : Parcelable {
    @Immutable
    @Parcelize
    @Suppress("LongParameterList")
    sealed class Product(
        override val itemNumber: Int,
        open val id: Long,
        override val name: String,
        open val price: String,
        open val description: String?,
        open val imageUrl: String?,
        open val productDoesNotExist: Boolean,
        open val discounted: Boolean,
    ) : WooPosCartItemViewState(itemNumber, name) {
        @Immutable
        @Parcelize
        data class Simple(
            override val itemNumber: Int,
            override val id: Long,
            override val name: String,
            override val price: String,
            override val description: String?,
            override val imageUrl: String?,
            override val productDoesNotExist: Boolean = false,
            override val discounted: Boolean = false,
        ) : Product(itemNumber, id, name, price, description, imageUrl, productDoesNotExist, discounted)

        @Immutable
        @Parcelize
        data class Variation(
            override val itemNumber: Int,
            override val id: Long,
            val variationId: Long,
            override val name: String,
            override val price: String,
            override val description: String?,
            override val imageUrl: String?,
            override val productDoesNotExist: Boolean = false,
            override val discounted: Boolean = false,
        ) : Product(itemNumber, id, name, price, description, imageUrl, productDoesNotExist, discounted)
    }

    @Immutable
    @Parcelize
    data class Coupon(
        override val itemNumber: Int,
        override val name: String,
        val summary: String,
        val id: Long,
        val validationState: CouponValidationState = CouponValidationState.Unknown,
    ) : WooPosCartItemViewState(itemNumber, name) {
        @Immutable
        @Parcelize
        sealed class CouponValidationState : Parcelable {
            @Immutable
            @Parcelize
            data class Valid(val formattedDiscount: String) : CouponValidationState()

            @Immutable
            @Parcelize
            data object Invalid : CouponValidationState()

            @Immutable
            @Parcelize
            data object Unknown : CouponValidationState()
        }
    }

    @Immutable
    @Parcelize
    data class CustomAmount(
        override val itemNumber: Int,
        override val name: String,
        val amount: BigDecimal,
        val formattedAmount: String,
        val isTaxable: Boolean,
    ) : WooPosCartItemViewState(itemNumber, name)

    @Immutable
    @Parcelize
    data class Loading(
        override val itemNumber: Int,
        override val name: String,
    ) : WooPosCartItemViewState(itemNumber, name)

    @Immutable
    @Parcelize
    data class Error(
        override val itemNumber: Int,
        override val name: String,
        val message: String,
    ) : WooPosCartItemViewState(itemNumber, name)
}
