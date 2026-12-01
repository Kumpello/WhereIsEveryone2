package com.kumpello.whereiseveryone.feature.main.notifications

import android.content.Context
import android.content.res.Configuration
import androidx.annotation.DrawableRes
import androidx.compose.ui.graphics.toArgb
import androidx.core.app.NotificationCompat
import com.kumpello.whereiseveryone.core.ui.theme.DarkPrimary
import com.kumpello.whereiseveryone.core.ui.theme.LightPrimary
import com.kumpello.whereiseveryone.feature.main.R

private const val MAX_EXPANDED_NAMES = 5

internal fun peopleNotificationChange(
    previous: Set<String>,
    current: Set<String>,
    isShowing: Boolean,
): PeopleNotificationChange = when {
    current.isEmpty() -> if (previous.isNotEmpty() || isShowing) PeopleNotificationChange.Cancel else PeopleNotificationChange.None
    current == previous -> PeopleNotificationChange.None
    current.any { it !in previous } -> PeopleNotificationChange.Alert
    isShowing -> PeopleNotificationChange.Update
    else -> PeopleNotificationChange.None
}

internal fun Context.peopleNotificationBuilder(
    channelId: String,
    @DrawableRes icon: Int,
    publicTitle: String,
): NotificationCompat.Builder {
    val accentColor = notificationAccentColor()
    val publicNotification = NotificationCompat.Builder(this, channelId)
        .setSmallIcon(icon)
        .setColor(accentColor)
        .setContentTitle(publicTitle)
        .build()
    return NotificationCompat.Builder(this, channelId)
        .setSmallIcon(icon)
        .setColor(accentColor)
        .setCategory(NotificationCompat.CATEGORY_SOCIAL)
        .setVisibility(NotificationCompat.VISIBILITY_PRIVATE)
        .setPublicVersion(publicNotification)
        .setAutoCancel(true)
}

internal fun NotificationCompat.Builder.setPeopleSummary(
    context: Context,
    names: List<String>,
): NotificationCompat.Builder {
    val visibleNames = names.take(MAX_EXPANDED_NAMES)
    val style = NotificationCompat.InboxStyle()
    visibleNames.forEach(style::addLine)
    val remaining = names.size - visibleNames.size
    if (remaining > 0) {
        style.setSummaryText(context.resources.getQuantityString(R.plurals.notification_more_people, remaining, remaining))
    }
    val others = names.size - 1
    val summary = context.resources.getQuantityString(R.plurals.notification_people_summary, others, names.first(), others)
    return setContentText(summary).setStyle(style)
}

internal fun Context.notificationAccentColor(): Int {
    val nightMode = resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK
    return (if (nightMode == Configuration.UI_MODE_NIGHT_YES) DarkPrimary else LightPrimary).toArgb()
}

internal enum class PeopleNotificationChange {
    None,
    Alert,
    Update,
    Cancel,
}
