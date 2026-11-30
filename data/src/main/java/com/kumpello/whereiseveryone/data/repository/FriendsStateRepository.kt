package com.kumpello.whereiseveryone.data.repository

import com.kumpello.whereiseveryone.data.local.database.FriendDao
import com.kumpello.whereiseveryone.data.local.database.toDatabaseEntity
import com.kumpello.whereiseveryone.data.local.database.toDomain
import com.kumpello.whereiseveryone.data.model.FriendsResponse
import com.kumpello.whereiseveryone.data.model.FriendState
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.onCompletion
import kotlinx.coroutines.flow.retryWhen
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.takeWhile
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import timber.log.Timber
import kotlin.time.Duration.Companion.milliseconds

class FriendsStateRepository internal constructor(
    private val friendsRepository: FriendsRepository,
    private val friendDao: FriendDao,
    private val dispatcher: CoroutineDispatcher = Dispatchers.IO,
    private val chargingStatus: Flow<Boolean> = flowOf(false),
) {
    private val sessionLock = Any()
    private var session = Session(dispatcher)
    private val refreshMutex = Mutex()
    private val cacheWriteMutex = Mutex()
    private val incomingRequests = MutableStateFlow<List<String>>(emptyList())

    val incomingFriendRequests = incomingRequests.asStateFlow()

    fun cancel() {
        val endedSession = synchronized(sessionLock) {
            val previousSession = session
            session = Session(dispatcher)
            incomingRequests.value = emptyList()
            previousSession
        }
        endedSession.scope.cancel()
    }

    suspend fun refresh(): FriendsResponse = refresh(currentSession())

    suspend fun resolveIncomingFriendRequest(username: String) {
        val session = currentSession()
        withContext(dispatcher) {
            refreshMutex.withLock {
                synchronized(sessionLock) {
                    if (this@FriendsStateRepository.session === session) {
                        incomingRequests.value = incomingRequests.value.filterNot { it == username }
                    }
                }
            }
        }
    }

    suspend fun observeFriends(): Flow<FriendsResponse> {
        val session = currentSession()
        val updates = session.initializationMutex.withLock {
            if (currentSession() !== session) return@withLock null
            session.updates ?: createFriendsFlow(session)
        } ?: return emptyFlow()
        return updates.takeWhile { currentSession() === session }.onCompletion {
            // Finish the cache write in the session even when a consumer is cancelled.
            session.scope.launch { saveFriends(session) }
        }
    }

    internal suspend fun clearSessionCache(clear: suspend () -> Unit) {
        cancel()
        // Wait for any prior Room write without joining a poll that may be signing out.
        cacheWriteMutex.withLock { clear() }
    }

    private fun currentSession(): Session = synchronized(sessionLock) { session }

    private suspend fun refresh(session: Session): FriendsResponse = withContext(dispatcher) {
        refreshMutex.withLock {
            val response = friendsRepository.getFriends()
            currentCoroutineContext().ensureActive()
            if (response is FriendsResponse.FriendsData) {
                val pendingRequests = response.positions.asSequence()
                    .filter { it.state == FriendState.PENDING_INCOMING.state }
                    .map { it.username }
                    .distinct()
                    .sorted()
                    .toList()
                synchronized(sessionLock) {
                    if (this@FriendsStateRepository.session === session) {
                        session.latestResponse = response
                        incomingRequests.value = pendingRequests
                    }
                }
            }
            response
        }
    }

    @OptIn(ExperimentalCoroutinesApi::class)
    private suspend fun createFriendsFlow(session: Session): StateFlow<FriendsResponse>? {
        val cached = FriendsResponse.FriendsData(friendDao.getFriends().map { it.toDomain() })
        return synchronized(sessionLock) {
            if (this.session !== session) return@synchronized null
            chargingStatus.distinctUntilChanged().flatMapLatest { isCharging ->
                pollFriends(session, if (isCharging) 1_000L else 15_000L)
            }.stateIn(
                scope = session.scope,
                started = SharingStarted.WhileSubscribed(5_000L),
                initialValue = cached,
            ).also { session.updates = it }
        }
    }

    private suspend fun saveFriends(session: Session) {
        cacheWriteMutex.withLock {
            val response = synchronized(sessionLock) {
                session.latestResponse.takeIf { this.session === session }
            } ?: return@withLock
            if (session.cachedResponse == response) return@withLock

            try {
                friendDao.insertFriends(response.positions.map { it.toDatabaseEntity() })
                session.cachedResponse = response
            } catch (exception: CancellationException) {
                throw exception
            } catch (exception: Exception) {
                Timber.tag(TAG).w(exception, "Unable to cache friends")
            }
        }
    }

    private fun pollFriends(session: Session, pollingInterval: Long): Flow<FriendsResponse> = flow {
        while (currentCoroutineContext().isActive) {
            Timber.tag(TAG).d("Polling for fresh friends data")
            val response = refresh(session)
            if (response is FriendsResponse.FriendsData) {
                Timber.tag(TAG).d("Successfully fetched %d friends", response.positions.size)
            }
            emit(response)
            delay(pollingInterval.milliseconds)
        }
    }.retryWhen { cause, _ ->
        if (cause is CancellationException) throw cause
        Timber.tag(TAG).w(cause, "Friends polling failed; will retry")
        delay(pollingInterval.milliseconds)
        true
    }

    companion object {
        private const val TAG = "FRIENDS_MANAGER"
    }

    private class Session(dispatcher: CoroutineDispatcher) {
        val scope = CoroutineScope(dispatcher + SupervisorJob())
        val initializationMutex = Mutex()
        var updates: StateFlow<FriendsResponse>? = null
        var latestResponse: FriendsResponse.FriendsData? = null
        var cachedResponse: FriendsResponse.FriendsData? = null
    }
}
