package com.woocommerce.android.util

/**
 * Feature flags control feature availability.
 *
 * - If overridden (debug builds) → use override value
 * - If remote has a value for [remoteFlagKey] → use remote value
 * - Otherwise → fall back to [localValue]
 *
 * Remote is authoritative once known. [localValue] is the fallback whenever no remote value is available.
 *
 * Access via [FeatureFlagRepository.isEnabled].
 */
enum class FeatureFlag(
    val remoteFlagKey: String,
    val localValue: Boolean = true
) {
    WOO_POS_ALL_COUNTRIES("woo_pos_all_countries", localValue = PackageUtils.isDebugBuild()),
    WOO_POS_PHONE("woo_pos_phone", localValue = PackageUtils.isDebugBuild()),
    WOO_POS_TAP_TO_PAY("woo_pos_tap_to_pay", localValue = PackageUtils.isDebugBuild()),
    WOO_POS_SCAN_TO_PAY("woo_pos_scan_to_pay", localValue = PackageUtils.isDebugBuild()),
    WOO_POS_MARK_ORDER_AS_PAID("woo_pos_mark_order_as_complete", localValue = PackageUtils.isDebugBuild()),
    WOO_POS_LOCAL_CATALOG_M1("woo_pos_local_catalog_m1"),
    WOO_POS_TABLET_PROMO_BANNER("woo_pos_tablet_promo_banner"),
    WOO_POS_RECEIPT_PRINTING("woo_pos_receipt_printing"),
    WOO_POS_ROLES("woo_pos_roles"),
    WOO_POS_PARKED_CARTS("woo_pos_parked_carts", localValue = PackageUtils.isDebugBuild()),
    WC_SHIPPING_BANNER("wc_shipping_banner", localValue = PackageUtils.isDebugBuild()),
    BETTER_CUSTOMER_SEARCH_M2("better_customer_search_m2", localValue = PackageUtils.isDebugBuild()),
    ORDER_CREATION_AUTO_TAX_RATE("order_creation_auto_tax_rate", localValue = PackageUtils.isDebugBuild()),
    AGE_ELIGIBILITY_CHECKS("age_eligibility_checks"),
    WOO_SELF_DRIVEN_PUSH_NOTIFICATIONS_M1("woo_self_driven_push_notifications_m1"),
    LOGGED_OUT_FF_PANEL("logged_out_ff_panel", localValue = PackageUtils.isDebugBuild()),
    AI_ASSISTANT("woo_mobile_ai_assistant"),
    QR_LOGIN("woo_qr_code_login"),
    ANALYTICS_CARDS_REDESIGN("woo_analytics_cards_redesign", localValue = false),
    WOO_ORDER_SHIPPING_ZONE_METHODS("woo_order_shipping_zone_methods"),
}
