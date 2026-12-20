package com.kumpello.whereiseveryone.data.model

import com.kumpello.whereiseveryone.core.model.FriendLocalData

sealed interface FriendsResponse {
    data class FriendsData(val positions: List<FriendLocalData>) : FriendsResponse

    data class ErrorData(val code: Int, val error: String, val message: String) : FriendsResponse
}
