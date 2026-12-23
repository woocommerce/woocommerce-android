package com.woocommerce.android.cardreader.remote

fun interface CardReaderRemoteStoreLocationProvider {
    suspend fun fetchStoreLocationId(): String?
}
