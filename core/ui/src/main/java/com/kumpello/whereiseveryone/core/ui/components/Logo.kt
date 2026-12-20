package com.kumpello.whereiseveryone.core.ui.components

import android.content.res.Configuration
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.kumpello.whereiseveryone.core.ui.R
import com.kumpello.whereiseveryone.core.ui.theme.AppSpacing
import com.kumpello.whereiseveryone.core.ui.theme.WhereIsEveryoneTheme

object Logo {

    @Composable
    fun Text(
        modifier: Modifier = Modifier,
        size: Int = 35
    ) {
        Text(
            modifier = modifier,
            text = stringResource(R.string.app_name_full),
            style = MaterialTheme.typography.headlineMedium.copy(fontSize = size.sp)
        )
    }

    @Composable
    fun Image(
        modifier: Modifier = Modifier,
    ) {
        androidx.compose.foundation.Image(
            modifier = modifier,
            contentScale = ContentScale.FillWidth,
            painter = painterResource(id = R.drawable.im_app_name),
            contentDescription = stringResource(R.string.app_name),
            colorFilter = if (MaterialTheme.colorScheme.background.luminance() < 0.5f) {
                ColorFilter.tint(MaterialTheme.colorScheme.onSurface)
            } else null
        )
    }
}

@Preview
@Composable
fun TextPreview() {
    WhereIsEveryoneTheme {
        Surface(color = MaterialTheme.colorScheme.background) {
            Logo.Text()
        }
    }
}

@Preview(name = "Light", showBackground = true, widthDp = 320, uiMode = Configuration.UI_MODE_NIGHT_NO)
@Preview(name = "Dark", showBackground = true, widthDp = 320, uiMode = Configuration.UI_MODE_NIGHT_YES)
@Composable
private fun LogoImagePreview() {
    WhereIsEveryoneTheme {
        Surface(color = MaterialTheme.colorScheme.background) {
            Logo.Image(modifier = Modifier.padding(AppSpacing.md).width(280.dp))
        }
    }
}
