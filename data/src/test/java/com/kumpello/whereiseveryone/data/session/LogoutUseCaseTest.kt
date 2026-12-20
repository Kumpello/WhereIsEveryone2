package com.kumpello.whereiseveryone.data.session

import app.cash.turbine.test
import com.kumpello.whereiseveryone.core.model.FriendLocalData
import com.kumpello.whereiseveryone.core.model.FriendState
import com.kumpello.whereiseveryone.data.local.database.AppDatabase
import com.kumpello.whereiseveryone.data.local.database.FriendDao
import com.kumpello.whereiseveryone.data.model.FriendsResponse
import com.kumpello.whereiseveryone.data.repository.FriendsRepository
import com.kumpello.whereiseveryone.data.repository.FriendsStateRepository
import com.kumpello.whereiseveryone.data.repository.preferences.PreferencesKey
import com.kumpello.whereiseveryone.data.repository.preferences.PreferencesManager
import com.kumpello.whereiseveryone.data.restore.RestoreCredentialsManager
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.coVerifyOrder
import io.mockk.mockk
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.async
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.withContext
import org.junit.Assert.assertTrue
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class LogoutUseCaseTest {

    private val preferencesManager: PreferencesManager = mockk(relaxed = true)
    private val appDatabase: AppDatabase = mockk()
    private val restoreCredentialsManager: RestoreCredentialsManager = mockk(relaxed = true)
    private val friendsStateRepository: FriendsStateRepository = mockk()
    private val logoutUseCase = LogoutUseCase(
        preferencesManager, appDatabase, restoreCredentialsManager, friendsStateRepository,
    )

    @Test
    fun `execute clears session caches and retains diagnostics queues`() = runTest {
        coEvery { preferencesManager.clearSession() } returns Unit
        coEvery { appDatabase.clearSessionData() } returns Unit
        coEvery { friendsStateRepository.clearSessionCache(any()) } coAnswers {
            firstArg<suspend () -> Unit>().invoke()
        }

        logoutUseCase.execute()

        coVerifyOrder {
            preferencesManager.save(PreferencesKey.RestoreSignOutPending, true)
            preferencesManager.clearSession()
            friendsStateRepository.clearSessionCache(any())
            appDatabase.clearSessionData()
            restoreCredentialsManager.clear()
        }
    }

    @Test
    fun `logout drains a prior friend cache write before clearing Room`() = runTest {
        val dispatcher = StandardTestDispatcher(testScheduler)
        val friendsRepository: FriendsRepository = mockk()
        val friendDao: FriendDao = mockk()
        val manager = FriendsStateRepository(friendsRepository, friendDao, dispatcher)
        val logout = LogoutUseCase(preferencesManager, appDatabase, restoreCredentialsManager, manager, dispatcher)
        val writeStarted = CompletableDeferred<Unit>()
        val finishWrite = CompletableDeferred<Unit>()
        var writeFinished = false
        coEvery { friendDao.getFriends() } returns emptyList()
        coEvery { friendsRepository.getFriends() } returns FriendsResponse.FriendsData(listOf(
            FriendLocalData("friend", "", FriendState.ACCEPTED, null, null),
        ))
        coEvery { friendDao.insertFriends(any()) } coAnswers {
            withContext(NonCancellable) {
                writeStarted.complete(Unit)
                finishWrite.await()
                writeFinished = true
            }
        }
        coEvery { preferencesManager.invalidateAccessSession("expired") } returns true
        coEvery { appDatabase.clearSessionData() } coAnswers { assertTrue(writeFinished) }

        try {
            manager.observeFriends().test {
                awaitItem()
                awaitItem()
                cancelAndIgnoreRemainingEvents()
            }
            writeStarted.await()
            val cleanup = async { logout.execute(expectedAccessToken = "expired") }
            runCurrent()
            coVerify(exactly = 1) { preferencesManager.invalidateAccessSession("expired") }
            coVerify(exactly = 0) { appDatabase.clearSessionData() }

            finishWrite.complete(Unit)
            cleanup.await()
            coVerify(exactly = 1) { appDatabase.clearSessionData() }
        } finally {
            finishWrite.complete(Unit)
            manager.cancel()
        }
    }

    @Test
    fun `a stale session rejection leaves the current friends cache intact`() = runTest {
        coEvery { preferencesManager.invalidateAccessSession("stale-access") } returns false
        coEvery { preferencesManager.invalidateSession("stale-refresh") } returns false

        logoutUseCase.execute(expectedAccessToken = "stale-access")
        logoutUseCase.execute(expectedRefreshToken = "stale-refresh")

        coVerify(exactly = 0) {
            friendsStateRepository.clearSessionCache(any())
            appDatabase.clearSessionData()
            restoreCredentialsManager.clear()
        }
    }
}
