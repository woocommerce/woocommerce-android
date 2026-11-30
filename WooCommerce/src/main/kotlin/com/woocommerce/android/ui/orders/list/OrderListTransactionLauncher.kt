package com.woocommerce.android.ui.orders.list

import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.LifecycleOwner
import com.woocommerce.android.analytics.AnalyticsEvent.ORDER_LIST_WAITING_TIME_LOADED
import com.woocommerce.android.analytics.WaitingTimeTracker
import com.woocommerce.android.ui.orders.list.OrderListTransactionLauncher.Conditions.FIRST_LIST_FETCHED
import com.woocommerce.android.util.CoroutineDispatchers
import dagger.hilt.android.scopes.ViewModelScoped
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch
import javax.inject.Inject

@ViewModelScoped
class OrderListTransactionLauncher @Inject constructor(
    dispatchers: CoroutineDispatchers,
) : LifecycleEventObserver {
    private val conditionsToSatisfy = MutableStateFlow(Conditions.values().toList())
    private val validatorScope = CoroutineScope(dispatchers.main + Job())
    private val waitingTimeTracker = WaitingTimeTracker(ORDER_LIST_WAITING_TIME_LOADED)

    init {
        validatorScope.launch {
            conditionsToSatisfy.collect { toSatisfy ->
                if (toSatisfy.isEmpty()) {
                    waitingTimeTracker.end()
                }
            }
        }
    }

    private enum class Conditions {
        FIRST_LIST_FETCHED,
    }

    fun onListFetched() = satisfyCondition(FIRST_LIST_FETCHED)

    fun clear() {
        validatorScope.cancel()
    }

    private fun satisfyCondition(condition: Conditions) {
        conditionsToSatisfy.value = (conditionsToSatisfy.value - condition)
    }

    override fun onStateChanged(source: LifecycleOwner, event: Lifecycle.Event) {
        when (event) {
            Lifecycle.Event.ON_CREATE -> {
                waitingTimeTracker.start()
            }
            Lifecycle.Event.ON_STOP -> {
                waitingTimeTracker.abort()
            }
            else -> {
                // no-op
            }
        }
    }
}
