package com.woocommerce.android.ui.woopos.cardreader

import com.woocommerce.android.ui.payments.taptopay.TapToPayAvailabilityStatus
import kotlinx.coroutines.test.runTest
import org.assertj.core.api.Assertions.assertThat
import org.junit.Test
import org.mockito.kotlin.mock
import org.mockito.kotlin.whenever

class WooPosIsTapToPayAvailableTest {
    private val tapToPayAvailabilityStatus: TapToPayAvailabilityStatus = mock()

    private val sut = WooPosIsTapToPayAvailable(tapToPayAvailabilityStatus)

    @Test
    fun `given Available, when invoked, then returns true`() = runTest {
        whenever(tapToPayAvailabilityStatus.invoke()).thenReturn(TapToPayAvailabilityStatus.Result.Available)

        assertThat(sut()).isTrue()
    }

    @Test
    fun `given country not supported, when invoked, then returns false`() = runTest {
        whenever(tapToPayAvailabilityStatus.invoke())
            .thenReturn(TapToPayAvailabilityStatus.Result.NotAvailable.CountryNotSupported)

        assertThat(sut()).isFalse()
    }

    @Test
    fun `given NFC missing, when invoked, then returns false`() = runTest {
        whenever(tapToPayAvailabilityStatus.invoke())
            .thenReturn(TapToPayAvailabilityStatus.Result.NotAvailable.NfcNotAvailable)

        assertThat(sut()).isFalse()
    }
}
