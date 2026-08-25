package com.phoneinfoga.android.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.phoneinfoga.android.core.NumberInfo
import com.phoneinfoga.android.ui.theme.MonoStyle

/** Header card summarising the parsed number. */
@Composable
fun NumberCard(number: NumberInfo, modifier: Modifier = Modifier) {
    Card(
        modifier = modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.primaryContainer,
            contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
        ),
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(text = number.e164, style = MonoStyle.copy(fontSize = MaterialTheme.typography.titleLarge.fontSize))
                StatusPill(
                    label = if (number.valid) "Valid" else "Invalid",
                    tone = if (number.valid) PillTone.SUCCESS else PillTone.ERROR,
                )
            }

            if (number.international.isNotBlank()) {
                Text(
                    text = number.local.ifBlank { number.international },
                    style = MaterialTheme.typography.bodyMedium,
                )
            }

            val meta = buildList {
                if (number.country.isNotBlank()) add(number.country)
                if (number.countryCode != 0) add("+${number.countryCode}")
                if (number.carrier.isNotBlank()) add(number.carrier)
            }
            if (meta.isNotEmpty()) {
                Text(
                    text = meta.joinToString(" · "),
                    style = MaterialTheme.typography.bodySmall,
                )
            }
        }
    }
}
