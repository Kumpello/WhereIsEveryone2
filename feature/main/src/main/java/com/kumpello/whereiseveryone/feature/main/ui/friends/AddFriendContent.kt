package com.kumpello.whereiseveryone.feature.main.ui.friends

import com.kumpello.whereiseveryone.feature.main.R
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Contactless
import androidx.compose.material.icons.filled.QrCodeScanner
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.tooling.preview.Preview
import com.kumpello.whereiseveryone.core.ui.components.TextField
import com.kumpello.whereiseveryone.core.presentation.AsyncState
import com.kumpello.whereiseveryone.core.ui.components.Button
import com.kumpello.whereiseveryone.core.ui.theme.AppSize
import com.kumpello.whereiseveryone.core.ui.theme.AppSpacing
import com.kumpello.whereiseveryone.core.ui.theme.WhereIsEveryoneTheme

@Composable
fun AddFriendContent(
    viewState: AddFriendViewModel.ViewState,
    onEvent: (AddFriendViewModel.Event) -> Unit,
    onOpenNfcReading: () -> Unit
) {
    val focusManager = LocalFocusManager.current
    val enabled = !viewState.actionState.isLoading
    Column(
        modifier = Modifier.fillMaxWidth().padding(AppSpacing.md),
        verticalArrangement = Arrangement.spacedBy(AppSpacing.sm)
    ) {
        TextField.Regular(
            label = stringResource(R.string.your_friends_nick),
            value = viewState.addFriendNick,
            enabled = enabled,
            keyboardOptions = KeyboardOptions(autoCorrectEnabled = false, imeAction = ImeAction.Done),
            keyboardActions = KeyboardActions(onDone = {
                focusManager.clearFocus()
                if (enabled) onEvent(AddFriendViewModel.Event.AddFriend)
            }),
            onValueChange = { onEvent(AddFriendViewModel.Event.SetAddFriendNick(it)) }
        )
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(AppSpacing.xs)
        ) {
            Button.Primary(
                modifier = Modifier.weight(1f),
                text = stringResource(R.string.add_friend),
                enabled = enabled,
                loading = viewState.actionState.isLoading
            ) {
                focusManager.clearFocus()
                onEvent(AddFriendViewModel.Event.AddFriend)
            }
            FilledTonalIconButton(
                modifier = Modifier.size(AppSize.button),
                onClick = { onEvent(AddFriendViewModel.Event.ScanQrCode) },
                enabled = enabled
            ) {
                Icon(Icons.Default.QrCodeScanner, contentDescription = stringResource(R.string.scan_qr_code_cd), modifier = Modifier.size(AppSize.icon))
            }
            FilledTonalIconButton(modifier = Modifier.size(AppSize.button), onClick = onOpenNfcReading, enabled = enabled) {
                Icon(Icons.Default.Contactless, contentDescription = stringResource(R.string.read_nfc_cd), modifier = Modifier.size(AppSize.icon))
            }
        }
    }
}

@Preview(showBackground = true)
@Composable
fun AddFriendContentPreview() {
    WhereIsEveryoneTheme {
        AddFriendContent(
            viewState = AddFriendViewModel.ViewState(
                addFriendNick = "Papator2000",
                actionState = AsyncState.Idle
            ),
            onEvent = {},
            onOpenNfcReading = {}
        )
    }
}
