package com.woocommerce.android.ui.login.sitecredentials.applicationpassword

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Image
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.Divider
import androidx.compose.material.MaterialTheme
import androidx.compose.material.Scaffold
import androidx.compose.material.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.livedata.observeAsState
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.dimensionResource
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.res.vectorResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.tooling.preview.Preview
import com.woocommerce.android.R
import com.woocommerce.android.ui.compose.component.Toolbar
import com.woocommerce.android.ui.compose.component.WCColoredButton
import com.woocommerce.android.ui.compose.component.WCOutlinedButton
import com.woocommerce.android.ui.compose.component.web.WCWebView
import com.woocommerce.android.ui.compose.component.web.WCWebViewClient
import com.woocommerce.android.ui.compose.theme.LegacyWooThemeWithBackground
import org.wordpress.android.fluxc.network.UserAgent

@Composable
fun ApplicationPasswordTutorialScreen(viewModel: ApplicationPasswordTutorialViewModel) {
    BackHandler { viewModel.onNavigationButtonClicked() }

    val viewState = viewModel.viewState.observeAsState()
    val isStartingAuthorization = viewModel.isStartingAuthorization.observeAsState(false)
    val webViewClient = remember(viewModel) {
        ApplicationPasswordWebViewClient(viewModel::onWebNavigationRequested)
    }
    ApplicationPasswordTutorialScreen(
        authorizationStarted = viewState.value?.authorizationStarted ?: false,
        isStartingAuthorization = isStartingAuthorization.value,
        errorMessage = viewState.value?.errorMessage,
        webViewUrl = viewState.value?.webViewUrl.orEmpty(),
        webViewUserAgent = viewModel.userAgent,
        webViewClient = webViewClient,
        onContinueClicked = viewModel::onContinueClicked,
        onContactSupportClicked = viewModel::onContactSupportClicked,
        onPageLoaded = viewModel::onWebPageLoaded,
        onNavigationButtonClicked = viewModel::onNavigationButtonClicked
    )
}

@Composable
fun ApplicationPasswordTutorialScreen(
    modifier: Modifier = Modifier,
    authorizationStarted: Boolean,
    isStartingAuthorization: Boolean,
    webViewUrl: String,
    webViewUserAgent: UserAgent?,
    webViewClient: WCWebViewClient = remember { WCWebViewClient() },
    errorMessage: String?,
    onPageLoaded: (String) -> Unit,
    onContinueClicked: () -> Unit,
    onContactSupportClicked: () -> Unit,
    onNavigationButtonClicked: () -> Unit
) {
    val scrollState = rememberScrollState()
    Scaffold(
        topBar = {
            Toolbar(
                onNavigationButtonClick = onNavigationButtonClicked,
                navigationIcon = ImageVector.vectorResource(
                    if (authorizationStarted) R.drawable.ic_close_24dp else R.drawable.ic_back_24dp
                ),
                showDivider = !authorizationStarted && scrollState.canScrollBackward
            )
        }
    ) { paddingValues ->
        if (authorizationStarted && webViewUserAgent != null) {
            WCWebView(
                url = webViewUrl,
                userAgent = webViewUserAgent,
                onPageFinished = onPageLoaded,
                webViewClient = webViewClient,
                modifier = modifier
            )
        } else {
            TutorialContentScreen(
                modifier = modifier,
                paddingValues = paddingValues,
                isStartingAuthorization = isStartingAuthorization,
                errorMessage = errorMessage,
                onContinueClicked = onContinueClicked,
                onContactSupportClicked = onContactSupportClicked,
                scrollState = scrollState
            )
        }
    }
}

@Composable
private fun TutorialContentScreen(
    modifier: Modifier,
    paddingValues: PaddingValues,
    isStartingAuthorization: Boolean,
    errorMessage: String?,
    onContinueClicked: () -> Unit,
    onContactSupportClicked: () -> Unit,
    scrollState: ScrollState
) {
    Column(
        modifier = modifier
            .fillMaxSize()
            .padding(paddingValues)
            .background(MaterialTheme.colors.surface)
    ) {
        Column(
            modifier = modifier
                .verticalScroll(scrollState)
                .weight(6f, true)
        ) {
            Column(
                modifier = modifier.padding(dimensionResource(id = R.dimen.major_100)),
                verticalArrangement = Arrangement.spacedBy(dimensionResource(id = R.dimen.minor_100))
            ) {
                Text(
                    text = stringResource(id = R.string.login_app_password_title),
                    style = MaterialTheme.typography.h4,
                    fontWeight = FontWeight.Bold
                )
                Text(errorMessage ?: stringResource(id = R.string.login_app_password_subtitle))
            }

            Divider(modifier = modifier.padding(start = dimensionResource(id = R.dimen.major_100)))

            Column(
                modifier = modifier.padding(dimensionResource(id = R.dimen.major_100)),
                verticalArrangement = Arrangement.spacedBy(dimensionResource(id = R.dimen.minor_100))
            ) {
                Text(stringResource(id = R.string.login_app_password_instructions_title))
                Text(stringResource(id = R.string.login_app_password_instructions_step_1))
                Text(stringResource(id = R.string.login_app_password_instructions_step_2))

                Image(
                    painter = painterResource(id = R.drawable.app_password_tutorial_hint),
                    contentDescription = null,
                    contentScale = ContentScale.FillWidth,
                    modifier = modifier
                        .align(alignment = Alignment.CenterHorizontally)
                        .fillMaxSize()
                )

                Text(stringResource(id = R.string.login_app_password_instructions_step_3))
            }

            Divider(modifier = modifier.padding(start = dimensionResource(id = R.dimen.major_100)))

            Text(
                text = stringResource(id = R.string.login_app_password_instructions_footer),
                modifier = modifier.padding(dimensionResource(id = R.dimen.major_100))
            )
        }

        Column(
            modifier = modifier
                .padding(horizontal = dimensionResource(id = R.dimen.major_100))
                .padding(vertical = dimensionResource(id = R.dimen.minor_100))
                .heightIn(min = dimensionResource(id = R.dimen.major_300))
        ) {
            Divider()
            WCColoredButton(
                onClick = onContinueClicked,
                text = stringResource(id = R.string.login_app_password_continue_button),
                loading = isStartingAuthorization,
                modifier = modifier.fillMaxWidth()
            )

            WCOutlinedButton(
                onClick = onContactSupportClicked,
                text = stringResource(id = R.string.login_app_password_support_button),
                modifier = modifier.fillMaxWidth()
            )
        }
    }
}

@Preview
@Composable
fun ApplicationPasswordTutorialScreenPreview() {
    LegacyWooThemeWithBackground {
        ApplicationPasswordTutorialScreen(
            authorizationStarted = false,
            isStartingAuthorization = false,
            errorMessage = stringResource(id = R.string.login_app_password_subtitle),
            webViewUrl = "",
            webViewUserAgent = null,
            onContinueClicked = { },
            onContactSupportClicked = { },
            onPageLoaded = { },
            onNavigationButtonClicked = { }
        )
    }
}
