package com.phoneinfoga.android.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.OpenInNew
import androidx.compose.material3.Card
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.phoneinfoga.android.ui.scan.ScannerState
import com.phoneinfoga.android.ui.scan.ScannerStatus
import com.phoneinfoga.android.ui.theme.MonoStyle

/**
 * One card per scanner. Successful scanners start expanded so results are
 * visible without a tap; skipped and failed ones stay collapsed.
 */
@Composable
fun ScannerCard(
    state: ScannerState,
    onOpenLink: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val rendered = remember(state.name, state.payload) { renderPayload(state.name, state.payload) }
    val expandable = state.status == ScannerStatus.SUCCEEDED && rendered !is RenderedPayload.Empty
    var expanded by remember(state.name, state.status) { mutableStateOf(expandable) }

    Card(modifier = modifier.fillMaxWidth()) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .then(
                        if (expandable) {
                            Modifier.clickable { expanded = !expanded }
                        } else {
                            Modifier
                        },
                    ),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = state.name,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                    )
                    if (state.description.isNotBlank()) {
                        Text(
                            text = state.description,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }

                StatusIndicator(state.status)

                if (expandable) {
                    Icon(
                        imageVector = if (expanded) Icons.Filled.ExpandLess else Icons.Filled.ExpandMore,
                        contentDescription = if (expanded) "Collapse" else "Expand",
                    )
                }
            }

            state.message?.takeIf { it.isNotBlank() }?.let { message ->
                Text(
                    text = message,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(top = 8.dp),
                )
            }

            AnimatedVisibility(visible = expanded) {
                Column(modifier = Modifier.padding(top = 12.dp)) {
                    HorizontalDivider()
                    PayloadBody(
                        payload = rendered,
                        onOpenLink = onOpenLink,
                        modifier = Modifier.padding(top = 12.dp),
                    )
                }
            }
        }
    }
}

@Composable
private fun StatusIndicator(status: ScannerStatus) {
    when (status) {
        ScannerStatus.PENDING -> StatusPill("Queued", PillTone.NEUTRAL)
        ScannerStatus.RUNNING -> CircularProgressIndicator(
            modifier = Modifier.size(18.dp),
            strokeWidth = 2.dp,
        )

        ScannerStatus.SUCCEEDED -> StatusPill("Done", PillTone.SUCCESS)
        ScannerStatus.SKIPPED -> StatusPill("Skipped", PillTone.WARNING)
        ScannerStatus.FAILED -> StatusPill("Failed", PillTone.ERROR)
    }
}

@Composable
private fun PayloadBody(
    payload: RenderedPayload,
    onOpenLink: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(10.dp)) {
        when (payload) {
            is RenderedPayload.Details -> DetailRows(payload.rows)

            is RenderedPayload.Links -> {
                if (payload.rows.isNotEmpty()) DetailRows(payload.rows)
                payload.groups.forEach { group ->
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text(
                            text = group.title,
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        group.links.forEach { link -> LinkItem(link, onOpenLink) }
                    }
                }
            }

            is RenderedPayload.Raw -> Text(
                text = payload.text,
                style = MonoStyle,
                modifier = Modifier.horizontalScroll(rememberScrollState()),
            )

            RenderedPayload.Empty -> Text(
                text = "No data returned.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun DetailRows(rows: List<DetailRow>) {
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        rows.forEach { row ->
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Text(
                    text = row.label,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.weight(0.4f),
                )
                Text(
                    text = row.value,
                    style = MonoStyle,
                    modifier = Modifier.weight(0.6f),
                )
            }
        }
    }
}

@Composable
private fun LinkItem(link: LinkRow, onOpenLink: (String) -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onOpenLink(link.url) }
            .padding(vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Text(
            text = link.label,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.primary,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
        )
        Icon(
            imageVector = Icons.Filled.OpenInNew,
            contentDescription = "Open link",
            modifier = Modifier.size(16.dp),
            tint = MaterialTheme.colorScheme.primary,
        )
    }
}
