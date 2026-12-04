package com.kumpello.whereiseveryone.feature.authentication.domain.usecase

import com.kumpello.whereiseveryone.data.repository.preferences.PreferencesKey
import com.kumpello.whereiseveryone.data.repository.preferences.PreferencesManager
import com.kumpello.whereiseveryone.data.device.DeviceIdProvider
import com.kumpello.whereiseveryone.data.repository.AuthenticationRepository
import com.kumpello.whereiseveryone.data.network.model.AuthResponse
import java.net.HttpURLConnection.HTTP_CONFLICT

class LoginUseCase(
    private val authenticationRepository: AuthenticationRepository,
    private val preferencesManager: PreferencesManager,
    private val deviceIdProvider: DeviceIdProvider,
) {

    suspend fun execute(
        username: String,
        password: String
    ): Response {
        val deviceToken = deviceIdProvider.getDeviceId()
        val initialResponse = authenticationRepository.logIn(username, password, deviceToken)
        val response = if (initialResponse is AuthResponse.ErrorData && initialResponse.code == HTTP_CONFLICT) {
            // The server revokes the conflicting session before returning 409.
            authenticationRepository.logIn(username, password, deviceToken)
        } else {
            initialResponse
        }
        return when (response) {
            is AuthResponse.AuthData -> {
                saveUserData(username, response)
                Response.Success
            }
            is AuthResponse.ErrorData -> Response.Error
        }
    }

    private suspend fun saveUserData(username: String, authData: AuthResponse.AuthData) {
        preferencesManager.save(PreferencesKey.AuthToken, authData.token)
        preferencesManager.save(PreferencesKey.AuthRefreshToken, authData.refresh_token)
        preferencesManager.save(PreferencesKey.UserName, username)
    }

    sealed class Response {
        data object Success : Response()
        data object Error : Response()
    }
}
