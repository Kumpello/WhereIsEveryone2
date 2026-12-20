package com.kumpello.whereiseveryone.data.model

sealed interface SharingResponse {
    data class PausedFriends(val usernames: List<String>) : SharingResponse

    data class ErrorData(val code: Int, val error: String, val message: String) : SharingResponse
}
