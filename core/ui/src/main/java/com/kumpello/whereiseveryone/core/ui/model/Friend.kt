package com.kumpello.whereiseveryone.core.ui.model

import androidx.compose.runtime.Immutable
import com.kumpello.whereiseveryone.core.model.FriendState

@Immutable
data class Friend(
    val username: String,
    val status: String,
    val state: FriendState,
    val location: Location?,
    val distance: Double? = null,
    val formattedDistance: String? = null,
    val isPaused: Boolean = false,
    val friendSince: String? = null
)
