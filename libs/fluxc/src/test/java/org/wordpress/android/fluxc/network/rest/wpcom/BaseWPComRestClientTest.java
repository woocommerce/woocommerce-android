package org.wordpress.android.fluxc.network.rest.wpcom;

import static org.hamcrest.CoreMatchers.not;
import static org.hamcrest.CoreMatchers.nullValue;
import static org.hamcrest.MatcherAssert.assertThat;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.mockito.Mockito.verifyNoInteractions;

import androidx.test.core.app.ApplicationProvider;

import com.android.volley.NetworkResponse;
import com.android.volley.RequestQueue;
import com.android.volley.VolleyError;

import org.junit.Test;
import org.junit.runner.RunWith;
import org.mockito.Mockito;
import org.robolectric.RobolectricTestRunner;
import org.wordpress.android.fluxc.Dispatcher;
import org.wordpress.android.fluxc.network.BaseRequest.BaseNetworkError;
import org.wordpress.android.fluxc.network.UserAgent;
import org.wordpress.android.fluxc.network.rest.wpcom.WPComGsonRequest.WPComGsonNetworkError;
import org.wordpress.android.fluxc.network.rest.wpcom.auth.AccessToken;
import org.wordpress.android.fluxc.utils.WPComRestClientUtils;

import java.nio.charset.StandardCharsets;
import java.util.Collections;

import okhttp3.HttpUrl;

@RunWith(RobolectricTestRunner.class)
public class BaseWPComRestClientTest {
    private static final String ME_URL = "https://public-api.wordpress.com/rest/v1.1/me/";

    @Test
    public void shouldUseUnderscoreLocaleParameterForWPComV2Requests() {
        final HttpUrl url = WPComRestClientUtils.getHttpUrlWithLocale(
                ApplicationProvider.getApplicationContext(),
                "https://public-api.wordpress.com/wpcom/v2/something"
        );
        assertNotNull(url);
        assertThat(url.queryParameter("_locale"), not(nullValue()));
    }

    @Test
    public void shouldUseUnderscoreLocaleParameterForWPComV3Requests() {
        final HttpUrl url = WPComRestClientUtils.getHttpUrlWithLocale(
                ApplicationProvider.getApplicationContext(),
                "https://public-api.wordpress.com/wpcom/v3/something"
        );
        assertNotNull(url);
        assertThat(url.queryParameter("_locale"), not(nullValue()));
    }

    @Test
    public void shouldUseLocaleParameterForV1Requests() {
        final HttpUrl url = WPComRestClientUtils.getHttpUrlWithLocale(
                ApplicationProvider.getApplicationContext(),
                "https://public-api.wordpress.com/rest/v1/"
        );
        assertNotNull(url);
        assertThat(url.queryParameter("locale"), not(nullValue()));
    }

    @Test
    public void addWithAccessTokenSendsGivenTokenAndLeavesStoredTokenAlone() throws Exception {
        AccessToken storedToken = Mockito.mock(AccessToken.class);
        BaseWPComRestClient restClient = createRestClient(storedToken, Mockito.mock(Dispatcher.class));
        WPComGsonRequest<String> request = WPComGsonRequest.buildGetRequest(ME_URL, null, String.class,
                (response, headers) -> { }, error -> { });

        restClient.addWithAccessToken(request, "magic-token");

        assertEquals("Bearer magic-token", request.getHeaders().get("Authorization"));
        assertFalse(request.shouldCache());
        verifyNoInteractions(storedToken);
    }

    @Test
    public void addWithAccessTokenReturnsInvalidTokenErrorWithoutDispatchingAuthenticateError() {
        Dispatcher dispatcher = Mockito.mock(Dispatcher.class);
        BaseWPComRestClient restClient = createRestClient(Mockito.mock(AccessToken.class), dispatcher);
        WPComGsonRequest<String> request = WPComGsonRequest.buildGetRequest(ME_URL, null, String.class,
                (response, headers) -> { }, error -> { });
        restClient.addWithAccessToken(request, "magic-token");
        byte[] body = "{\"error\":\"invalid_token\"}".getBytes(StandardCharsets.UTF_8);
        NetworkResponse networkResponse = new NetworkResponse(401, body, false, 0, Collections.emptyList());
        BaseNetworkError baseError = new BaseNetworkError(new VolleyError(networkResponse));

        WPComGsonNetworkError returnedError = (WPComGsonNetworkError) request.deliverBaseNetworkError(baseError);

        assertEquals("invalid_token", returnedError.apiError);
        Mockito.verify(dispatcher, Mockito.never()).dispatch(Mockito.any());
    }

    private BaseWPComRestClient createRestClient(AccessToken accessToken, Dispatcher dispatcher) {
        UserAgent userAgent = Mockito.mock(UserAgent.class);
        Mockito.when(userAgent.getApiUserAgent()).thenReturn("test-agent");
        return new BaseWPComRestClient(ApplicationProvider.getApplicationContext(), dispatcher,
                Mockito.mock(RequestQueue.class), accessToken, userAgent) { };
    }
}
