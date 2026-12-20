package com.kumpello.whereiseveryone.feature.map.ui

import android.location.Location as AndroidLocation
import androidx.lifecycle.ViewModelStore
import app.cash.turbine.test
import com.kumpello.whereiseveryone.core.model.FriendLocalData
import com.kumpello.whereiseveryone.core.model.FriendState
import com.kumpello.whereiseveryone.core.model.LocationData
import com.kumpello.whereiseveryone.core.testing.MainDispatcherRule
import com.kumpello.whereiseveryone.core.ui.mapper.MapFriendUseCase
import com.kumpello.whereiseveryone.core.ui.mapper.MapLocationUseCase
import com.kumpello.whereiseveryone.core.ui.model.AccuracyLevel
import com.kumpello.whereiseveryone.core.ui.model.AltDifference
import com.kumpello.whereiseveryone.core.ui.model.Friend
import com.kumpello.whereiseveryone.core.ui.model.LastUpdateAge
import com.kumpello.whereiseveryone.core.ui.model.Location as EntityLocation
import com.kumpello.whereiseveryone.core.ui.model.MapFpsLimit
import com.kumpello.whereiseveryone.data.model.CodeResponse
import com.kumpello.whereiseveryone.data.model.FriendsResponse
import com.kumpello.whereiseveryone.data.model.SharingResponse
import com.kumpello.whereiseveryone.data.repository.FriendsStateRepository
import com.kumpello.whereiseveryone.data.repository.preferences.PreferencesKey
import com.kumpello.whereiseveryone.data.repository.preferences.PreferencesManager
import com.kumpello.whereiseveryone.data.sharing.GetPausedFriendsUseCase
import com.kumpello.whereiseveryone.data.sharing.ResumeSharingUseCase
import com.kumpello.whereiseveryone.data.sharing.StopSharingUseCase
import com.kumpello.whereiseveryone.location.LocationService
import io.mockk.coEvery
import io.mockk.coVerifyOrder
import io.mockk.every
import io.mockk.mockk
import java.util.concurrent.Executors
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.asCoroutineDispatcher
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.dropWhile
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

class MapViewModelTest {

    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    private val locationService: LocationService = mockk {
        every { observeLocation() } returns MutableStateFlow<AndroidLocation?>(null).asStateFlow()
    }
    private val friendsManager: FriendsStateRepository = mockk {
        coEvery { observeFriends() } returns emptyFlow()
    }
    private val mapLocationUseCase: MapLocationUseCase = mockk()
    private val mapFriendUseCase: MapFriendUseCase = mockk()
    private val stopSharingUseCase: StopSharingUseCase = mockk()
    private val resumeSharingUseCase: ResumeSharingUseCase = mockk()
    private val getPausedFriendsUseCase: GetPausedFriendsUseCase = mockk()
    private val preferencesManager = mockk<PreferencesManager> {
        every { observe(PreferencesKey.CarMode) } returns emptyFlow()
        every { observe(PreferencesKey.MapFpsLimit) } returns emptyFlow()
    }
    private val roadNavigationRepository = mockk<com.kumpello.whereiseveryone.data.repository.RoadNavigationRepository>()

    private lateinit var viewModel: MapViewModel

    @OptIn(ExperimentalCoroutinesApi::class)
    @Test
    fun `sharing toggles use the latest paused friends and refresh after success`() = runTest {
        coEvery { stopSharingUseCase.execute("alice") } returns CodeResponse.SuccessNoContent
        coEvery { resumeSharingUseCase.execute("alice") } returns CodeResponse.SuccessNoContent
        coEvery { getPausedFriendsUseCase.execute() } returnsMany listOf(
            SharingResponse.PausedFriends(listOf("alice")),
            SharingResponse.PausedFriends(emptyList()),
        )
        setupViewModel()
        val store = ViewModelStore().apply { put("map", viewModel) }
        try {
            viewModel.trigger(MapViewModel.Event.ToggleSharing("alice"))
            runCurrent()
            viewModel.trigger(MapViewModel.Event.ToggleSharing("alice"))
            runCurrent()
            coVerifyOrder {
                stopSharingUseCase.execute("alice")
                getPausedFriendsUseCase.execute()
                resumeSharingUseCase.execute("alice")
                getPausedFriendsUseCase.execute()
            }
        } finally {
            store.clear()
        }
    }

    @Test
    fun `map restores FPS limit and follows subsequent settings changes`() = runTest {
        val fps = MutableStateFlow<Int?>(120)
        every { preferencesManager.observe(PreferencesKey.MapFpsLimit) } returns fps
        setupViewModel()
        val store = ViewModelStore().apply { put("map", viewModel) }
        try {
            viewModel.state.test {
                assertEquals(MapFpsLimit.FPS_120, awaitItem().mapSettings.fpsLimit)
                fps.value = 30
                assertEquals(MapFpsLimit.FPS_30, awaitItem().mapSettings.fpsLimit)
                fps.value = 45
                assertEquals(MapFpsLimit.FPS_120, awaitItem().mapSettings.fpsLimit)
            }
        } finally {
            store.clear()
        }
    }

    @OptIn(ExperimentalCoroutinesApi::class)
    @Test
    fun `successive service fixes and location loss reach the map without waiting`() = runTest {
        val locations = MutableStateFlow<AndroidLocation?>(null)
        every { locationService.observeLocation() } returns locations
        every { mapLocationUseCase.execute(any()) } answers { MapLocationUseCase().execute(firstArg()) }
        setupViewModel()
        val store = ViewModelStore().apply { put("map", viewModel) }
        try {
            viewModel.state.test {
                assertNull(awaitItem().user)
                locations.value = gpsFix(52.1, 1_800_000_000_000L)
                runCurrent()
                assertEquals(52.1, viewModel.state.value.user!!.lat, 0.0)

                locations.value = gpsFix(52.2, 1_800_000_000_100L)
                runCurrent()
                assertEquals(52.2, viewModel.state.value.user!!.lat, 0.0)
                assertEquals(90f, viewModel.state.value.user!!.bearing)
                assertEquals(18f, viewModel.state.value.user!!.speed)

                locations.value = null
                runCurrent()
                assertNull(viewModel.state.value.user)
                assertEquals(0L, testScheduler.currentTime)
                cancelAndIgnoreRemainingEvents()
            }
        } finally {
            store.clear()
        }
    }

    @Test
    fun `immediate paused friends response is not overwritten by CheckPaused reducer`() = runTest {
        val friend = Friend("alice", "", FriendState.ACCEPTED, null)
        every { mapFriendUseCase.execute(any(), any()) } returns friend
        coEvery { getPausedFriendsUseCase.execute() } returns SharingResponse.PausedFriends(listOf("alice"))
        setupViewModel()
        val store = ViewModelStore().apply { put("map", viewModel) }
        try {
            viewModel.trigger(MapViewModel.Event.OnFriendsLoaded(listOf(
                FriendLocalData("alice", "", FriendState.ACCEPTED, null, null)
            )))
            viewModel.state.filter { it.friends.isNotEmpty() }.test {
                assertFalse(awaitItem().friends.single().isPaused)
                viewModel.trigger(MapViewModel.Event.CheckPaused)
                assertTrue(awaitItem().friends.single().isPaused)
            }
        } finally {
            store.clear()
        }
    }

    @Test
    fun `initial friends response is formatted on computation dispatcher`() = runTest {
        Executors.newSingleThreadExecutor { Thread(it, "friends-computation") }.asCoroutineDispatcher().use { worker ->
            val positions = listOf(FriendLocalData("alice", "", FriendState.ACCEPTED, null, null))
            coEvery { friendsManager.observeFriends() } returns flowOf(FriendsResponse.FriendsData(positions))
            coEvery { getPausedFriendsUseCase.execute() } returns SharingResponse.PausedFriends(emptyList())
            every { mapFriendUseCase.execute(any(), any()) } answers {
                assertTrue(Thread.currentThread().name.startsWith("friends-computation"))
                Friend("alice", "", FriendState.ACCEPTED, null)
            }
            setupViewModel(worker)
            val store = ViewModelStore().apply { put("map", viewModel) }
            try {
                viewModel.state.filter { it.friends.isNotEmpty() }.test {
                    assertEquals("alice", awaitItem().friends.single().username)
                }
            } finally {
                store.clear()
            }
        }
    }

    @Test
    fun `initial state has no user or friends`() = runTest {
        setupViewModel()
        viewModel.state.test {
            val initialState = awaitItem()
            assertNull(initialState.user)
            assertEquals(0, initialState.friends.size)
        }
    }

    @Test
    fun `ZoomIn updates map settings`() = runTest {
        setupViewModel()
        viewModel.state.test {
            val initial = awaitItem()
            val initialZoom = initial.mapSettings.zoom
            viewModel.trigger(MapViewModel.Event.ZoomIn)
            assertEquals(initialZoom + 0.5, awaitItem().mapSettings.zoom, 0.001)
        }
    }

    @Test
    fun `ZoomOut updates map settings`() = runTest {
        setupViewModel()
        viewModel.state.test {
            val initial = awaitItem()
            val initialZoom = initial.mapSettings.zoom
            viewModel.trigger(MapViewModel.Event.ZoomOut)
            assertEquals(initialZoom - 0.5, awaitItem().mapSettings.zoom, 0.001)
        }
    }

    @Test
    fun `OnCameraUpdate updates map bearing`() = runTest {
        setupViewModel()
        viewModel.state.test {
            awaitItem() // initial
            viewModel.trigger(MapViewModel.Event.OnCameraUpdate(45.0))
            assertEquals(45.0, awaitItem().mapSettings.bearing, 0.001)
        }
    }

    @Test
    fun `bearingToFriend calculation accounts for map bearing`() = runTest {
        val userLocation = LocationData(lat = 0.0, lon = 0.0, bearing = 0f, alt = 0.0, accuracy = 0f, speed = 0f, lastUpdate = 0L)
        val entityLocation = EntityLocation(
            lat = 1.0, lon = 0.0, bearing = 0f,
            alt = AltDifference.SOMEWHAT_SAME, rawAlt = 0.0,
            accuracy = AccuracyLevel.PERFECT, rawAccuracy = 0f,
            speed = 0f,
            lastUpdateTime = "now", lastUpdateAge = LastUpdateAge.FRESH
        )
        val friend = Friend(username = "friend", status = "", state = FriendState.ACCEPTED, location = entityLocation) // North

        every { mapLocationUseCase.execute(any()) } returns EntityLocation(
            lat = 0.0, lon = 0.0, bearing = 0f,
            alt = AltDifference.SOMEWHAT_SAME, rawAlt = 0.0,
            accuracy = AccuracyLevel.PERFECT, rawAccuracy = 0f,
            speed = 0f,
            lastUpdateTime = "now", lastUpdateAge = LastUpdateAge.FRESH
        )
        every { mapFriendUseCase.execute(any(), any()) } returns friend

        setupViewModel()
        viewModel.trigger(MapViewModel.Event.OnLocationUpdate(userLocation))
        viewModel.trigger(MapViewModel.Event.NavigateToFriend(friend))

        viewModel.state.filter { it.bearingToFriend != null }.test {
            val initial = awaitItem()

            // Case 1: Map pointing North (bearing 0)
            assertEquals(0.0f, initial.bearingToFriend!!, 0.001f)

            // Case 2: Map pointing East (bearing 90)
            viewModel.trigger(MapViewModel.Event.OnCameraUpdate(90.0))
            val updated = awaitItem()
            // Friend is North (0 deg). Map is East (90 deg). 
            // Relative bearing = (0 - 90 + 360) % 360 = 270
            assertEquals(270.0f, updated.bearingToFriend!!, 0.001f)
        }
    }

    @Test
    fun `friend camera target survives until the map handles it`() = runTest {
        setupViewModel()
        val store = ViewModelStore().apply { put("map", viewModel) }
        val location = EntityLocation(
            lat = 52.22,
            lon = 21.01,
            bearing = null,
            alt = AltDifference.SOMEWHAT_SAME,
            rawAlt = null,
            accuracy = AccuracyLevel.HIGH,
            rawAccuracy = null,
            speed = null,
            lastUpdateTime = "12:30",
            lastUpdateAge = LastUpdateAge.FRESH,
        )
        val friend = Friend("alice", "", FriendState.ACCEPTED, location)
        try {
            viewModel.trigger(MapViewModel.Event.OnFriendClick(friend))
            viewModel.trigger(MapViewModel.Event.ShowFriendOnMap(friend))
            viewModel.state.dropWhile { it.friendLocationToShow == null }.test {
                val focused = awaitItem()
                assertEquals(location, focused.friendLocationToShow)
                assertNull(focused.selectedFriend)
                assertNull(focused.navigatingFriend)

                viewModel.trigger(MapViewModel.Event.FriendShownOnMap(location))
                assertNull(awaitItem().friendLocationToShow)
            }
        } finally {
            store.clear()
        }
    }

    @OptIn(ExperimentalCoroutinesApi::class)
    @Test
    fun `notification focuses its friend after the map loads friends`() = runTest {
        val friendLocation = LocationData(52.22, 21.01, null, null, null, null, 1_800_000_000_000L)
        val location = MapLocationUseCase().execute(friendLocation)
        val alice = FriendLocalData("alice", "", FriendState.ACCEPTED, friendLocation, null)
        val bob = FriendLocalData("bob", "", FriendState.PENDING_INCOMING, friendLocation, null)
        every { mapLocationUseCase.execute(friendLocation) } returns location
        every { mapFriendUseCase.execute(any(), null) } answers {
            val friend = firstArg<FriendLocalData>()
            Friend(friend.username, friend.status, friend.state, location)
        }
        setupViewModel()
        val store = ViewModelStore().apply { put("map", viewModel) }
        try {
            viewModel.state.test {
                assertNull(awaitItem().friendLocationToShow)
                viewModel.trigger(MapViewModel.Event.ShowNotificationFriendOnMap(alice.username))
                runCurrent()
                expectNoEvents()

                viewModel.trigger(MapViewModel.Event.OnFriendsLoaded(listOf(bob, alice)))
                assertEquals(location, awaitItem().friendLocationToShow)
                viewModel.trigger(MapViewModel.Event.FriendShownOnMap(location))
                assertNull(awaitItem().friendLocationToShow)

                viewModel.trigger(MapViewModel.Event.ShowNotificationFriendOnMap(bob.username))
                runCurrent()
                expectNoEvents()
            }
        } finally {
            store.clear()
        }
    }

    private fun setupViewModel(defaultDispatcher: CoroutineDispatcher = mainDispatcherRule.testDispatcher) {
        viewModel = MapViewModel(
            locationService,
            friendsManager,
            mapLocationUseCase,
            mapFriendUseCase,
            stopSharingUseCase,
            resumeSharingUseCase,
            getPausedFriendsUseCase,
            preferencesManager,
            roadNavigationRepository,
            pointsOfInterestRepository = mockk(relaxed = true),
            defaultDispatcher = defaultDispatcher,
        )
    }

    private fun gpsFix(lat: Double, timestamp: Long) = mockk<AndroidLocation>(relaxed = true) {
        every { latitude } returns lat
        every { longitude } returns 21.0
        every { time } returns timestamp
        every { hasBearing() } returns true
        every { bearing } returns 90f
        every { hasSpeed() } returns true
        every { speed } returns 18f
    }
}
