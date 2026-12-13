package com.woocommerce.android.ui.woopos.settings.details.security.apppinning

/** The steps of the App Pinning guide, in the order it shows them. */
enum class WooPosAppPinningGuideSlide {
    SEARCH_SETTINGS,
    TURN_ON,
    PIN_APP;

    val previous: WooPosAppPinningGuideSlide? get() = entries.getOrNull(ordinal - 1)
    val next: WooPosAppPinningGuideSlide? get() = entries.getOrNull(ordinal + 1)
}
