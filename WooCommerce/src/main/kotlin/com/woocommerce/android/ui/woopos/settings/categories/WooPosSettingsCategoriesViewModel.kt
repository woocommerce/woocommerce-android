package com.woocommerce.android.ui.woopos.settings.categories

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.woocommerce.android.ui.woopos.home.items.products.WooPosProductsDataSource
import com.woocommerce.android.ui.woopos.roles.lock.WooPosAccessSession
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltViewModel
class WooPosSettingsCategoriesViewModel @Inject constructor(
    productsDataSource: WooPosProductsDataSource,
    accessSession: WooPosAccessSession,
) : ViewModel() {
    private val _state = MutableStateFlow(WooPosSettingsCategoriesState(emptyList()))
    val state: StateFlow<WooPosSettingsCategoriesState> = _state.asStateFlow()

    init {
        val categories = WooPosSettingsCategory.entries.filter {
            when (it) {
                WooPosSettingsCategory.LOCAL_CATALOG ->
                    productsDataSource.getCurrentSyncStrategy() != WooPosProductsDataSource.SyncStrategy.REMOTE
                else -> true
            }
        }
        viewModelScope.launch {
            accessSession.approvalScopeChanges.collect {
                _state.value = WooPosSettingsCategoriesState(
                    categories.filter { it != WooPosSettingsCategory.SECURITY || accessSession.canSetUpPINs() }
                )
            }
        }
    }
}
