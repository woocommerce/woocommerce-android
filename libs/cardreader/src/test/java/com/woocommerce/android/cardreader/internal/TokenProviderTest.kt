package com.woocommerce.android.cardreader.internal

import com.stripe.stripeterminal.external.callable.ConnectionTokenCallback
import com.stripe.stripeterminal.external.models.ConnectionTokenException
import com.woocommerce.android.cardreader.CardReaderStore
import org.assertj.core.api.Assertions.assertThat
import org.junit.Test
import org.mockito.kotlin.any
import org.mockito.kotlin.argumentCaptor
import org.mockito.kotlin.doReturn
import org.mockito.kotlin.doSuspendableAnswer
import org.mockito.kotlin.mock
import org.mockito.kotlin.never
import org.mockito.kotlin.verify
import java.io.IOException

class TokenProviderTest {
    private val callback: ConnectionTokenCallback = mock()

    @Test
    fun `given the store returns a token, when it is fetched, then the token is passed on`() {
        // GIVEN
        val store: CardReaderStore = mock { on { fetchConnectionToken() } doReturn "token" }

        // WHEN
        TokenProvider(store).fetchConnectionToken(callback)

        // THEN
        verify(callback).onSuccess("token")
    }

    @Test
    fun `given the store fails with a checked exception, when the token is fetched, then the failure is reported`() {
        // GIVEN
        val store: CardReaderStore = mock {
            on { fetchConnectionToken() } doSuspendableAnswer { throw IOException("store error") }
        }

        // WHEN
        TokenProvider(store).fetchConnectionToken(callback)

        // THEN
        val failure = argumentCaptor<ConnectionTokenException>()
        verify(callback).onFailure(failure.capture())
        assertThat(failure.firstValue).hasMessage("store error")
        verify(callback, never()).onSuccess(any())
    }
}
