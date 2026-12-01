package com.kumpello.whereiseveryone.main

import android.Manifest.permission.ACCESS_BACKGROUND_LOCATION
import android.content.Intent
import android.content.pm.PackageManager
import android.nfc.NfcAdapter
import android.os.Build
import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.ActivityResultLauncher
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.core.content.ContextCompat
import androidx.lifecycle.lifecycleScope
import androidx.navigation.NavHostController
import androidx.navigation.NavDestination.Companion.hasRoute
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.toRoute
import com.kumpello.whereiseveryone.authentication.AuthenticationActivity
import com.kumpello.whereiseveryone.BuildConfig
import com.kumpello.whereiseveryone.data.repository.preferences.PreferencesKey
import com.kumpello.whereiseveryone.data.repository.preferences.PreferencesManager
import com.kumpello.whereiseveryone.data.restore.RestoreCredentialsManager
import com.kumpello.whereiseveryone.core.util.isAddFriendDeepLink
import com.kumpello.whereiseveryone.core.ui.theme.WhereIsEveryoneTheme
import com.kumpello.whereiseveryone.feature.main.navigation.MainRoute
import com.kumpello.whereiseveryone.feature.main.navigation.MainActivityIntentFactory
import com.kumpello.whereiseveryone.feature.main.notifications.FriendRequestNotifications
import com.kumpello.whereiseveryone.data.model.FriendState
import com.kumpello.whereiseveryone.data.repository.FriendsStateRepository
import com.kumpello.whereiseveryone.feature.main.ui.friends.AddFriendViewModel
import com.kumpello.whereiseveryone.feature.main.ui.friends.FriendsScreen
import com.kumpello.whereiseveryone.feature.main.location.LocationService
import com.kumpello.whereiseveryone.feature.main.ui.map.MapScreenViewModel
import com.kumpello.whereiseveryone.feature.main.ui.map.MapScreen
import com.kumpello.whereiseveryone.feature.main.ui.map.MapViewModel
import com.kumpello.whereiseveryone.feature.main.ui.settings.SettingsViewModel
import com.kumpello.whereiseveryone.feature.main.ui.settings.SettingsScreen
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.repeatOnLifecycle
import kotlinx.coroutines.launch
import org.koin.android.ext.android.inject
import org.koin.androidx.viewmodel.ext.android.viewModel
import org.koin.compose.viewmodel.koinViewModel
import timber.log.Timber

class MainActivity : ComponentActivity() {

    private val mapScreenViewModel: MapScreenViewModel by viewModel()
    private val addFriendViewModel: AddFriendViewModel by viewModel()
    private val settingsViewModel: SettingsViewModel by viewModel()

    private val preferencesManager: PreferencesManager by inject()
    private val restoreCredentialsManager: RestoreCredentialsManager by inject()
    private val locationService: LocationService by inject()
    private val friendsManager: FriendsStateRepository by inject()
    private val friendRequestNotifications: FriendRequestNotifications by inject()

    private lateinit var permissionsLauncher: ActivityResultLauncher<Array<String>>

    private var nfcAdapter: NfcAdapter? = null

    private var navController: NavHostController? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        enableEdgeToEdge()

        lifecycleScope.launch {
            repeatOnLifecycle(Lifecycle.State.STARTED) {
                friendRequestNotifications.observe()
            }
        }

        lifecycleScope.launch {
            val token = preferencesManager.get(PreferencesKey.AuthToken)
            if (token.isNullOrEmpty()) {
                Timber.tag(TAG).d("No auth token found, redirecting to AuthenticationActivity")
                navigateToAuthentication()
                return@launch
            }
            restoreCredentialsManager.createIfNeeded()
        }

        lifecycleScope.launch {
            repeatOnLifecycle(Lifecycle.State.STARTED) {
                preferencesManager.observe(PreferencesKey.AuthToken).collect { token ->
                    if (token.isNullOrBlank() && !isFinishing) {
                        locationService.stopLocationService()
                        navigateToAuthentication()
                    }
                }
            }
        }

        nfcAdapter = NfcAdapter.getDefaultAdapter(this)
        if (nfcAdapter == null) {
            Timber.tag(TAG).d("NFC is not available on this device")
        }

        permissionsLauncher = getPermissionsLauncher()
        // Initialize permissions
        mapScreenViewModel.trigger(MapScreenViewModel.Event.SetPermissions(mapScreenViewModel.getPermissions(this)))

        setContent {
            WhereIsEveryoneTheme {
                Surface(
                    modifier = Modifier.fillMaxSize(),
                    color = MaterialTheme.colorScheme.background
                ) {
                    MainScreen()
                }
            }
        }

        handleIntent(intent)

        lifecycleScope.launch {
            repeatOnLifecycle(Lifecycle.State.STARTED) {
                addFriendViewModel.action.collect { action ->
                    when (action) {
                        is AddFriendViewModel.Action.NotifyFriendAdded -> {
                            navController?.let { controller ->
                                if (controller.currentDestination?.hasRoute<MainRoute.Map>() == false) {
                                    controller.popBackStack(MainRoute.Map, inclusive = false)
                                }
                            }
                        }

                        is AddFriendViewModel.Action.Toast -> {
                            Toast.makeText(
                                this@MainActivity,
                                getString(action.id),
                                Toast.LENGTH_SHORT
                            ).show()
                        }

                        AddFriendViewModel.Action.OpenQrScanner -> Unit
                    }
                }
            }
        }

        lifecycleScope.launch {
            repeatOnLifecycle(Lifecycle.State.STARTED) {
                mapScreenViewModel.action.collect { action ->
                    when (action) {
                        is MapScreenViewModel.Action.ShowPermissionSettings -> requestPermissionsOrStart(
                            permissionsLauncher,
                            action.permissions
                        ) {
                            lifecycleScope.launch {
                                val isEnabled = preferencesManager.get(PreferencesKey.LocationSharingEnabled) ?: true
                                if (isEnabled) {
                                    locationService.startLocationService()
                                }
                            }
                        }

                        else -> Unit
                    }
                }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleIntent(intent)
    }

    override fun onStart() {
        super.onStart()
        locationService.setAppForeground(true)
        if (!mapScreenViewModel.state.value.permissions.containsValue(false)) {
            // The service also supplies local map fixes when sharing is paused.
            locationService.startLocationService()
        }
    }

    override fun onStop() {
        super.onStop()
        locationService.setAppForeground(false)
    }

    private fun navigateToAuthentication() {
        if (isFinishing) return
        friendsManager.cancel()
        friendRequestNotifications.clear()
        startActivity(Intent(this, AuthenticationActivity::class.java).apply { data = intent.data })
        finish()
    }

    private fun handleIntent(intent: Intent?) {
        intent ?: return
        Timber.tag(TAG).d("Handling intent")
        val destination = when (intent.action) {
            MainActivityIntentFactory.ACTION_OPEN_MAP -> MapScreenViewModel.NotificationDestination.Map(
                intent.getStringExtra(MainActivityIntentFactory.EXTRA_FRIEND_USERNAME)?.takeIf { it.isNotBlank() },
            )
            MainActivityIntentFactory.ACTION_OPEN_FRIEND_REQUESTS -> MapScreenViewModel.NotificationDestination.IncomingFriendRequests
            else -> null
        }
        if (destination != null) {
            intent.action = null
            mapScreenViewModel.trigger(MapScreenViewModel.Event.OpenNotificationDestination(destination))
            return
        }
        intent.data?.let { uri ->
            Timber.tag(TAG).d("Intent contains a URI")
            if (uri.isAddFriendDeepLink()) {
                Timber.tag(TAG).d("Handling add-friend link")
                addFriendViewModel.trigger(AddFriendViewModel.Event.OnUriReceived(uri))
            }
        }
    }

    private fun getPermissionsLauncher(): ActivityResultLauncher<Array<String>> {
        return registerForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { permissionsResult ->
            if (!permissionsResult.containsValue(false)) {
                locationService.startLocationService()
                requestBackgroundPermissionIfNeeded(permissionsLauncher)
            } else {
                //TODO: Action when user deny permissions
            }
            mapScreenViewModel.trigger(MapScreenViewModel.Event.SetPermissions(mapScreenViewModel.getPermissions(this)))
        }
    }

    private fun requestPermissionsOrStart(
        permissionLauncher: ActivityResultLauncher<Array<String>>,
        permissions: Map<String, Boolean>,
        onAllPermissionsGranted: () -> Unit
    ) {
        val neededPermissions = permissions
            .filter { (permission, granted) ->
                val isBackground = Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q && permission == ACCESS_BACKGROUND_LOCATION
                !granted && !isBackground
            }
            .keys
        if (neededPermissions.isNotEmpty()) {
            permissionLauncher.launch(neededPermissions.toTypedArray())
        } else {
            onAllPermissionsGranted()
        }
    }

    private fun requestBackgroundPermissionIfNeeded(permissionLauncher: ActivityResultLauncher<Array<String>>) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q && shouldRequestBackgroundPermission()) {
            permissionLauncher.launch(arrayOf(ACCESS_BACKGROUND_LOCATION))
        }
    }

    private fun shouldRequestBackgroundPermission(): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            ContextCompat.checkSelfPermission(
                this,
                ACCESS_BACKGROUND_LOCATION
            ) != PackageManager.PERMISSION_GRANTED
        } else {
            false
        }
    }

    @Composable
    private fun MainScreen() {
        val addFriendState by addFriendViewModel.state.collectAsStateWithLifecycle()
        val mapScreenState by mapScreenViewModel.state.collectAsStateWithLifecycle()
        val controller = rememberNavController()
        val transitions by rememberUpdatedState(rememberMapNavigationTransitions())
        val screenShape by rememberUpdatedState(rememberDisplayCornerShape())
        navController = controller
        val notificationDestination = mapScreenState.pendingNotificationDestination
        val currentEntry by controller.currentBackStackEntryAsState()
        if (notificationDestination != null && currentEntry != null) {
            val mapEntry = remember(currentEntry) { controller.getBackStackEntry(MainRoute.Map) }
            val mapViewModel = koinViewModel<MapViewModel>(viewModelStoreOwner = mapEntry)
            LaunchedEffect(notificationDestination) {
                controller.popBackStack(MainRoute.Map, inclusive = false)
                when (notificationDestination) {
                    is MapScreenViewModel.NotificationDestination.Map -> {
                        notificationDestination.friendUsername?.let { username ->
                            mapViewModel.trigger(MapViewModel.Event.ShowNotificationFriendOnMap(username))
                        }
                    }
                    MapScreenViewModel.NotificationDestination.IncomingFriendRequests -> {
                        controller.navigate(MainRoute.Friends(showIncomingRequests = true))
                    }
                }
                mapScreenViewModel.trigger(MapScreenViewModel.Event.NotificationDestinationOpened(notificationDestination))
            }
        }
        LaunchedEffect(addFriendState.pendingLinkedFriend) {
            if (addFriendState.pendingLinkedFriend != null &&
                controller.currentDestination?.hasRoute<MainRoute.Friends>() != true
            ) {
                controller.navigate(MainRoute.Friends()) {
                    launchSingleTop = true
                }
            }
        }
        NavHost(
            navController = controller,
            startDestination = MainRoute.Map,
            modifier = Modifier.fillMaxSize().onGloballyPositioned {
                transitions.updateBounds(it.boundsInRoot())
            },
            enterTransition = { transitions.enter(targetState.destination) },
            exitTransition = { transitions.exit(initialState.destination) },
            popEnterTransition = { transitions.enter(targetState.destination) },
            popExitTransition = { transitions.exit(initialState.destination) },
            predictivePopEnterTransition = { transitions.enter(targetState.destination) },
            predictivePopExitTransition = { transitions.exit(initialState.destination) }
        ) {
            composable<MainRoute.Map> { entry ->
                MapScreen(
                    navController = controller,
                    screenViewModel = mapScreenViewModel,
                    mapViewModel = koinViewModel(viewModelStoreOwner = entry),
                    onNavigationIconPositioned = { route, center ->
                        transitions.updateIconCenter(route, center)
                    }
                )
            }
            composable<MainRoute.Friends> { entry ->
                val route = entry.toRoute<MainRoute.Friends>()
                val mapEntry = remember(entry) { controller.getBackStackEntry(MainRoute.Map) }
                val mapViewModel = koinViewModel<MapViewModel>(viewModelStoreOwner = mapEntry)
                Box(modifier = Modifier.fillMaxSize().clip(screenShape)) {
                    FriendsScreen(
                        navController = controller,
                        initialCategory = if (route.showIncomingRequests) FriendState.PENDING_INCOMING else FriendState.ACCEPTED,
                        friendsViewModel = koinViewModel(viewModelStoreOwner = entry),
                        addFriendViewModel = addFriendViewModel,
                        onShowOnMap = { friend ->
                            mapViewModel.trigger(MapViewModel.Event.ShowFriendOnMap(friend))
                            controller.popBackStack(MainRoute.Map, inclusive = false)
                        },
                    )
                }
            }
            composable<MainRoute.Settings> {
                Box(modifier = Modifier.fillMaxSize().clip(screenShape)) {
                    SettingsScreen(
                        navController = controller,
                        versionName = BuildConfig.VERSION_NAME,
                        onLoggedOut = {
                            navigateToAuthentication()
                        },
                        viewModel = settingsViewModel
                    )
                }
            }
        }
    }

    companion object {
        private const val TAG = "MAIN_ACTIVITY"
    }
}
