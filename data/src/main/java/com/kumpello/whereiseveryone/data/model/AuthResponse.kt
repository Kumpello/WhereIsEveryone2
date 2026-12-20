package com.kumpello.whereiseveryone.data.model

sealed interface AuthResponse {
    data class AuthData(val id: String, val refreshToken: String, val token: String) : AuthResponse

    data class ErrorData(val code: Int, val error: String, val message: String) : AuthResponse
}
