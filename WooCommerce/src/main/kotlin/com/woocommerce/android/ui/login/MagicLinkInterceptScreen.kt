package com.woocommerce.android.ui.login

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Image
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.res.vectorResource
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil.compose.AsyncImage
import com.woocommerce.android.R
import com.woocommerce.android.ui.compose.component.ProgressIndicator
import com.woocommerce.android.ui.compose.component.Toolbar
import com.woocommerce.android.ui.compose.component.WCColoredButton
import com.woocommerce.android.ui.compose.component.WCOutlinedButton
import com.woocommerce.android.ui.compose.preview.LightDarkThemePreviews
import com.woocommerce.android.ui.compose.theme.LegacyWooThemeWithBackground
import com.woocommerce.android.ui.login.MagicLinkInterceptViewModel.ViewState

@Composable
fun MagicLinkInterceptScreen(
    viewModel: MagicLinkInterceptViewModel,
    modifier: Modifier = Modifier,
) {
    val viewState by viewModel.viewState.collectAsStateWithLifecycle()
    MagicLinkInterceptScreen(
        viewState = viewState,
        onApproveLoginClick = viewModel::onApproveLoginClick,
        onRetryClick = viewModel::onRetryClick,
        onCancelClick = viewModel::onCancelClick,
        modifier = modifier,
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MagicLinkInterceptScreen(
    viewState: ViewState,
    onApproveLoginClick: () -> Unit,
    onRetryClick: () -> Unit,
    onCancelClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    BackHandler {
        if (viewState != ViewState.Loading(isCancellable = false)) onCancelClick()
    }

    Scaffold(
        modifier = modifier,
        containerColor = MaterialTheme.colorScheme.surface,
        topBar = {
            if (viewState is ViewState.Retry && !viewState.isTokenStored) {
                Toolbar(
                    onNavigationButtonClick = onCancelClick,
                    navigationIcon = ImageVector.vectorResource(R.drawable.ic_close_24dp),
                    navigationIconContentDescription = stringResource(R.string.close),
                    windowInsets = TopAppBarDefaults.windowInsets,
                )
            }
        },
    ) { innerPadding ->
        Column(modifier = Modifier.padding(innerPadding).fillMaxSize()) {
            when (viewState) {
                is ViewState.Loading -> ProgressIndicator(
                    message = stringResource(
                        if (viewState.isCancellable) {
                            R.string.magic_link_checking_link
                        } else {
                            R.string.login_magic_link_token_updating
                        }
                    ),
                )

                is ViewState.ConfirmAccount -> MagicLinkConfirmAccount(
                    account = viewState.account,
                    onApproveLoginClick = onApproveLoginClick,
                    onCancelClick = onCancelClick,
                )

                is ViewState.Retry -> MagicLinkRetry(
                    isTokenStored = viewState.isTokenStored,
                    onRetryClick = onRetryClick,
                    onCancelClick = onCancelClick,
                )
            }
        }
    }
}

@Composable
private fun MagicLinkConfirmAccount(
    account: MagicLinkAccountInfo,
    onApproveLoginClick: () -> Unit,
    onCancelClick: () -> Unit,
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 16.dp, vertical = 16.dp),
    ) {
        Column(
            modifier = Modifier
                .weight(1f)
                .verticalScroll(rememberScrollState()),
        ) {
            Text(
                text = stringResource(R.string.magic_link_confirm_account_title),
                style = MaterialTheme.typography.headlineSmall,
                color = MaterialTheme.colorScheme.onSurface,
            )
            Spacer(modifier = Modifier.height(8.dp))
            Text(
                text = stringResource(R.string.magic_link_confirm_account_body),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(modifier = Modifier.height(24.dp))
            MagicLinkAccountCard(account = account)
        }
        Spacer(modifier = Modifier.height(16.dp))
        WCColoredButton(
            onClick = onApproveLoginClick,
            modifier = Modifier.fillMaxWidth(),
        ) {
            Text(text = stringResource(R.string.magic_link_confirm_account_approve))
        }
        Spacer(modifier = Modifier.height(8.dp))
        WCOutlinedButton(
            onClick = onCancelClick,
            text = stringResource(R.string.cancel),
            modifier = Modifier.fillMaxWidth(),
        )
    }
}

@Composable
private fun MagicLinkAccountCard(
    account: MagicLinkAccountInfo,
    modifier: Modifier = Modifier,
) {
    val primaryIdentifier = account.email.ifBlank { "@${account.userName}" }
    val showDisplayName = account.displayName.isNotBlank() &&
        !account.displayName.equals(account.email, ignoreCase = true) &&
        !account.displayName.equals(account.userName, ignoreCase = true)
    val showUsername = account.email.isNotBlank() &&
        account.userName.isNotBlank() &&
        !account.userName.equals(account.email, ignoreCase = true)
    Row(
        modifier = modifier
            .fillMaxWidth()
            .border(1.dp, MaterialTheme.colorScheme.outline, MaterialTheme.shapes.medium)
            .padding(16.dp)
            .semantics(mergeDescendants = true) {},
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        MagicLinkAccountAvatar(avatarUrl = account.avatarUrl)
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = primaryIdentifier.isolateLtr(),
                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                color = MaterialTheme.colorScheme.onSurface,
            )
            if (showDisplayName) {
                Text(
                    text = account.displayName,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            if (showUsername) {
                Text(
                    text = "@${account.userName}".isolateLtr(),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

@Composable
private fun MagicLinkAccountAvatar(
    avatarUrl: String,
    modifier: Modifier = Modifier,
) {
    AsyncImage(
        model = avatarUrl.ifBlank { null },
        contentDescription = null,
        placeholder = painterResource(R.drawable.img_gravatar_placeholder),
        error = painterResource(R.drawable.img_gravatar_placeholder),
        fallback = painterResource(R.drawable.img_gravatar_placeholder),
        contentScale = ContentScale.Crop,
        modifier = modifier
            .size(40.dp)
            .clip(CircleShape),
    )
}

// Keeps emails and handles left-to-right inside RTL layouts, so "@janedoe" never renders as "janedoe@".
private fun String.isolateLtr() = "\u2066$this\u2069"

@Composable
private fun MagicLinkRetry(
    isTokenStored: Boolean,
    onRetryClick: () -> Unit,
    onCancelClick: () -> Unit,
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Image(
            painter = painterResource(R.drawable.img_woo_generic_error),
            contentDescription = null,
        )
        Spacer(modifier = Modifier.height(16.dp))
        Text(
            text = stringResource(
                if (isTokenStored) {
                    R.string.magic_link_retry_post_store_title
                } else {
                    R.string.magic_link_retry_preflight_title
                }
            ),
            style = MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.onSurface,
            textAlign = TextAlign.Center,
        )
        Spacer(modifier = Modifier.height(8.dp))
        Text(
            text = stringResource(R.string.magic_link_fetch_account_error),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
        )
        Spacer(modifier = Modifier.height(24.dp))
        WCColoredButton(
            onClick = onRetryClick,
            modifier = Modifier.fillMaxWidth(),
        ) {
            Text(text = stringResource(R.string.retry))
        }
        if (!isTokenStored) {
            Spacer(modifier = Modifier.height(8.dp))
            WCOutlinedButton(
                onClick = onCancelClick,
                text = stringResource(R.string.cancel),
                modifier = Modifier.fillMaxWidth(),
            )
        }
    }
}

@LightDarkThemePreviews
@Composable
private fun MagicLinkInterceptConfirmAccountPreview() {
    LegacyWooThemeWithBackground {
        MagicLinkInterceptScreen(
            viewState = ViewState.ConfirmAccount(
                account = MagicLinkAccountInfo(
                    displayName = "Jane Doe",
                    userName = "janedoe",
                    email = "jane@example.com",
                    avatarUrl = "https://example.com/avatar.png",
                )
            ),
            onApproveLoginClick = {},
            onRetryClick = {},
            onCancelClick = {},
        )
    }
}

@LightDarkThemePreviews
@Composable
private fun MagicLinkInterceptPreflightRetryPreview() {
    LegacyWooThemeWithBackground {
        MagicLinkInterceptScreen(
            viewState = ViewState.Retry(isTokenStored = false),
            onApproveLoginClick = {},
            onRetryClick = {},
            onCancelClick = {},
        )
    }
}

@LightDarkThemePreviews
@Composable
private fun MagicLinkInterceptPostStoreRetryPreview() {
    LegacyWooThemeWithBackground {
        MagicLinkInterceptScreen(
            viewState = ViewState.Retry(isTokenStored = true),
            onApproveLoginClick = {},
            onRetryClick = {},
            onCancelClick = {},
        )
    }
}
