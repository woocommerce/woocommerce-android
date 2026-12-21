package com.woocommerce.android.ui.login

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.dimensionResource
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil.compose.AsyncImage
import com.woocommerce.android.R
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

    when (viewState) {
        is ViewState.Loading -> LoginLoadingScreen(
            message = if (viewState.isCancellable) {
                R.string.magic_link_checking_link
            } else {
                R.string.login_magic_link_token_updating
            },
            modifier = modifier,
        )

        is ViewState.ConfirmAccount -> LoginNoticeScreen(
            title = stringResource(id = R.string.magic_link_confirm_account_title),
            body = stringResource(id = R.string.magic_link_confirm_account_body),
            supportingContent = { MagicLinkAccountCard(account = viewState.account) },
            primaryButtonText = stringResource(id = R.string.magic_link_confirm_account_approve),
            onPrimaryClick = onApproveLoginClick,
            secondaryButtonText = stringResource(id = R.string.cancel),
            onSecondaryClick = onCancelClick,
            secondaryButtonStyle = LoginSecondaryButtonStyle.Text,
            modifier = modifier,
        )

        is ViewState.Retry -> LoginNoticeScreen(
            title = stringResource(
                id = if (viewState.isTokenStored) {
                    R.string.magic_link_retry_post_store_title
                } else {
                    R.string.magic_link_retry_preflight_title
                }
            ),
            titleStyle = MaterialTheme.typography.headlineSmall,
            body = stringResource(id = R.string.magic_link_fetch_account_error),
            hero = { LoginErrorIllustration() },
            heroBottomSpacing = dimensionResource(R.dimen.major_150),
            primaryButtonText = stringResource(id = R.string.retry),
            onPrimaryClick = onRetryClick,
            secondaryButtonText = stringResource(
                id = if (viewState.isTokenStored) R.string.close else R.string.cancel
            ),
            onSecondaryClick = onCancelClick,
            secondaryButtonStyle = LoginSecondaryButtonStyle.Text,
            modifier = modifier,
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
            .border(dimensionResource(R.dimen.minor_10), MaterialTheme.colorScheme.outline, MaterialTheme.shapes.medium)
            .padding(dimensionResource(R.dimen.major_100))
            .semantics(mergeDescendants = true) {},
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(dimensionResource(R.dimen.major_75)),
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
            .size(dimensionResource(R.dimen.image_minor_100))
            .clip(CircleShape),
    )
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
