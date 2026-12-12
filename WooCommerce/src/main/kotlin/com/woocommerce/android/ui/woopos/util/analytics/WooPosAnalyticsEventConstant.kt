package com.woocommerce.android.ui.woopos.util.analytics

object WooPosAnalyticsEventConstant {
    enum class LockReason(val value: String) {
        ENTRY("entry"), MANUAL("manual"), BACKGROUND("background"), INACTIVITY("inactivity"),
        AFTER_SALE("after_sale"), FAIL_CLOSED("fail_closed")
    }

    enum class PINFailureReason(val value: String) {
        INCORRECT_PIN("incorrect_pin"), RATE_LIMITED("rate_limited"), VERIFICATION_ERROR("verification_error")
    }

    enum class SecurityOpenSource(val value: String) {
        SETTINGS("settings"), RECOVERY_REMINDER("recovery_reminder")
    }

    enum class DeviceSecurityGuideSource(val value: String) {
        PIN_SETUP("pin_setup"), SECURITY("security")
    }

    const val TAP_TO_PAY_READER_MODEL = "TAP_TO_PAY_DEVICE"

    enum class CardReaderTransport(val value: String) {
        BUILT_IN("built_in"),
        BLUETOOTH("bluetooth"),
        WIFI_LAN("wifi_lan");

        override fun toString(): String = value
    }

    enum class ReaderReadySignal(val value: String) {
        INPUT_REQUESTED("input_requested"),

        // Tap to Pay on Android has no card input request, so it is marked ready when collection starts.
        COLLECTION_STARTED("collection_started");

        override fun toString(): String = value

        companion object {
            const val READER_READY_SIGNAL = "reader_ready_signal"
        }
    }

    enum class RefundFlow(val value: String) {
        LOCAL("local"),
        SERVER_COMPUTED("server_computed");

        override fun toString(): String {
            return value
        }

        companion object {
            const val REFUND_FLOW = "refund_flow"
        }
    }

    /**
     * Why a refund never reached submission after `refund_processing_started` fired. Reported on
     * `refund_processing_precondition_failed` so the started event always has a terminal event to
     * pair with.
     */
    enum class RefundPreconditionReason(val value: String) {
        ORDER_UNAVAILABLE("order_unavailable"),
        CURRENCY_SETTINGS_UNAVAILABLE("currency_settings_unavailable");

        override fun toString(): String {
            return value
        }

        companion object {
            const val REASON = "reason"
        }
    }

    enum class DeviceType(val value: String) {
        PHONE("phone"),
        TABLET("tablet");

        override fun toString(): String {
            return value
        }

        companion object {
            const val DEVICE_TYPE = "device_type"
        }
    }

    enum class EntryPoint(val value: String) {
        POS_TAB("pos_tab");

        override fun toString(): String {
            return value
        }

        companion object {
            const val ENTRY_POINT = "entry_point"
        }
    }

    enum class ItemsListProductType(val value: String) {
        SIMPLE("simple"),
        VARIATION("variation");

        override fun toString(): String {
            return value
        }

        companion object {
            const val PRODUCT_TYPE = "product_type"
        }
    }

    enum class ItemsListItemType(val value: String) {
        PRODUCT("product"),
        COUPON("coupon"),
        CUSTOM_AMOUNT("custom_amount"),
        LOADING("loading"),
        ERROR("error");

        override fun toString(): String {
            return value
        }
        companion object {
            const val ITEM_TYPE = "item_type"
        }
    }

    enum class ItemsListSource(val value: String) {
        PRODUCT("product"),
        VARIATION("variation"),
        COUPON("coupon");

        override fun toString(): String {
            return value
        }

        companion object {
            const val SOURCE = "source"
        }
    }

    enum class ReceiptPrinterSetupSource(val value: String) {
        SETTINGS("settings"),
        PRINT_RECEIPT("print_receipt");

        override fun toString(): String {
            return value
        }

        companion object {
            const val SOURCE = "source"
        }
    }

    enum class ItemsListSourceType(val value: String) {
        LIST("list"),
        SEARCH_RESULT("search"),
        SEARCH_RESULT_LOCAL("search_result_local"),
        POPULAR_PRODUCTS("pre_search"),
        BARCODE_SCANNER("scanner"),
        CUSTOM_AMOUNT_FORM("custom_amount_form");

        override fun toString(): String {
            return value
        }

        companion object {
            const val SOURCE_TYPE = "source_type"
        }
    }

    enum class ItemsHeaderType(val value: String) {
        PRODUCT("product"),
        COUPON("coupon");

        override fun toString(): String {
            return value
        }

        companion object {
            const val HEADER_TYPE = "type"
        }
    }

    enum class CartSource(val value: String) {
        CART("cart"),
        ERROR("error");

        override fun toString(): String {
            return value
        }

        companion object {
            const val CART_SOURCE = "source"
        }
    }

    enum class SyncType(val value: String) {
        FULL("full"),
        INCREMENTAL("incremental");

        override fun toString(): String {
            return value
        }

        companion object {
            const val SYNC_TYPE = "sync_type"
        }
    }

    enum class SyncErrorType(val value: String) {
        NETWORK_ERROR("network_error"),
        DATABASE_ERROR("database_error"),
        INVALID_RESPONSE("invalid_response"),
        UNEXPECTED_ERROR("unexpected_error"),
        CATALOG_GENERATION_TIMEOUT("catalog_generation_timeout"),
        CATALOG_FILE_DOWNLOAD_FAILED("catalog_file_download_failed"),
        CATALOG_FILE_BLOCKED("catalog_file_blocked");

        override fun toString(): String {
            return value
        }

        companion object {
            const val ERROR_TYPE = "error_type"
        }
    }

    enum class SyncSkipReason(val value: String) {
        POS_NOT_OPENED_30_DAYS("pos_not_opened_30_days"),
        SYNC_NOT_REQUIRED("sync_not_required"),
        LOCAL_CATALOG_DISABLED("local_catalog_disabled"),
        CHECKING_SYNC_REQUIREMENT_FAILED("checking_sync_requirement_failed"),
        SITE_NOT_SELECTED("site_not_selected");

        override fun toString(): String {
            return value
        }

        companion object {
            const val SKIP_REASON = "reason"
        }
    }
}
