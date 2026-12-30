package com.woocommerce.android.ui.login.wpcom

import android.os.Parcelable
import androidx.core.util.PatternsCompat
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.asLiveData
import androidx.lifecycle.viewModelScope
import com.gravatar.AvatarQueryOptions
import com.gravatar.AvatarUrl
import com.gravatar.DefaultAvatarOption
import com.gravatar.types.Email
import com.woocommerce.android.AppPrefsWrapper
import com.woocommerce.android.R
import com.woocommerce.android.analytics.AnalyticsEvent.JETPACK_SETUP_LOGIN_FLOW
import com.woocommerce.android.analytics.AnalyticsTracker
import com.woocommerce.android.analytics.AnalyticsTrackerWrapper
import com.woocommerce.android.model.JetpackStatus
import com.woocommerce.android.ui.login.MagicLinkFlow
import com.woocommerce.android.ui.login.WPComLoginRepository
import com.woocommerce.android.viewmodel.MultiLiveEvent
import com.woocommerce.android.viewmodel.MultiLiveEvent.Event.Exit
import com.woocommerce.android.viewmodel.MultiLiveEvent.Event.ShowSnackbar
import com.woocommerce.android.viewmodel.ResourceProvider
import com.woocommerce.android.viewmodel.ScopedViewModel
import com.woocommerce.android.viewmodel.getStateFlow
import com.woocommerce.android.viewmodel.navArgs
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.parcelize.Parcelize
import org.wordpress.android.login.MagicLinkFallbackButton
import javax.inject.Inject

@HiltViewModel
class WPComLoginMagicLinkRequestViewModel @Inject constructor(
    savedStateHandle: SavedStateHandle,
    private val resourceProvider: ResourceProvider,
    private val wpComLoginRepository: WPComLoginRepository,
    private val analyticsTrackerWrapper: AnalyticsTrackerWrapper,
    private val appPrefsWrapper: AppPrefsWrapper
) : ScopedViewModel(savedStateHandle) {

    private val navArgs: WPComLoginMagicLinkRequestFragmentArgs by savedStateHandle.navArgs()

    private val _viewState = savedStateHandle.getStateFlow<ViewState>(
        scope = viewModelScope,
        initialValue = ViewState.MagicLinkRequestState(
            isJetpackInstalled = navArgs.jetpackStatus.isJetpackInstalled,
            emailOrUsername = navArgs.emailOrUsername,
            avatarUrl = avatarUrlFromEmail(navArgs.emailOrUsername),
            magicLinkFallbackButton = navArgs.fallbackButton,
            isLoadingDialogShown = false
        )
    )
    val viewState = _viewState.asLiveData()

    init {
        if (navArgs.requestAtStart) {
            requestMagicLink()
        }
    }

    fun onRequestMagicLinkClick() = requestMagicLink()

    fun onOpenEmailClientClick() {
        triggerEvent(OpenEmailClient)
    }

    fun onFallbackButtonClick() {
        when (navArgs.fallbackButton) {
            MagicLinkFallbackButton.Password -> triggerEvent(
                ShowPasswordScreen(
                    emailOrUsername = navArgs.emailOrUsername,
                    jetpackStatus = navArgs.jetpackStatus
                )
            )

            MagicLinkFallbackButton.UsernameAndPassword -> triggerEvent(ShowUsernameScreen(navArgs.jetpackStatus))
            MagicLinkFallbackButton.None -> error("No fallback button should be shown")
        }
    }

    fun onCloseClick() {
        triggerEvent(Exit)

        analyticsTrackerWrapper.track(
            JETPACK_SETUP_LOGIN_FLOW,
            mapOf(
                AnalyticsTracker.KEY_STEP to AnalyticsTracker.VALUE_JETPACK_SETUP_STEP_MAGIC_LINK,
                AnalyticsTracker.KEY_TAP to AnalyticsTracker.VALUE_DISMISS,
                AnalyticsTracker.KEY_IS_SIGN_UP to navArgs.isNewWpComAccount
            )
        )
    }

    private fun requestMagicLink() = launch {
        analyticsTrackerWrapper.track(
            JETPACK_SETUP_LOGIN_FLOW,
            mapOf(
                AnalyticsTracker.KEY_STEP to AnalyticsTracker.VALUE_JETPACK_SETUP_STEP_MAGIC_LINK,
                AnalyticsTracker.KEY_TAP to AnalyticsTracker.VALUE_SUBMIT,
                AnalyticsTracker.KEY_IS_SIGN_UP to navArgs.isNewWpComAccount
            )
        )

        _viewState.value = ViewState.MagicLinkRequestState(
            isJetpackInstalled = navArgs.jetpackStatus.isJetpackInstalled,
            emailOrUsername = navArgs.emailOrUsername,
            avatarUrl = avatarUrlFromEmail(navArgs.emailOrUsername),
            magicLinkFallbackButton = navArgs.fallbackButton,
            isLoadingDialogShown = true
        )
        wpComLoginRepository.requestMagicLink(
            emailOrUsername = navArgs.emailOrUsername,
            flow = MagicLinkFlow.JetpackConnection,
            isSignup = navArgs.isNewWpComAccount
        ).fold(
            onSuccess = {
                appPrefsWrapper.jetpackSetupMagicLinkRequestedAt = System.currentTimeMillis()
                appPrefsWrapper.jetpackSetupMagicLinkRequestedAccount = navArgs.emailOrUsername.trim()
                _viewState.value = ViewState.MagicLinkSentState(
                    isJetpackInstalled = navArgs.jetpackStatus.isJetpackInstalled,
                    email = navArgs.emailOrUsername.takeIf { it.isAnEmail() },
                    magicLinkFallbackButton = navArgs.fallbackButton,
                )
            },
            onFailure = {
                _viewState.update { (it as ViewState.MagicLinkRequestState).copy(isLoadingDialogShown = false) }
                triggerEvent(ShowSnackbar(R.string.error_generic))

                analyticsTrackerWrapper.track(
                    JETPACK_SETUP_LOGIN_FLOW,
                    mapOf(
                        AnalyticsTracker.KEY_STEP to AnalyticsTracker.VALUE_JETPACK_SETUP_STEP_MAGIC_LINK,
                        AnalyticsTracker.KEY_TAP to AnalyticsTracker.VALUE_SUBMIT,
                        AnalyticsTracker.KEY_IS_SIGN_UP to navArgs.isNewWpComAccount
                    )
                )
            }
        )
    }

    private fun avatarUrlFromEmail(email: String): String {
        val avatarSize = resourceProvider.getDimensionPixelSize(R.dimen.image_minor_100)
        return AvatarUrl(
            Email(email),
            AvatarQueryOptions {
                preferredSize = avatarSize
                defaultAvatarOption = DefaultAvatarOption.Status404
            }
        ).toString()
    }

    private fun String.isAnEmail() = PatternsCompat.EMAIL_ADDRESS.matcher(this).matches()

    sealed interface ViewState : Parcelable {
        val isJetpackInstalled: Boolean
        val magicLinkFallbackButton: MagicLinkFallbackButton

        @Parcelize
        data class MagicLinkRequestState(
            override val isJetpackInstalled: Boolean,
            val emailOrUsername: String,
            val avatarUrl: String,
            override val magicLinkFallbackButton: MagicLinkFallbackButton,
            val isLoadingDialogShown: Boolean
        ) : ViewState

        @Parcelize
        data class MagicLinkSentState(
            override val isJetpackInstalled: Boolean,
            val email: String?,
            override val magicLinkFallbackButton: MagicLinkFallbackButton
        ) : ViewState
    }

    object OpenEmailClient : MultiLiveEvent.Event()

    data class ShowPasswordScreen(
        val emailOrUsername: String,
        val jetpackStatus: JetpackStatus
    ) : MultiLiveEvent.Event()

    data class ShowUsernameScreen(val jetpackStatus: JetpackStatus) : MultiLiveEvent.Event()
}
