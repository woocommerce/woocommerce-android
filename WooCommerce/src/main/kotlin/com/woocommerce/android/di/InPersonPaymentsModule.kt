package com.woocommerce.android.di

import android.app.Application
import android.content.Context
import com.woocommerce.android.AppPrefs
import com.woocommerce.android.WooException
import com.woocommerce.android.cardreader.CardReaderManager
import com.woocommerce.android.cardreader.CardReaderManagerFactory
import com.woocommerce.android.cardreader.CardReaderStore
import com.woocommerce.android.cardreader.CardReaderStore.CapturePaymentResponse
import com.woocommerce.android.cardreader.LogWrapper
import com.woocommerce.android.cardreader.config.CardReaderConfigFactory
import com.woocommerce.android.cardreader.remote.CardReaderRemoteSession
import com.woocommerce.android.cardreader.remote.CardReaderRemoteStoreLocationProvider
import com.woocommerce.android.tools.SelectedSite
import com.woocommerce.android.ui.payments.cardreader.connect.CardReaderLocationRepository
import com.woocommerce.android.ui.payments.cardreader.connect.CardReaderLocationRepository.LocationIdFetchingResult
import com.woocommerce.android.ui.payments.cardreader.onboarding.CardReaderOnboardingChecker
import com.woocommerce.android.ui.payments.cardreader.onboarding.PluginType
import com.woocommerce.android.ui.payments.cardreader.onboarding.toInPersonPaymentsPluginType
import com.woocommerce.android.util.CapturePaymentResponseMapper
import com.woocommerce.android.util.WooLog
import dagger.Module
import dagger.Provides
import dagger.Reusable
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import org.wordpress.android.fluxc.store.WCInPersonPaymentsStore
import javax.inject.Singleton

@InstallIn(SingletonComponent::class)
@Module
class InPersonPaymentsModule {
    @Provides
    fun provideInPersonPaymentsStore(
        selectedSite: SelectedSite,
        inPersonPaymentsStore: WCInPersonPaymentsStore,
        responseMapper: CapturePaymentResponseMapper,
        appPrefs: AppPrefs
    ) = object : CardReaderStore {
        override suspend fun fetchConnectionToken(): String {
            val result = inPersonPaymentsStore.fetchConnectionToken(
                appPrefs.getCardReaderPreferredPlugin(
                    selectedSite.get().id,
                    selectedSite.get().siteId,
                    selectedSite.get().selfHostedSiteId
                )!!.toInPersonPaymentsPluginType(),
                selectedSite.get()
            )
            result.error?.let { throw WooException(it) }
            return checkNotNull(result.model) { "Connection token response was empty" }.token
        }

        override suspend fun preparePaymentIntent(
            orderId: Long,
            paymentId: String
        ): CardReaderStore.PreparePaymentResponse {
            val response = inPersonPaymentsStore.preparePayment(
                selectedSite.get(),
                paymentId,
                orderId
            )
            return responseMapper.mapResponse(response)
        }

        override suspend fun capturePaymentIntent(orderId: Long, paymentId: String): CapturePaymentResponse {
            val response = inPersonPaymentsStore.capturePayment(
                appPrefs.getCardReaderPreferredPlugin(
                    selectedSite.get().id,
                    selectedSite.get().siteId,
                    selectedSite.get().selfHostedSiteId
                )!!.toInPersonPaymentsPluginType(),
                selectedSite.get(),
                paymentId,
                orderId
            )
            return responseMapper.mapResponse(response)
        }
    }

    @Provides
    fun provideLogWrapper() = object : LogWrapper {
        private val TAG = WooLog.T.CARD_READER

        override fun w(tag: String, message: String) {
            WooLog.w(TAG, "$tag: $message")
        }

        override fun d(tag: String, message: String) {
            WooLog.d(TAG, "$tag: $message")
        }

        override fun e(tag: String, message: String) {
            WooLog.e(TAG, "$tag: $message")
        }
    }

    @Provides
    @Reusable
    fun provideCardReaderConfigFactory() = CardReaderConfigFactory()

    @Provides
    @Singleton
    fun provideCardReaderRemoteSession(
        @ApplicationContext context: Context,
        cardReaderManager: CardReaderManager,
        logWrapper: LogWrapper,
        storeLocationProvider: CardReaderRemoteStoreLocationProvider,
    ): CardReaderRemoteSession =
        CardReaderRemoteSession(context, cardReaderManager, logWrapper, storeLocationProvider)

    @Provides
    fun provideCardReaderRemoteStoreLocationProvider(
        onboardingChecker: CardReaderOnboardingChecker,
        locationRepository: CardReaderLocationRepository,
    ) = CardReaderRemoteStoreLocationProvider {
        val pluginType = onboardingChecker.getOnboardingState().preferredPlugin ?: PluginType.WOOCOMMERCE_PAYMENTS
        when (val result = locationRepository.getDefaultLocationId(pluginType)) {
            is LocationIdFetchingResult.Success -> result.locationId
            is LocationIdFetchingResult.Error -> null
        }
    }
}

@InstallIn(SingletonComponent::class)
@Module
class CardReaderManagerModule {
    @Provides
    @Singleton
    fun provideCardReaderManager(
        application: Application,
        cardReaderStore: CardReaderStore,
        logWrapper: LogWrapper,
        appPrefs: AppPrefs,
    ) = CardReaderManagerFactory.createCardReaderManager(
        application = application,
        cardReaderStore = cardReaderStore,
        logWrapper = logWrapper,
        simulatedReaderUpdateFrequency = {
            CardReaderManager.SimulatorUpdateFrequency.valueOf(appPrefs.updateReaderOptionSelected)
        },
    )
}
