package com.woocommerce.android.ui.orders.details.compose

object OrderDetailTestTags {
    const val TOOLBAR = "toolbar"
    const val TOOLBAR_PREVIOUS_ORDER = "menu_arrow_up"
    const val TOOLBAR_NEXT_ORDER = "menu_arrow_down"
    const val TOOLBAR_EDIT = "menu_edit_order"
    const val LOADING = "skeleton_view"
    const val EMPTY = "empty_view"
    const val NO_ORDER = "orderDetail_noOrder"
    const val ORDER_DETAIL_CONTAINER = "orderDetail_container"

    const val ORDER_STATUS_CARD = "orderDetail_orderStatus"
    const val ORDER_STATUS_SUBTITLE = "orderStatus_subtitle"
    const val ORDER_STATUS_POS_TAG = "orderStatus_posTag"
    const val ORDER_STATUS_HEADER = "orderStatus_header"
    const val ORDER_STATUS_CONTAINER = "orderStatus_container"
    const val ORDER_STATUS_TAGS = "orderStatus_orderTags"

    const val PRODUCT_LIST_CARD = "orderDetail_productList"
    const val PRODUCT_LIST_TITLE = "productList_lblProduct"
    const val PRODUCT_LIST_MENU = "productList_btnMenu"
    const val PRODUCT_LIST_MENU_CREATE_LABEL = "orderDetail_productListMenuCreateLabel"
    const val PRODUCT_LIST_CREATE_SHIPPING_LABEL = "productList_btnCreateShippingLabel"
    const val PRODUCT_LIST_MARK_ORDER_COMPLETE = "productList_btnMarkOrderComplete"
    const val PRODUCT_LIST_SHIPPING_LABELS_NOTICE = "productList_shippingLabelsNotice"
    const val PRODUCT_ITEM_NAME = "productInfo_name"
    const val PRODUCT_ITEM_TOTAL = "productInfo_total"
    const val PRODUCT_ITEM_ATTRIBUTES = "productInfo_attributes"
    const val PRODUCT_ITEM_QUANTITY_AND_PRICE = "productInfo_quantityAndPrice"
    const val PRODUCT_ITEM_SKU = "productInfo_SKU"
    const val PRODUCT_ITEM_ADDONS = "productInfo_addons"
    const val PRODUCT_GROUP_EXPAND = "expand_icon"
    const val PRODUCT_GROUP_ITEM_TOTAL = "groupedProduct_itemTotal"
    const val PRODUCT_GROUP_TOTAL = "groupedProduct_total"

    const val REFUNDS_CARD = "orderDetail_refundsInfo"
    const val REFUNDS_TITLE = "refundsInfo_lblTitle"
    const val REFUNDS_COUNT = "refundsInfo_count"

    const val PAYMENT_CARD = "orderDetail_paymentInfo"
    const val PAYMENT_TITLE = "paymentInfo_lblTitle"
    const val PAYMENT_PRODUCTS_TOTAL = "paymentInfo_productsTotal"
    const val PAYMENT_DISCOUNT_TOTAL = "paymentInfo_discountTotal"
    const val PAYMENT_GIFT_CARD_TOTAL = "paymentInfo_giftCardTotal"
    const val PAYMENT_FEES_TOTAL = "paymentInfo_Fees"
    const val PAYMENT_SHIPPING_TOTAL = "paymentInfo_shippingTotal"
    const val PAYMENT_TAXES_TOTAL = "paymentInfo_taxesTotal"
    const val PAYMENT_TOTAL = "paymentInfo_total"
    const val PAYMENT_PAID = "paymentInfo_paid"
    const val PAYMENT_MESSAGE = "paymentInfo_paymentMsg"
    const val PAYMENT_REFUND_TOTAL = "paymentInfo_refundTotal"
    const val PAYMENT_NEW_TOTAL = "paymentInfo_newTotal"
    const val PAYMENT_SEE_RECEIPT = "paymentInfo_seeReceiptButton"
    const val PAYMENT_SEE_RECEIPT_PROGRESS = "paymentInfo_seeReceiptButton_progressBar"
    const val PAYMENT_COLLECT_PAYMENT = "paymentInfo_collectCardPresentPaymentButton"
    const val PAYMENT_ISSUE_REFUND = "paymentInfo_issueRefundButton"
    const val PAYMENT_PRINTING_INSTRUCTIONS = "paymentInfo_printingInstructions"

    const val CUSTOMER_CARD = "orderDetail_customerInfo"
    const val CUSTOMER_TITLE = "customerInfo_label"
    const val CUSTOMER_NOTE_TITLE = "customerInfo_customerNoteTitle"
    const val CUSTOMER_NOTE = "customerInfo_customerNote"
    const val CUSTOMER_NOTE_ROW = "customerInfo_customerNoteRow"
    const val CUSTOMER_SHIPPING_SECTION = "customerInfo_shippingSection"
    const val CUSTOMER_SHIPPING_LABEL = "customerInfo_shippingLabel"
    const val CUSTOMER_SHIPPING_ADDRESS = "customerInfo_shippingAddr"
    const val CUSTOMER_SHIPPING_CHECKOUT_FIELDS = "customerInfo_shippingCheckoutFields"
    const val CUSTOMER_SHIPPING_METHOD = "customerInfo_shippingMethod"
    const val CUSTOMER_BILLING_PANEL = "customerInfo_morePanel"
    const val CUSTOMER_BILLING_LABEL = "customerInfo_billingLabel"
    const val CUSTOMER_BILLING_ADDRESS = "customerInfo_billingAddr"
    const val CUSTOMER_BILLING_CHECKOUT_FIELDS = "customerInfo_billingCheckoutFields"
    const val CUSTOMER_PHONE = "customerInfo_phone"
    const val CUSTOMER_PHONE_MENU = "customerInfo_callOrMessageBtn"
    const val CUSTOMER_EMAIL = "customerInfo_emailAddr"
    const val CUSTOMER_EMAIL_BUTTON = "customerInfo_emailBtn"
    const val CUSTOMER_BILLING_TOGGLE = "customerInfo_viewMore"
    const val CUSTOMER_VIEW_ORDERS = "customerInfo_viewOrdersBtn"
    const val ADDITIONAL_CHECKOUT_CARD = "orderDetail_additionalCheckoutInfo"
    const val ADDITIONAL_CHECKOUT_TITLE = "additionalCheckoutInfo_title"

    fun additionalCheckoutRow(index: Int): String = "additionalCheckoutRow_$index"

    const val WOO_SHIPPING_CARD = "orderDetail_wooShippingShipmentList"
    const val WOO_SHIPPING_TITLE = "wooShipping_title"
    const val WOO_SHIPPING_ITEMS_DIALOG = "wooShipping_itemsDialog"
    const val WOO_SHIPPING_ITEMS_DIALOG_DONE = "wooShipping_itemsDialogDone"

    fun wooShippingShipment(localId: String): String = "wooShippingShipment_$localId"

    fun wooShippingRefundMenu(localId: String): String = "wooShippingRefundMenu_$localId"

    fun wooShippingRefundedBanner(localId: String): String = "wooShippingRefundedBanner_$localId"

    fun wooShippingItemsRow(localId: String): String = "wooShippingItemsRow_$localId"

    fun wooShippingTrackingMenu(localId: String): String = "wooShippingTrackingMenu_$localId"

    fun wooShippingViewLabel(localId: String): String = "wooShippingViewLabel_$localId"

    fun wooShippingCreateLabel(localId: String): String = "wooShippingCreateLabel_$localId"

    const val LEGACY_SHIPPING_LABELS_SECTION = "orderDetail_shippingLabelList"
    const val LEGACY_UNPACKAGED_CARD = "shippingLabel_unpackagedProducts"
    const val LEGACY_UNPACKAGED_TITLE = "shippingLabel_unpackagedProductsTitle"

    fun unpackagedProductRow(itemId: Long): String = "shippingLabel_unpackagedProduct_$itemId"

    fun legacyShippingLabelCard(labelId: Long): String = "shippingLabelCard_$labelId"

    fun legacyShippingLabelTitle(labelId: Long): String = "shippingLabelTitle_$labelId"

    fun legacyShippingLabelMenu(labelId: Long): String = "shippingLabelMenu_$labelId"

    fun legacyShippingLabelItemsToggle(labelId: Long): String = "shippingLabelItemsToggle_$labelId"

    fun legacyShippingLabelProductRow(labelId: Long, itemId: Long): String = "shippingLabelProduct_${labelId}_$itemId"

    fun legacyShippingLabelPrintButton(labelId: Long): String = "shippingLabelPrint_$labelId"

    fun legacyShippingLabelTrackingMenu(labelId: Long): String = "shippingLabelTrackingMenu_$labelId"

    fun legacyShippingLabelDetailsToggle(labelId: Long): String = "shippingLabelDetailsToggle_$labelId"

    fun legacyShippingLabelDetailsPanel(labelId: Long): String = "shippingLabelDetailsPanel_$labelId"

    const val SHIPMENT_TRACKING_CARD = "orderDetail_shipmentList"
    const val SHIPMENT_TRACKING_TITLE = "shipmentTrack_label"
    const val SHIPMENT_TRACKING_ADD = "shipmentTrack_btnAddTracking"

    fun shipmentTrackingRow(remoteTrackingId: String): String = "shipmentTrackingRow_$remoteTrackingId"

    fun shipmentTrackingMenu(remoteTrackingId: String): String = "shipmentTrackingMenu_$remoteTrackingId"

    const val CUSTOM_AMOUNTS_CARD = "orderDetail_customAmount"
    const val CUSTOM_AMOUNTS_TITLE = "customAmounts_title"

    fun customAmountRow(id: Long): String = "customAmountRow_$id"

    const val SHIPPING_LINES_CARD = "orderDetail_shippingLines"
    const val SHIPPING_LINES_TITLE = "shippingLines_title"

    fun shippingLineRow(id: Long): String = "shippingLineRow_$id"

    const val SUBSCRIPTIONS_CARD = "orderDetail_subscriptionList"
    const val SUBSCRIPTIONS_TITLE = "subscriptionList_title"

    fun subscriptionRow(id: Long): String = "subscriptionRow_$id"

    const val GIFT_CARDS_CARD = "orderDetail_giftCardList"
    const val GIFT_CARDS_TITLE = "giftCardList_title"

    fun giftCardRow(code: String): String = "giftCardRow_$code"

    const val ATTRIBUTION_CARD = "orderDetail_orderAttributionInfo"
    const val ATTRIBUTION_TITLE = "attribution_title"
    const val ATTRIBUTION_ORIGIN = "attribution_origin"
    const val ATTRIBUTION_SOURCE_TYPE = "attribution_sourceType"
    const val ATTRIBUTION_CAMPAIGN = "attribution_campaign"
    const val ATTRIBUTION_SOURCE = "attribution_source"
    const val ATTRIBUTION_MEDIUM = "attribution_medium"
    const val ATTRIBUTION_DEVICE_TYPE = "attribution_deviceType"
    const val ATTRIBUTION_PAGE_VIEWS = "attribution_pageViews"
    const val ATTRIBUTION_TOGGLE = "attribution_toggleDetails"

    const val ORDER_NOTES_CARD = "orderDetail_noteList"
    const val ORDER_NOTES_TITLE = "notesList_lblNotes"
    const val ORDER_NOTES_ADD = "noteList_addNoteContainer"
    const val ORDER_NOTES_LIST = "notesList_notes"

    fun orderNoteRow(id: Long): String = "orderNoteRow_$id"

    const val CUSTOM_FIELDS_CARD = "customFieldsCard"
    const val CUSTOM_FIELDS_BUTTON = "customFieldsButton"
    const val AI_THANK_YOU_CARD = "orderDetailsAICard"
    const val AI_THANK_YOU_BUTTON = "orderDetailAIThankYouNote"
    const val TRASH_CARD = "orderDetail_trashCard"
    const val TRASH_BUTTON = "orderDetail_trash"

    fun productRow(itemId: Long): String = "productRow_$itemId"

    fun productClickable(itemId: Long): String = "orderDetail_productClickable_$itemId"

    fun productGroupChildren(itemId: Long): String = "productGroupChildren_$itemId"

    fun productChildRow(itemId: Long): String = "productChildRow_$itemId"

    fun refundRow(refundId: Long): String = "refundRow_$refundId"

    fun refundedShippingRow(index: Int): String = "refundedShippingRow_$index"
}
