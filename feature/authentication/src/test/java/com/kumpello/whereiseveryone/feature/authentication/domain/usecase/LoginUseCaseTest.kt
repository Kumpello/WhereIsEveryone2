package com.kumpello.whereiseveryone.feature.authentication.domain.usecase

import com.kumpello.whereiseveryone.data.repository.preferences.PreferencesKey
import com.kumpello.whereiseveryone.data.repository.preferences.PreferencesManager
import com.kumpello.whereiseveryone.data.device.DeviceIdProvider
import com.kumpello.whereiseveryone.data.repository.AuthenticationRepository
import com.kumpello.whereiseveryone.data.network.model.AuthResponse
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.mockk
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test

class LoginUseCaseTest {

    private val authenticationRepository: AuthenticationRepository = mockk()
    private val preferencesManager: PreferencesManager = mockk(relaxed = true)
    private val deviceIdProvider: DeviceIdProvider = mockk()
    private lateinit var loginUseCase: LoginUseCase

    @Before
    fun setup() {
        loginUseCase = LoginUseCase(authenticationRepository, preferencesManager, deviceIdProvider)
        coEvery { deviceIdProvider.getDeviceId() } returns "device_id"
    }

    @Test
    fun `execute success saves data and returns Success`() = runTest {
        val authData = AuthResponse.AuthData(
            id = "1",
            refresh_token = "refresh",
            token = "token"
        )
        coEvery { authenticationRepository.logIn("user", "pass", "device_id") } returns authData

        val result = loginUseCase.execute("user", "pass")

        assertEquals(LoginUseCase.Response.Success, result)
        coVerify {
            preferencesManager.save(PreferencesKey.AuthToken, "token")
            preferencesManager.save(PreferencesKey.AuthRefreshToken, "refresh")
            preferencesManager.save(PreferencesKey.UserName, "user")
        }
    }

    @Test
    fun `execute retries a conflict with the same device and saves the new session`() = runTest {
        val conflict = AuthResponse.ErrorData(409, "", "Conflict")
        val authData = AuthResponse.AuthData(id = "1", refresh_token = "refresh", token = "token")
        coEvery { authenticationRepository.logIn("user", "pass", "device_id") } returnsMany
            listOf(conflict, authData)

        val result = loginUseCase.execute("user", "pass")

        assertEquals(LoginUseCase.Response.Success, result)
        coVerify(exactly = 2) { authenticationRepository.logIn("user", "pass", "device_id") }
        coVerify(exactly = 1) {
            deviceIdProvider.getDeviceId()
            preferencesManager.save(PreferencesKey.AuthToken, "token")
            preferencesManager.save(PreferencesKey.AuthRefreshToken, "refresh")
            preferencesManager.save(PreferencesKey.UserName, "user")
        }
    }

    @Test
    fun `execute returns Error after a second conflict`() = runTest {
        val conflict = AuthResponse.ErrorData(409, "", "Conflict")
        coEvery { authenticationRepository.logIn("user", "pass", "device_id") } returns conflict

        val result = loginUseCase.execute("user", "pass")

        assertEquals(LoginUseCase.Response.Error, result)
        coVerify(exactly = 2) { authenticationRepository.logIn("user", "pass", "device_id") }
        coVerify(exactly = 0) {
            preferencesManager.save(any<PreferencesKey<String>>(), any())
        }
    }

    @Test
    fun `execute failure returns Error`() = runTest {
        coEvery { authenticationRepository.logIn("user", "pass", "device_id") } returns AuthResponse.ErrorData(401, "Error", "Unauthorized")

        val result = loginUseCase.execute("user", "pass")

        assertEquals(LoginUseCase.Response.Error, result)
        coVerify(exactly = 1) { authenticationRepository.logIn("user", "pass", "device_id") }
        coVerify(exactly = 0) {
            preferencesManager.save(any<PreferencesKey<String>>(), any())
        }
    }
}
