package com.kumpello.whereiseveryone.feature.main.ui.friends

import com.kumpello.whereiseveryone.feature.main.R
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Contactless
import androidx.compose.material.icons.filled.QrCode
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.tooling.preview.Preview
import com.kumpello.whereiseveryone.core.ui.components.Button
import com.kumpello.whereiseveryone.core.ui.theme.AppSpacing
import com.kumpello.whereiseveryone.core.ui.theme.WhereIsEveryoneTheme

@Composable
fun ShareProfileContent(
    username: String,
    onShowQr: () -> Unit,
    onShareWithNfc: () -> Unit
) {
    Column(
        modifier = Modifier.fillMaxWidth().padding(AppSpacing.md),
        verticalArrangement = Arrangement.spacedBy(AppSpacing.md)
    ) {
        Text(
            text = stringResource(R.string.your_username_format, username),
            style = MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.onSurface
        )
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(AppSpacing.xs),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Button.Secondary(
                modifier = Modifier.weight(1f),
                text = stringResource(R.string.show_my_qr_cd),
                icon = Icons.Default.QrCode,
                onClick = onShowQr
            )
            Button.Secondary(
                modifier = Modifier.weight(1f),
                text = stringResource(R.string.nfc_share_cd),
                icon = Icons.Default.Contactless,
                onClick = onShareWithNfc
            )
        }
    }
}

@Preview(showBackground = true)
@Composable
fun ShareProfileContentPreview() {
    WhereIsEveryoneTheme {
        ShareProfileContent(
            username = "Janusz",
            onShowQr = {},
            onShareWithNfc = {}
        )
    }
}
