package com.woocommerce.android.ui.orders.details.compose

object OrderDetailTestTags {
    const val TOOLBAR = "toolbar"
    const val TOOLBAR_PREVIOUS_ORDER = "menu_arrow_up"
    const val TOOLBAR_NEXT_ORDER = "menu_arrow_down"
    const val TOOLBAR_EDIT = "menu_edit_order"
    const val LOADING = "skeleton_view"
    const val EMPTY = "empty_view"
    const val NO_ORDER = "orderDetail_noOrder"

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

    fun productRow(itemId: Long): String = "productRow_$itemId"

    fun productClickable(itemId: Long): String = "orderDetail_productClickable_$itemId"

    fun productGroupChildren(itemId: Long): String = "productGroupChildren_$itemId"

    fun productChildRow(itemId: Long): String = "productChildRow_$itemId"

    fun refundRow(refundId: Long): String = "refundRow_$refundId"

    fun refundedShippingRow(index: Int): String = "refundedShippingRow_$index"
}
