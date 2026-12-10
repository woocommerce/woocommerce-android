package com.woocommerce.android.ui.prefs.developer

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.colorResource
import androidx.compose.ui.res.dimensionResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.google.gson.JsonPrimitive
import com.woocommerce.android.R
import com.woocommerce.android.config.RemoteConfigFetchFailure
import com.woocommerce.android.ui.compose.component.Toolbar
import com.woocommerce.android.ui.compose.component.WCOutlinedTextField
import com.woocommerce.android.ui.compose.component.WCSearchField
import com.woocommerce.android.ui.compose.designsystem.icons.ArrowsRotate
import com.woocommerce.android.ui.compose.designsystem.icons.Brush
import com.woocommerce.android.ui.compose.designsystem.icons.WooIcons
import com.woocommerce.android.ui.prefs.developer.DevRemoteConfigRow.Choice

@Composable
fun DevRemoteConfigScreen(
    onBackClick: () -> Unit,
    viewModel: DevRemoteConfigViewModel = hiltViewModel()
) {
    val rows by viewModel.rows.collectAsStateWithLifecycle()
    val isFetching by viewModel.isFetching.collectAsStateWithLifecycle()
    val fetchFailure by viewModel.fetchFailure.collectAsStateWithLifecycle()
    var selectedKey by rememberSaveable { mutableStateOf<String?>(null) }
    val selected = rows.firstOrNull { it.wireName == selectedKey }

    if (selected == null) {
        RemoteConfigList(
            rows = rows,
            isFetching = isFetching,
            fetchFailure = fetchFailure,
            onBackClick = onBackClick,
            onRowClick = { selectedKey = it },
            onFetchNow = viewModel::fetchNow,
            onResetAll = viewModel::resetAll
        )
    } else {
        BackHandler { selectedKey = null }
        RemoteConfigDetail(selected, onBackClick = { selectedKey = null }, onSave = { wireName, value ->
            viewModel.saveOverride(wireName, value)
            selectedKey = null
        })
    }
}

@Composable
private fun RemoteConfigList(
    rows: List<DevRemoteConfigRow>,
    isFetching: Boolean,
    fetchFailure: RemoteConfigFetchFailure?,
    onBackClick: () -> Unit,
    onRowClick: (String) -> Unit,
    onFetchNow: () -> Unit,
    onResetAll: () -> Unit
) {
    var query by rememberSaveable { mutableStateOf("") }
    Scaffold(
        topBar = {
            Toolbar(
                title = "Remote config",
                onNavigationButtonClick = onBackClick,
                actions = {
                    IconAction(
                        imageVector = WooIcons.Regular.ArrowsRotate,
                        contentDescription = "Fetch now",
                        onClick = onFetchNow,
                        enabled = !isFetching
                    )
                    IconAction(
                        imageVector = WooIcons.Regular.Brush,
                        contentDescription = "Reset All",
                        onClick = onResetAll
                    )
                }
            )
        }
    ) { paddingValues ->
        Column(modifier = Modifier.padding(paddingValues)) {
            WCSearchField(
                value = query,
                onValueChange = { query = it },
                hint = stringResource(R.string.search),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(dimensionResource(id = R.dimen.major_100))
            )
            LazyColumn {
                fetchFailure?.let { failure ->
                    item {
                        Text(
                            text = "Fetch failed: $failure",
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(16.dp)
                        )
                        HorizontalDivider()
                    }
                }
                items(rows.filter { it.wireName.contains(query.trim(), ignoreCase = true) }, key = { it.wireName }) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { onRowClick(it.wireName) }
                            .padding(16.dp)
                    ) {
                        Text(text = it.wireName, style = MaterialTheme.typography.titleMedium)
                        Text(text = it.effective.toString())
                        it.subtitles.forEach { subtitle ->
                            Text(
                                text = subtitle,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                    HorizontalDivider()
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun RemoteConfigDetail(
    row: DevRemoteConfigRow,
    onBackClick: () -> Unit,
    onSave: (String, JsonPrimitive?) -> Unit
) {
    var choice by rememberSaveable(row) { mutableStateOf(row.savedChoice) }
    var text by rememberSaveable(row) { mutableStateOf(row.savedOverrideText) }
    Scaffold(
        topBar = {
            Toolbar(
                title = row.wireName,
                onNavigationButtonClick = onBackClick,
                actions = {
                    TextAction(
                        text = "Save",
                        onClick = { onSave(row.wireName, row.overrideToSave(choice, text)) },
                        enabled = row.canSave(choice, text)
                    )
                }
            )
        }
    ) { paddingValues ->
        Column(modifier = Modifier.padding(paddingValues)) {
            SingleChoiceSegmentedButtonRow(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(16.dp)
            ) {
                Choice.entries.forEachIndexed { index, option ->
                    SegmentedButton(
                        selected = choice == option,
                        onClick = { choice = option },
                        shape = SegmentedButtonDefaults.itemShape(index = index, count = Choice.entries.size),
                        enabled = option != Choice.SERVER || row.fetched != null,
                        colors = SegmentedButtonDefaults.colors(
                            activeContainerColor = colorResource(id = R.color.color_primary),
                            activeContentColor = colorResource(id = R.color.woo_white),
                        )
                    ) { Text(option.label) }
                }
            }
            val valueModifier = Modifier
                .fillMaxWidth()
                .padding(16.dp)
            when (choice) {
                Choice.OVERRIDE -> WCOutlinedTextField(
                    value = text,
                    onValueChange = { text = it },
                    label = "Value",
                    helperText = "Default: ${row.key.defaultValue}",
                    modifier = valueModifier
                )
                Choice.SERVER -> Text(row.fetched?.let(DevRemoteConfigRow::plain) ?: "Not sent", valueModifier)
                Choice.DEFAULT -> Text(row.key.defaultValue.toString(), valueModifier)
            }
        }
    }
}
