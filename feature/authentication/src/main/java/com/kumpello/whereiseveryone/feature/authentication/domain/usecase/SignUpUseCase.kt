package com.kumpello.whereiseveryone.feature.authentication.domain.usecase

import com.kumpello.whereiseveryone.data.device.DeviceIdProvider
import com.kumpello.whereiseveryone.data.model.AuthResponse
import com.kumpello.whereiseveryone.data.repository.AuthenticationRepository
import com.kumpello.whereiseveryone.data.repository.preferences.PreferencesManager
import com.kumpello.whereiseveryone.data.session.saveSession

class SignUpUseCase(
    private val authenticationRepository: AuthenticationRepository,
    private val preferencesManager: PreferencesManager,
    private val deviceIdProvider: DeviceIdProvider,
) {

    suspend fun execute(
        username: String,
        password: String
    ): Response {
        val response = authenticationRepository.signUp(username, password, deviceIdProvider.getDeviceId())
        return when (response) {
            is AuthResponse.AuthData -> {
                preferencesManager.saveSession(username, response)
                Response.Success
            }
            is AuthResponse.ErrorData -> Response.Error
        }
    }

    sealed class Response {
        data object Success : Response()
        data object Error : Response()
    }
}
