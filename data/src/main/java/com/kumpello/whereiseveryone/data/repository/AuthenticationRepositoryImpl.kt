package com.kumpello.whereiseveryone.data.repository

import com.kumpello.whereiseveryone.data.logging.httpFailure
import com.kumpello.whereiseveryone.data.model.AuthResponse
import com.kumpello.whereiseveryone.data.network.api.AuthApi
import com.kumpello.whereiseveryone.data.network.model.LogInRequest
import com.kumpello.whereiseveryone.data.network.model.RefreshRequest
import com.kumpello.whereiseveryone.data.network.model.SignUpRequest
import java.io.IOException
import timber.log.Timber

internal class AuthenticationRepositoryImpl(
    private val authApi: AuthApi
) : AuthenticationRepository {

    override suspend fun signUp(username: String, password: String, deviceToken: String?): AuthResponse {
        val authResponse = authApi.signUp(SignUpRequest(username, password, deviceToken))

        return when {
            authResponse.isSuccessful -> {
                Timber.tag(TAG).d("SignUp successful")
                authResponse.body()?.let { AuthResponse.AuthData(it.id, it.refreshToken, it.token) }
                    ?: throw IOException("Missing authentication response")
            }

            else -> {
                Timber.tag(TAG).httpFailure("SignUp", authResponse.code())
                AuthResponse.ErrorData(
                    authResponse.code(),
                    authResponse.errorBody().toString(),
                    authResponse.message()
                )
            }
        }
    }

    override suspend fun logIn(username: String, password: String, deviceToken: String?): AuthResponse {
        val authResponse = authApi.login(LogInRequest(username, password, deviceToken))

        return when {
            authResponse.isSuccessful -> {
                Timber.tag(TAG).d("Login successful")
                authResponse.body()?.let { AuthResponse.AuthData(it.id, it.refreshToken, it.token) }
                    ?: throw IOException("Missing authentication response")
            }

            else -> {
                Timber.tag(TAG).httpFailure("Login", authResponse.code())
                AuthResponse.ErrorData(
                    authResponse.code(),
                    authResponse.errorBody().toString(),
                    authResponse.message()
                )
            }
        }
    }

    override suspend fun refreshToken(refreshToken: String, deviceToken: String?): AuthResponse {
        val authResponse = authApi.refresh(RefreshRequest(refreshToken, deviceToken))

        return when {
            authResponse.isSuccessful -> {
                Timber.tag(TAG).d("Token refresh successful")
                authResponse.body()?.let { AuthResponse.AuthData(it.id, it.refreshToken, it.token) }
                    ?: throw IOException("Missing authentication response")
            }

            else -> {
                Timber.tag(TAG).httpFailure("Token refresh", authResponse.code())
                AuthResponse.ErrorData(
                    authResponse.code(),
                    authResponse.errorBody().toString(),
                    authResponse.message()
                )
            }
        }
    }

    companion object {
        private const val TAG = "AUTH_REPO"
    }

}
