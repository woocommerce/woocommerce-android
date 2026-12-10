package com.woocommerce.android.ui.payments.refunds

import android.os.Bundle
import android.view.View
import android.widget.Toast
import androidx.appcompat.content.res.AppCompatResources
import androidx.core.widget.doOnTextChanged
import androidx.fragment.app.viewModels
import androidx.navigation.fragment.findNavController
import com.woocommerce.android.R
import com.woocommerce.android.analytics.AnalyticsTracker
import com.woocommerce.android.databinding.FragmentRefundSummaryBinding
import com.woocommerce.android.extensions.handleDialogNotice
import com.woocommerce.android.extensions.hide
import com.woocommerce.android.extensions.navigateBackWithNotice
import com.woocommerce.android.extensions.navigateSafely
import com.woocommerce.android.extensions.show
import com.woocommerce.android.extensions.takeIfNotEqualTo
import com.woocommerce.android.ui.base.BaseFragment
import com.woocommerce.android.ui.base.UIMessageResolver
import com.woocommerce.android.ui.main.AppBarStatus
import com.woocommerce.android.ui.main.MainActivity.Companion.BackPressListener
import com.woocommerce.android.ui.payments.cardreader.onboarding.CardReaderFlowParam
import com.woocommerce.android.ui.payments.refunds.IssueRefundViewModel.IssueRefundEvent.ShowRefundConfirmation
import com.woocommerce.android.ui.payments.refunds.RefundSummaryViewModel.NavigateToCardReaderScreen
import com.woocommerce.android.ui.payments.refunds.RefundSummaryViewModel.ShowRefundSentOrderUpdateFailed
import com.woocommerce.android.viewmodel.MultiLiveEvent.Event.Exit
import com.woocommerce.android.viewmodel.MultiLiveEvent.Event.ShowSnackbar
import com.woocommerce.android.viewmodel.MultiLiveEvent.Event.ShowUiStringSnackbar
import dagger.hilt.android.AndroidEntryPoint
import javax.inject.Inject
import com.woocommerce.android.ui.compose.designsystem.R as DesignSystemR

@AndroidEntryPoint
class RefundSummaryFragment : BaseFragment(R.layout.fragment_refund_summary), BackPressListener {
    companion object {
        const val REFUND_ORDER_NOTICE_KEY = "refund_order_notice"
        const val KEY_INTERAC_SUCCESS = "interac_refund_success"
    }

    @Inject lateinit var uiMessageResolver: UIMessageResolver

    private val viewModel: RefundSummaryViewModel by viewModels()

    private var _binding: FragmentRefundSummaryBinding? = null
    private val binding get() = _binding!!

    override val activityAppBarStatus: AppBarStatus
        get() = AppBarStatus.Hidden

    override fun onResume() {
        super.onResume()
        AnalyticsTracker.trackViewShown(this)
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)

        _binding = FragmentRefundSummaryBinding.bind(view)
        setupToolbar()
        initializeViews()
        setupUiStateObservers()
        handleEvents()
        handleResults()
    }

    private fun setupToolbar() {
        binding.toolbar.navigationIcon = AppCompatResources.getDrawable(
            requireActivity(),
            DesignSystemR.drawable.woo_ds_ic_regular_arrow_left_24dp
        )
        binding.toolbar.setNavigationOnClickListener {
            onRequestAllowBackPress()
        }
    }

    override fun onDestroyView() {
        super.onDestroyView()
        _binding = null
    }

    private fun setupUiStateObservers() {
        viewModel.refundSummaryStateLiveData.observe(viewLifecycleOwner) { old, new ->
            new.isFormEnabled?.takeIfNotEqualTo(old?.isFormEnabled) {
                binding.refundSummaryBtnRefund.isEnabled = new.isFormEnabled
                binding.refundSummaryReason.isEnabled = new.isFormEnabled
            }
            new.isSubmitButtonEnabled.takeIfNotEqualTo(old?.isSubmitButtonEnabled) {
                binding.refundSummaryBtnRefund.isEnabled = new.isSubmitButtonEnabled
            }
            new.refundAmountFormatted?.takeIfNotEqualTo(old?.refundAmountFormatted) {
                binding.refundSummaryRefundAmount.text = it
                binding.toolbar.title = resources.getString(
                    R.string.order_refunds_title_with_amount, it
                )
            }
            new.previouslyRefunded?.takeIfNotEqualTo(old?.previouslyRefunded) {
                binding.refundSummaryPreviouslyRefunded.text = it
            }
            new.refundMethod?.takeIfNotEqualTo(old?.refundMethod) {
                binding.refundSummaryMethod.text = it
            }
            new.isMethodDescriptionVisible?.takeIfNotEqualTo(old?.isMethodDescriptionVisible) { visible ->
                if (visible) {
                    binding.refundSummaryMethodDescription.show()
                } else {
                    binding.refundSummaryMethodDescription.hide()
                }
            }
            new.isFetchingCardData.takeIfNotEqualTo(old?.isFetchingCardData) { loading ->
                if (loading) {
                    binding.refundMethodLayout.hide()
                    binding.loadingPaymentMethodSkeletons.show()
                } else {
                    binding.refundMethodLayout.show()
                    binding.loadingPaymentMethodSkeletons.hide()
                }
            }
        }
    }

    private fun handleEvents() {
        viewModel.event.observe(
            viewLifecycleOwner
        ) { event ->
            when (event) {
                is ShowSnackbar -> uiMessageResolver.getSnack(event.message, *event.args).show()
                is ShowUiStringSnackbar -> uiMessageResolver.showSnack(event.message)
                is Exit -> {
                    navigateBackWithNotice(
                        key = REFUND_ORDER_NOTICE_KEY,
                        destinationId = R.id.issueRefundFragment,
                        popDestination = true
                    )
                }
                is ShowRefundConfirmation -> {
                    val action =
                        RefundSummaryFragmentDirections.actionRefundSummaryFragmentToRefundConfirmationDialog(
                            title = event.title,
                            message = event.message,
                            positiveButtonTitle = event.confirmButtonTitle
                        )
                    findNavController().navigateSafely(action)
                }

                is NavigateToCardReaderScreen -> {
                    val action = RefundSummaryFragmentDirections.actionRefundSummaryFragmentToCardReaderFlow(
                        cardReaderFlowParam = CardReaderFlowParam.PaymentOrRefund.Refund(
                            event.orderId,
                            event.refundAmount
                        )
                    )
                    findNavController().navigateSafely(action)
                }

                is ShowRefundSentOrderUpdateFailed -> findNavController().navigateSafely(
                    RefundSummaryFragmentDirections.actionRefundSummaryFragmentToRefundSentOrderUpdateFailedDialog()
                )

                else -> event.isHandled = false
            }
        }
    }

    private fun handleResults() {
        handleDialogNotice(
            key = RefundConfirmationDialog.REFUND_CONFIRMATION_NOTICE,
            entryId = R.id.refundSummaryFragment
        ) {
            viewModel.onRefundConfirmed(true)
        }

        handleDialogNotice(
            key = RefundSentOrderUpdateFailedDialog.REFUND_SENT_ORDER_UPDATE_FAILED_NOTICE,
            entryId = R.id.refundSummaryFragment
        ) {
            viewModel.onRefundSentOrderUpdateFailedAcknowledged()
        }

        handleDialogNotice(
            KEY_INTERAC_SUCCESS,
            entryId = R.id.refundSummaryFragment
        ) {
            viewModel.refund()
        }
    }

    private fun initializeViews() {
        binding.refundSummaryBtnRefund.setOnClickListener {
            viewModel.onRefundIssued(binding.refundSummaryReason.text.toString())
        }

        binding.refundSummaryReason.doOnTextChanged { _, _, _, _ ->
            val maxLength = binding.refundSummaryReasonLayout.counterMaxLength
            viewModel.onRefundSummaryTextChanged(maxLength, binding.refundSummaryReason.length())
        }
    }

    override fun onRequestAllowBackPress(): Boolean {
        if (viewModel.isRefundInProgress) {
            Toast.makeText(context, R.string.order_refunds_refund_in_progress, Toast.LENGTH_SHORT).show()
        } else {
            findNavController().popBackStack()
        }
        return false
    }
}
