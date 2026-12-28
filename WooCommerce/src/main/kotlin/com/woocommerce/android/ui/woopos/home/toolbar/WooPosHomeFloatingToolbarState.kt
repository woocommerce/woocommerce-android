package com.woocommerce.android.ui.woopos.home.toolbar

import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import com.woocommerce.android.R
import com.woocommerce.android.ui.woopos.roles.WooPosLocalRole

data class WooPosHomeFloatingToolbarState(
    val cardReaderStatus: WooPosCardReaderStatus,
    val menu: Menu,
    val isMenuEnabled: Boolean = true,
) {
    sealed class WooPosCardReaderStatus(@StringRes val title: Int) {
        data object NotConnected : WooPosCardReaderStatus(title = R.string.woopos_reader_disconnected)
        data class Connected(
            val batteryState: BatteryState = BatteryState.NOMINAL
        ) : WooPosCardReaderStatus(title = R.string.woopos_reader_connected)
        data object Reconnecting : WooPosCardReaderStatus(title = R.string.woopos_reader_reconnecting)
    }

    enum class BatteryState {
        NOMINAL,
        LOW,
        CRITICAL
    }

    sealed class Menu {
        data object Hidden : Menu()
        data class Visible(
            val kind: Kind,
            val items: List<MenuItem>,
            val activeRole: WooPosLocalRole?,
        ) : Menu()

        enum class Kind { TABLET, PHONE }

        sealed class MenuItem(
            @StringRes val title: Int,
            @DrawableRes val icon: Int,
        ) {
            open val enabled: Boolean = true

            data object CreateCoupon : MenuItem(
                R.string.woopos_coupons_empty_list_create_coupon_label,
                R.drawable.ic_add,
            )
            data object Orders : MenuItem(R.string.woopos_orders_title, R.drawable.ic_description_filled_24dp)

            // The count is null until the parked carts are first loaded.
            data class ParkedCarts(val count: Int?) : MenuItem(
                R.string.woopos_parked_carts_list_title,
                R.drawable.ic_shopping_cart,
            )
            data object Settings : MenuItem(R.string.woopos_settings_title, R.drawable.ic_settings_filled_24dp)
            data class Lock(override val enabled: Boolean) : MenuItem(R.string.woopos_lock_pos, R.drawable.ic_lock)
            data object Exit : MenuItem(R.string.woopos_exit_confirmation_title, R.drawable.ic_exit_to_app_24dp)
        }
    }
}
