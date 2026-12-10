package com.woocommerce.android.ui.abilities.ui

import androidx.lifecycle.SavedStateHandle
import com.woocommerce.android.R
import com.woocommerce.android.model.UiString
import com.woocommerce.android.model.UiString.UiStringRes
import com.woocommerce.android.model.UiString.UiStringText
import com.woocommerce.android.ui.abilities.domain.AbilitiesRepository
import com.woocommerce.android.ui.abilities.domain.Ability
import com.woocommerce.android.ui.abilities.domain.AbilityResult
import com.woocommerce.android.ui.abilities.domain.FormField
import com.woocommerce.android.ui.abilities.domain.OrderCard
import com.woocommerce.android.ui.abilities.domain.SaveAbilityFile
import com.woocommerce.android.ui.abilities.domain.formFields
import com.woocommerce.android.viewmodel.MultiLiveEvent.Event
import com.woocommerce.android.viewmodel.MultiLiveEvent.Event.LaunchUrlInChromeTab
import com.woocommerce.android.viewmodel.MultiLiveEvent.Event.ShowUiStringSnackbar
import com.woocommerce.android.viewmodel.ScopedViewModel
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.io.File
import javax.inject.Inject

@HiltViewModel
class AbilitiesViewModel @Inject constructor(
    savedState: SavedStateHandle,
    private val repository: AbilitiesRepository,
    private val saveAbilityFile: SaveAbilityFile,
) : ScopedViewModel(savedState) {
    private val _state = MutableStateFlow(AbilitiesUiState())
    val state: StateFlow<AbilitiesUiState> = _state.asStateFlow()

    private var orderId: Long? = null
    private var refreshJob: Job? = null
    private var pending: Pair<OrderCard.Action, Ability>? = null

    fun start(orderId: Long) {
        if (this.orderId != null || orderId <= 0) return
        this.orderId = orderId
        refresh()
    }

    fun refresh(forceRefresh: Boolean = false) {
        val orderId = orderId ?: return
        refreshJob?.cancel()
        refreshJob = launch {
            val cards = repository.getOrderCards(orderId, forceRefresh)
            _state.update { it.copy(cards = cards) }
        }
    }

    fun onLinkClicked(url: String) {
        triggerEvent(LaunchUrlInChromeTab(url))
    }

    fun onActionClicked(action: OrderCard.Action) {
        val current = _state.value
        if (current.isBusy || current.form != null || current.confirmation != null) return
        _state.update { it.copy(running = action) }
        launch {
            val ability = repository.getAbility(action.ability)
            _state.update { it.copy(running = null) }
            if (ability == null) showSnackbar(UiStringRes(R.string.error_generic)) else open(action, ability)
        }
    }

    fun onFormValueChanged(key: String, value: String) = updateForm {
        it.copy(values = it.values + (key to value), missing = it.missing - key)
    }

    fun onFormSubmitted() {
        val form = _state.value.form
        if (form == null || _state.value.isBusy) return
        val missing = form.fields.filter { it.isRequired && form.values[it.key].isNullOrBlank() }.map { it.key }.toSet()
        updateForm { it.copy(missing = missing, error = null) }
        if (missing.isEmpty()) confirmOrRun()
    }

    fun onFormDismissed() {
        if (!_state.value.isBusy) _state.update { it.copy(form = null) }
    }

    fun onConfirmed() {
        if (_state.value.confirmation == null) return
        _state.update { it.copy(confirmation = null) }
        run()
    }

    fun onConfirmationDismissed() {
        _state.update { it.copy(confirmation = null) }
    }

    private fun open(action: OrderCard.Action, ability: Ability) {
        val fields = ability.formFields(given = action.input.keys + AbilitiesRepository.INPUT_ORDER_ID)
        pending = action to ability
        when {
            fields == null -> showSnackbar(UiStringRes(R.string.abilities_action_unavailable))
            fields.isEmpty() -> confirmOrRun()
            else -> _state.update { state ->
                val defaults = fields.mapNotNull { field -> field.default?.let { field.key to it } }.toMap()
                state.copy(form = AbilityForm(title = action.label, fields = fields, values = defaults))
            }
        }
    }

    private fun confirmOrRun() {
        val (action, ability) = pending ?: return
        if (ability.isDestructive) {
            _state.update {
                it.copy(confirmation = AbilityConfirmation(action.label, action.itemTitle, ability.description))
            }
        } else {
            run()
        }
    }

    private fun run() {
        val orderId = orderId
        val pending = pending
        if (orderId == null || pending == null || _state.value.isBusy) return
        val (action, ability) = pending
        val entered = _state.value.form?.values.orEmpty().mapValues { it.value.trim() }.filterValues { it.isNotEmpty() }
        _state.update { it.copy(running = action) }
        launch {
            when (val result = repository.run(ability, orderId, entered + action.input)) {
                is AbilityResult.Success -> onSucceeded(result)
                is AbilityResult.Failure -> onFailed(result)
            }
            _state.update { it.copy(running = null) }
        }
    }

    private suspend fun onSucceeded(result: AbilityResult.Success) {
        _state.update { it.copy(form = null) }
        refresh()
        result.message?.let { showSnackbar(UiStringText(it)) }
        result.file?.takeIf { it.isPdf }?.let { file ->
            val saved = saveAbilityFile(file)
            if (saved != null) triggerEvent(OpenFile(saved)) else showSnackbar(UiStringRes(R.string.error_generic))
        }
        refreshJob?.join()
    }

    private fun onFailed(result: AbilityResult.Failure) {
        val error = result.message?.let { UiStringText(it) } ?: UiStringRes(R.string.error_generic)
        if (_state.value.form == null) showSnackbar(error) else updateForm { it.copy(error = error) }
        refresh()
    }

    private fun updateForm(update: (AbilityForm) -> AbilityForm) {
        _state.update { it.copy(form = it.form?.let(update)) }
    }

    private fun showSnackbar(message: UiString) {
        triggerEvent(ShowUiStringSnackbar(message))
    }

    data class OpenFile(val file: File) : Event()
}

/** [running] is the action that is loading or running. Nothing else can start until it ends. */
data class AbilitiesUiState(
    val cards: List<OrderCard> = emptyList(),
    val running: OrderCard.Action? = null,
    val form: AbilityForm? = null,
    val confirmation: AbilityConfirmation? = null,
) {
    val isBusy: Boolean
        get() = running != null
}

data class AbilityForm(
    val title: String,
    val fields: List<FormField>,
    val values: Map<String, String> = emptyMap(),
    val missing: Set<String> = emptySet(),
    val error: UiString? = null,
)

data class AbilityConfirmation(val title: String, val itemTitle: String?, val description: String?)
