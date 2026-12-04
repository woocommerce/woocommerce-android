package com.woocommerce.android.ui.prefs.notifications

import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.fragment.app.viewModels
import androidx.hilt.navigation.fragment.hiltNavGraphViewModels
import com.woocommerce.android.R
import com.woocommerce.android.analytics.AnalyticsTracker
import com.woocommerce.android.ui.base.BaseFragment
import com.woocommerce.android.ui.base.UIMessageResolver
import com.woocommerce.android.ui.compose.legacyComposeView
import com.woocommerce.android.ui.dialog.WooDialog
import com.woocommerce.android.util.WooPermissionUtils
import com.woocommerce.android.viewmodel.MultiLiveEvent
import dagger.hilt.android.AndroidEntryPoint
import javax.inject.Inject

@AndroidEntryPoint
class NewOrderNotificationSettingsFragment : BaseFragment() {
    private val viewModel: NewOrderNotificationSettingsViewModel by viewModels()
    private val sharedViewModel: NotificationSettingsSharedViewModel by hiltNavGraphViewModels(
        R.id.nav_graph_notification_settings
    )

    @Inject
    lateinit var uiMessageResolver: UIMessageResolver

    override fun getFragmentTitle() = getString(R.string.settings_notifs_new_orders)

    override fun onCreateView(inflater: LayoutInflater, container: ViewGroup?, savedInstanceState: Bundle?): View {
        return legacyComposeView {
            NewOrderNotificationSettingsScreen(
                viewModel = viewModel,
                sharedViewModel = sharedViewModel
            )
        }
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        observeEvents()
    }

    override fun onResume() {
        super.onResume()
        viewModel.refreshNotificationSettings()
        sharedViewModel.onNotificationDetailShown(NotificationSettingsSharedViewModel.NotificationType.NEW_ORDERS)
        AnalyticsTracker.trackViewShown(this)
    }

    override fun onStop() {
        super.onStop()
        WooDialog.onCleared()
        sharedViewModel.savePendingNotificationPreferences()
    }

    private fun observeEvents() {
        viewModel.event.observe(viewLifecycleOwner) { event ->
            when (event) {
                is MultiLiveEvent.Event.ShowActionStringSnackbar -> uiMessageResolver.showActionSnack(
                    event.message,
                    event.actionText,
                    event.action
                )
                is NewOrderNotificationSettingsViewModel.OpenNotificationChannelSettings ->
                    WooPermissionUtils.showNotificationChannelSettings(requireContext(), event.channelId)
                is MultiLiveEvent.Event.ShowDialog -> event.showDialog()
            }
        }
        sharedViewModel.event.observe(viewLifecycleOwner) { event ->
            when (event) {
                is MultiLiveEvent.Event.ShowActionStringSnackbar -> uiMessageResolver.showActionSnack(
                    event.message,
                    event.actionText,
                    event.action
                )
            }
        }
    }
}
