package com.woocommerce.android.ui.coupons.selector

import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.fragment.app.viewModels
import androidx.navigation.fragment.findNavController
import com.woocommerce.android.R
import com.woocommerce.android.extensions.navigateBackWithResult
import com.woocommerce.android.extensions.navigateSafely
import com.woocommerce.android.ui.base.BaseFragment
import com.woocommerce.android.ui.base.UIMessageResolver
import com.woocommerce.android.ui.compose.legacyComposeView
import com.woocommerce.android.viewmodel.MultiLiveEvent.Event.ExitWithResult
import com.woocommerce.android.viewmodel.MultiLiveEvent.Event.ShowSnackbar
import dagger.hilt.android.AndroidEntryPoint
import javax.inject.Inject

@AndroidEntryPoint
class CouponSelectorFragment : BaseFragment() {
    private val viewModel by viewModels<CouponSelectorViewModel>()

    @Inject
    lateinit var uiMessageResolver: UIMessageResolver

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View {
        return legacyComposeView {
            CouponSelectorScreen(viewModel = viewModel)
        }
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        viewModel.event.observe(viewLifecycleOwner) {
            when (it) {
                is ExitWithResult<*> -> {
                    navigateBackWithResult(KEY_COUPON_SELECTOR_RESULT, it.data)
                }

                is NavigateToCouponList -> {
                    findNavController().navigateSafely(
                        CouponSelectorFragmentDirections.actionCouponSelectorFragmentToCouponListFragment()
                    )
                }

                is ShowSnackbar -> uiMessageResolver.showSnack(it.message)
            }
        }
    }

    override fun getFragmentTitle() = getString(R.string.order_creation_select_coupon)

    companion object {
        const val KEY_COUPON_SELECTOR_RESULT = "coupon-selector-result"
    }
}
