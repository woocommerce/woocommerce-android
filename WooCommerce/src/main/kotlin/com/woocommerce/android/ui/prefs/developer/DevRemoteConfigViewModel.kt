package com.woocommerce.android.ui.prefs.developer

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.google.gson.JsonPrimitive
import com.woocommerce.android.config.RemoteConfigFetchFailure
import com.woocommerce.android.config.RemoteConfigKeys
import com.woocommerce.android.config.WPComRemoteConfigRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltViewModel
class DevRemoteConfigViewModel @Inject constructor(
    private val repository: WPComRemoteConfigRepository
) : ViewModel() {
    private val _rows = MutableStateFlow(currentRows())
    val rows: StateFlow<List<DevRemoteConfigRow>> = _rows.asStateFlow()

    private val _isFetching = MutableStateFlow(false)
    val isFetching: StateFlow<Boolean> = _isFetching.asStateFlow()

    private val _fetchFailure = MutableStateFlow<RemoteConfigFetchFailure?>(null)
    val fetchFailure: StateFlow<RemoteConfigFetchFailure?> = _fetchFailure.asStateFlow()

    fun fetchNow() {
        _isFetching.value = true
        viewModelScope.launch {
            _fetchFailure.value = repository.refresh(force = true)
            _rows.value = currentRows()
            _isFetching.value = false
        }
    }

    fun saveOverride(wireName: String, value: JsonPrimitive?) {
        repository.setOverride(wireName, value)
        _rows.value = currentRows()
    }

    fun resetAll() {
        repository.removeAllOverrides()
        _rows.value = currentRows()
    }

    private fun currentRows() = RemoteConfigKeys.all.sortedBy { it.wireName }.map { key ->
        DevRemoteConfigRow(
            key = key,
            effective = repository.value(key),
            fetched = repository.fetchedConfig[key.wireName],
            override = repository.overrides[key.wireName],
        )
    }
}
