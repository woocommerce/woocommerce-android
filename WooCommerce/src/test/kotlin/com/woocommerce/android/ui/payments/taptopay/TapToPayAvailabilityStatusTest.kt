package com.woocommerce.android.ui.payments.taptopay

import com.woocommerce.android.cardreader.config.CardReaderConfigForAustralia
import com.woocommerce.android.cardreader.config.CardReaderConfigForCanada
import com.woocommerce.android.cardreader.config.CardReaderConfigForFI
import com.woocommerce.android.cardreader.config.CardReaderConfigForIE
import com.woocommerce.android.cardreader.config.CardReaderConfigForLU
import com.woocommerce.android.cardreader.config.CardReaderConfigForNL
import com.woocommerce.android.cardreader.config.CardReaderConfigForNZ
import com.woocommerce.android.cardreader.config.CardReaderConfigForSG
import com.woocommerce.android.cardreader.config.CardReaderConfigForUSA
import com.woocommerce.android.cardreader.config.CardReaderConfigForUnsupportedCountry
import com.woocommerce.android.tools.SelectedSite
import com.woocommerce.android.ui.payments.cardreader.CardReaderCountryConfigProvider
import com.woocommerce.android.util.DeviceFeatures
import com.woocommerce.android.util.SystemVersionUtilsWrapper
import kotlinx.coroutines.test.runTest
import org.assertj.core.api.Assertions.assertThat
import org.junit.Test
import org.mockito.kotlin.mock
import org.mockito.kotlin.whenever
import org.wordpress.android.fluxc.model.SiteModel
import org.wordpress.android.fluxc.store.WooCommerceStore

class TapToPayAvailabilityStatusTest {
    private val systemVersionUtilsWrapper = mock<SystemVersionUtilsWrapper> {
        on { isAtLeastR() }.thenReturn(true)
    }
    private val cardReaderCountryConfigProvider: CardReaderCountryConfigProvider = mock {
        on { provideCountryConfigFor("US") }.thenReturn(CardReaderConfigForUSA)
        on { provideCountryConfigFor("CA") }.thenReturn(CardReaderConfigForCanada)
        on { provideCountryConfigFor("RU") }.thenReturn(CardReaderConfigForUnsupportedCountry)
    }
    private val siteModel: SiteModel = mock()
    private val selectedSite: SelectedSite = mock {
        on { getIfExists() }.thenReturn(siteModel)
    }
    private val wooStore: WooCommerceStore = mock {
        on { getStoreCountryCode(siteModel) }.thenReturn("US")
    }
    private val deviceFeatures = mock<DeviceFeatures>()
    private val tapToPayDeviceSupportChecker: TapToPayDeviceSupportChecker = mock {
        on { isSupported() }.thenReturn(true)
    }

    private val availabilityStatus = TapToPayAvailabilityStatus(
        selectedSite = selectedSite,
        deviceFeatures = deviceFeatures,
        systemVersionUtilsWrapper = systemVersionUtilsWrapper,
        cardReaderCountryConfigProvider = cardReaderCountryConfigProvider,
        wooStore = wooStore,
        tapToPayDeviceSupportChecker = tapToPayDeviceSupportChecker,
    )

    @Test
    fun `given device has no NFC, when invoking, then nfc disabled returned`() = runTest {
        whenever(deviceFeatures.isNFCAvailable()).thenReturn(false)
        whenever(deviceFeatures.isGooglePlayServicesAvailable()).thenReturn(true)
        whenever(systemVersionUtilsWrapper.isAtLeastR()).thenReturn(true)

        val result = availabilityStatus.invoke()

        assertThat(result).isEqualTo(TapToPayAvailabilityStatus.Result.NotAvailable.NfcNotAvailable)
    }

    @Test
    fun `given device has no Google Play Services, when invoking, then GPS not available`() = runTest {
        whenever(deviceFeatures.isNFCAvailable()).thenReturn(true)
        whenever(deviceFeatures.isGooglePlayServicesAvailable()).thenReturn(false)
        whenever(systemVersionUtilsWrapper.isAtLeastR()).thenReturn(true)

        val result = availabilityStatus.invoke()

        assertThat(result).isEqualTo(TapToPayAvailabilityStatus.Result.NotAvailable.GooglePlayServicesNotAvailable)
    }

    @Test
    fun `given device has os less than Android 10, when invoking, then system is not supported returned`() = runTest {
        whenever(deviceFeatures.isNFCAvailable()).thenReturn(true)
        whenever(deviceFeatures.isGooglePlayServicesAvailable()).thenReturn(true)
        whenever(systemVersionUtilsWrapper.isAtLeastR()).thenReturn(false)

        val result = availabilityStatus.invoke()

        assertThat(result).isEqualTo(TapToPayAvailabilityStatus.Result.NotAvailable.SystemVersionNotSupported)
    }

    @Test
    fun `given country other than US, when invoking, then country is not supported returned`() = runTest {
        whenever(deviceFeatures.isNFCAvailable()).thenReturn(true)
        whenever(deviceFeatures.isGooglePlayServicesAvailable()).thenReturn(true)
        whenever(systemVersionUtilsWrapper.isAtLeastR()).thenReturn(true)
        whenever(wooStore.getStoreCountryCode(siteModel)).thenReturn("RU")

        val result = availabilityStatus.invoke()

        assertThat(result).isEqualTo(TapToPayAvailabilityStatus.Result.NotAvailable.CountryNotSupported)
    }

    @Test
    fun `given device satisfies all the requirements, when invoking, then tpp available returned`() = runTest {
        whenever(deviceFeatures.isNFCAvailable()).thenReturn(true)
        whenever(deviceFeatures.isGooglePlayServicesAvailable()).thenReturn(true)
        whenever(systemVersionUtilsWrapper.isAtLeastR()).thenReturn(true)

        val result = availabilityStatus.invoke()

        assertThat(result).isEqualTo(TapToPayAvailabilityStatus.Result.Available)
    }

    @Test
    fun `given store in a new Tap to Pay country, when invoking, then tpp available returned`() = runTest {
        whenever(deviceFeatures.isNFCAvailable()).thenReturn(true)
        whenever(deviceFeatures.isGooglePlayServicesAvailable()).thenReturn(true)
        mapOf(
            "NL" to CardReaderConfigForNL,
            "IE" to CardReaderConfigForIE,
            "FI" to CardReaderConfigForFI,
            "LU" to CardReaderConfigForLU,
            "NZ" to CardReaderConfigForNZ,
            "SG" to CardReaderConfigForSG,
        ).forEach { (countryCode, config) ->
            whenever(cardReaderCountryConfigProvider.provideCountryConfigFor(countryCode)).thenReturn(config)
            whenever(wooStore.getStoreCountryCode(siteModel)).thenReturn(countryCode)

            val result = availabilityStatus.invoke()

            assertThat(result).describedAs(countryCode).isEqualTo(TapToPayAvailabilityStatus.Result.Available)
        }
    }

    @Test
    fun `given store in Australia, when invoking, then country is not supported returned`() = runTest {
        whenever(deviceFeatures.isNFCAvailable()).thenReturn(true)
        whenever(deviceFeatures.isGooglePlayServicesAvailable()).thenReturn(true)
        whenever(cardReaderCountryConfigProvider.provideCountryConfigFor("AU")).thenReturn(CardReaderConfigForAustralia)
        whenever(wooStore.getStoreCountryCode(siteModel)).thenReturn("AU")

        val result = availabilityStatus.invoke()

        assertThat(result).isEqualTo(TapToPayAvailabilityStatus.Result.NotAvailable.CountryNotSupported)
    }

    @Test
    fun `given Stripe reports device unsupported, when invoking, then device not supported returned`() = runTest {
        whenever(deviceFeatures.isNFCAvailable()).thenReturn(true)
        whenever(deviceFeatures.isGooglePlayServicesAvailable()).thenReturn(true)
        whenever(systemVersionUtilsWrapper.isAtLeastR()).thenReturn(true)
        whenever(tapToPayDeviceSupportChecker.isSupported()).thenReturn(false)

        val result = availabilityStatus.invoke()

        assertThat(result).isEqualTo(TapToPayAvailabilityStatus.Result.NotAvailable.DeviceNotSupported)
    }

    @Test
    fun `given Stripe support check unknown, when invoking, then tpp available returned`() = runTest {
        whenever(deviceFeatures.isNFCAvailable()).thenReturn(true)
        whenever(deviceFeatures.isGooglePlayServicesAvailable()).thenReturn(true)
        whenever(systemVersionUtilsWrapper.isAtLeastR()).thenReturn(true)
        whenever(tapToPayDeviceSupportChecker.isSupported()).thenReturn(null)

        val result = availabilityStatus.invoke()

        assertThat(result).isEqualTo(TapToPayAvailabilityStatus.Result.Available)
    }
}
