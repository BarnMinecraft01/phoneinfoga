package com.phoneinfoga.android.ui.scan

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.phoneinfoga.android.R
import com.phoneinfoga.android.ui.components.NumberCard
import com.phoneinfoga.android.ui.components.ScannerCard
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ScanScreen(
    viewModel: ScanViewModel,
    onOpenSettings: () -> Unit,
    onOpenLink: (String) -> Unit,
    onCopy: (String) -> Unit,
    onShare: (String) -> Unit,
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()
    val focusManager = LocalFocusManager.current
    val copiedMessage = stringResource(R.string.copied)

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.app_name)) },
                actions = {
                    val json = state.report?.let { viewModel.reportAsJson() }
                    if (json != null) {
                        IconButton(onClick = {
                            onCopy(json)
                            scope.launch { snackbarHostState.showSnackbar(copiedMessage) }
                        }) {
                            Icon(Icons.Filled.ContentCopy, stringResource(R.string.action_copy))
                        }
                        IconButton(onClick = { onShare(json) }) {
                            Icon(Icons.Filled.Share, stringResource(R.string.action_share))
                        }
                    }
                    IconButton(onClick = onOpenSettings) {
                        Icon(Icons.Filled.Settings, stringResource(R.string.settings_title))
                    }
                },
            )
        },
        snackbarHost = { SnackbarHost(snackbarHostState) },
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding),
        ) {
            SearchBar(
                state = state,
                onInputChanged = viewModel::onInputChanged,
                onScan = {
                    focusManager.clearFocus()
                    viewModel.scan()
                },
                onCancel = viewModel::cancelScan,
                onClear = viewModel::clear,
            )

            ResultsList(
                state = state,
                onOpenLink = onOpenLink,
                modifier = Modifier.fillMaxSize(),
            )
        }
    }
}

@Composable
private fun SearchBar(
    state: ScanUiState,
    onInputChanged: (String) -> Unit,
    onScan: () -> Unit,
    onCancel: () -> Unit,
    onClear: () -> Unit,
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        OutlinedTextField(
            value = state.input,
            onValueChange = onInputChanged,
            modifier = Modifier.fillMaxWidth(),
            label = { Text(stringResource(R.string.number_label)) },
            placeholder = { Text(stringResource(R.string.number_hint)) },
            supportingText = {
                Text(
                    if (state.inputInvalid) {
                        stringResource(R.string.number_invalid)
                    } else {
                        stringResource(R.string.number_helper)
                    },
                )
            },
            isError = state.inputInvalid,
            singleLine = true,
            trailingIcon = {
                if (state.input.isNotEmpty()) {
                    IconButton(onClick = onClear) {
                        Icon(Icons.Filled.Clear, stringResource(R.string.action_clear))
                    }
                }
            },
            keyboardOptions = KeyboardOptions(
                keyboardType = KeyboardType.Phone,
                imeAction = ImeAction.Search,
            ),
            keyboardActions = KeyboardActions(onSearch = { if (state.canScan) onScan() }),
        )

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Button(
                onClick = onScan,
                enabled = state.canScan,
                modifier = Modifier.weight(1f),
            ) {
                if (state.isScanning) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(18.dp),
                        strokeWidth = 2.dp,
                        color = MaterialTheme.colorScheme.onPrimary,
                    )
                } else {
                    Icon(Icons.Filled.Search, contentDescription = null)
                }
                Text(
                    text = stringResource(R.string.action_scan),
                    modifier = Modifier.padding(start = 8.dp),
                )
            }

            if (state.isScanning) {
                OutlinedButton(onClick = onCancel) {
                    Text(stringResource(R.string.action_cancel))
                }
            }
        }
    }
}

@Composable
private fun ResultsList(
    state: ScanUiState,
    onOpenLink: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    if (!state.hasOutput) {
        Column(
            modifier = modifier,
            verticalArrangement = Arrangement.Center,
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Text(
                text = stringResource(R.string.empty_results),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        return
    }

    LazyColumn(
        modifier = modifier,
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        state.fatalError?.let { error ->
            item(key = "fatal") {
                Text(
                    text = error,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.error,
                )
            }
        }

        state.number?.let { number ->
            item(key = "number") { NumberCard(number) }
        }

        items(state.scanners, key = { it.name }) { scanner ->
            ScannerCard(state = scanner, onOpenLink = onOpenLink)
        }
    }
}
