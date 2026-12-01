package com.kumpello.whereiseveryone.main.map.presentation

import com.kumpello.whereiseveryone.feature.main.location.BackgroundMotion
import com.kumpello.whereiseveryone.feature.main.location.LocationService
import com.kumpello.whereiseveryone.feature.main.location.LocationServiceProxy
import com.kumpello.whereiseveryone.feature.main.location.LocationTelemetryTracker
import com.kumpello.whereiseveryone.feature.main.location.LocationUpload
import com.kumpello.whereiseveryone.feature.main.location.hasActivityRecognitionPermission
import com.kumpello.whereiseveryone.feature.main.location.observeBackgroundMotion
import com.kumpello.whereiseveryone.feature.main.location.sendLocationWithRetry
import com.kumpello.whereiseveryone.data.device.BatteryTelemetryMonitor
import com.kumpello.whereiseveryone.data.device.chargingStatus
import com.kumpello.whereiseveryone.data.diagnostics.DiagnosticsReporter
import com.kumpello.whereiseveryone.feature.main.location.resolveLocationUpdateType
import com.kumpello.whereiseveryone.feature.main.location.shouldAcquireLocations
import com.kumpello.whereiseveryone.feature.main.location.uploadIntervalMillis
import com.kumpello.whereiseveryone.feature.main.R
import android.Manifest
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Intent
import android.content.pm.PackageManager
import android.content.pm.ServiceInfo
import android.location.Location
import android.os.Binder
import android.os.Build
import android.os.IBinder
import android.os.Looper
import android.text.format.DateUtils
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import com.google.android.gms.location.ActivityRecognitionClient
import com.google.android.gms.location.FusedLocationProviderClient
import com.google.android.gms.location.Granularity.GRANULARITY_FINE
import com.google.android.gms.location.LocationCallback
import com.google.android.gms.location.LocationRequest
import com.google.android.gms.location.LocationResult
import com.google.android.gms.location.Priority
import com.kumpello.whereiseveryone.data.model.CodeResponse
import com.kumpello.whereiseveryone.data.repository.preferences.PreferencesKey
import com.kumpello.whereiseveryone.data.repository.preferences.PreferencesManager
import com.kumpello.whereiseveryone.feature.main.navigation.MainActivityIntentFactory
import com.kumpello.whereiseveryone.feature.main.notifications.FriendRequestNotifications
import com.kumpello.whereiseveryone.feature.main.notifications.PeopleNotificationChange
import com.kumpello.whereiseveryone.feature.main.notifications.notificationAccentColor
import com.kumpello.whereiseveryone.feature.main.notifications.peopleNotificationBuilder
import com.kumpello.whereiseveryone.feature.main.notifications.peopleNotificationChange
import com.kumpello.whereiseveryone.feature.main.notifications.setPeopleSummary
import com.kumpello.whereiseveryone.data.model.LocationData
import com.kumpello.whereiseveryone.data.repository.UserLocationRepository
import com.kumpello.whereiseveryone.feature.main.domain.manager.ProximityManager
import com.kumpello.whereiseveryone.feature.main.domain.usecase.SendLocationUseCase
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.conflate
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext
import org.koin.android.ext.android.inject
import timber.log.Timber
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Duration.Companion.seconds

class LocationForegroundService : Service(), LocationServiceProxy.LocationServiceDelegate {
    private val mainActivityIntentFactory: MainActivityIntentFactory by inject()
    private val fusedLocationClient: FusedLocationProviderClient by inject()
    private val activityRecognitionClient: ActivityRecognitionClient by inject()
    private val userLocationRepository: UserLocationRepository by inject()
    private val sendLocationUseCase: SendLocationUseCase by inject()
    private val locationServiceProxy: LocationServiceProxy by inject()
    private val proximityManager: ProximityManager by inject()
    private val preferencesManager: PreferencesManager by inject()
    private val friendRequestNotifications: FriendRequestNotifications by inject()
    private val batteryTelemetryMonitor: BatteryTelemetryMonitor by inject()
    private val diagnosticsReporter: DiagnosticsReporter by inject()

    private val locationSendChannel = Channel<LocationUpload>(
        capacity = Channel.CONFLATED
    )
    private val state = MutableStateFlow(State())

    private var activeRequest: LocationRequest? = null

    private val binder: IBinder = LocationBinder()

    private val channelID = "WhereIsEveryone_Silent"
    private val proximityChannelID = "WhereIsEveryone_Proximity"
    private val proximityNotificationID = 422
    private val job = SupervisorJob()

    private val scope = CoroutineScope(Dispatchers.Main.immediate + job)
    private var locationUpdatesJob: Job? = null
    private var locationSenderJob: Job? = null
    private var motionUpdatesJob: Job? = null
    private var backgroundMotion = BackgroundMotion.Unknown
    private var forcedForegroundTimeoutJob: Job? = null
    private val sharingMutex = Mutex()
    private var isServiceStarted = false
    private var previousNearbyFriends = emptySet<String>()
    private var proximityNotificationFriend: String? = null

    private var latestLocation: Location? = null

    private var lastSendTimestamp: Long = 0L

    override fun onCreate() {
        Timber.tag(TAG).d("LocationForegroundService onCreate")
        super.onCreate()
        locationServiceProxy.registerDelegate(this)

        scope.launch { friendRequestNotifications.observe() }

        scope.launch {
            chargingStatus().collect { charging ->
                state.update { it.copy(isCharging = charging) }
                evaluateLocationState()
            }
        }
        scope.launch {
            preferencesManager.observe(PreferencesKey.CarMode)
                .map { it == true }
                .distinctUntilChanged()
                .collect { enabled ->
                    state.update { it.copy(isCarMode = enabled) }
                    evaluateLocationState()
                }
        }

        scope.launch {
            preferencesManager.observe(PreferencesKey.LocationSharingEnabled)
                .map { it != false }
                .distinctUntilChanged()
                .catch { exception ->
                    Timber.tag(TAG).e(exception, "Unable to observe location sharing preference")
                    stopService()
                }
                .collect { enabled ->
                    state.update { it.copy(isSharingEnabled = enabled) }
                    evaluateLocationState()
                }
        }

        scope.launch {
            getLastLocation()?.let {
                if (latestLocation == null) locationServiceProxy.updateLocation(it)
            }
        }

        scope.launch {
            proximityManager.observeNearbyFriends().collect { nearbyFriends ->
                updateProximityNotification(nearbyFriends)
            }
        }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        Timber.tag(TAG).d("LocationForegroundService onStartCommand: action = %s", intent?.action)

        when (intent?.action) {
            ACTION_KILL_SERVICE -> {
                Timber.tag(TAG).d("Received stop/kill action")
                locationServiceProxy.stopLocationService()
                return START_NOT_STICKY
            }
            ACTION_TOGGLE_SHARING -> {
                startServiceInternal(startUpdates = false)
                toggleSharing()
                return START_STICKY
            }
        }

        startServiceInternal()
        return START_STICKY
    }

    override fun onTaskRemoved(rootIntent: Intent?) {
        Timber.tag(TAG).d("App removed from Recent Apps, stopping location service")
        locationServiceProxy.stopLocationService()
        super.onTaskRemoved(rootIntent)
    }

    override fun onDestroy() {
        Timber.tag(TAG).d("LocationForegroundService stopping")
        batteryTelemetryMonitor.setTrackingMode("inactive")
        isServiceStarted = false
        locationServiceProxy.unregisterDelegate()
        stopAcquisition()
        stopLocationSender()
        updateMotionRecognition(enabled = false)
        locationSendChannel.cancel()
        scope.cancel()
        getSystemService(NotificationManager::class.java).cancel(proximityNotificationID)
        super.onDestroy()
    }

    override fun onBind(intent: Intent): IBinder {
        return binder
    }

    override fun setAppForeground(isForeground: Boolean) {
        state.update { it.copy(isAppForeground = isForeground) }
        evaluateLocationState()
    }

    override fun setForcedForeground(durationSeconds: Long?) {
        forcedForegroundTimeoutJob?.cancel()
        state.update { it.copy(forcedForegroundStatus = LocationService.ForcedForegroundStatus(
            isEnabled = true,
            endTime = durationSeconds?.let { System.currentTimeMillis() + it.seconds.inWholeMilliseconds }
        )) }
        evaluateLocationState()

        durationSeconds?.let { seconds ->
            forcedForegroundTimeoutJob = scope.launch {
                delay(seconds.seconds)
                if (state.value.forcedForegroundStatus.isEnabled) {
                    disableForcedForeground()
                }
            }
        }
    }

    override fun disableForcedForeground() {
        forcedForegroundTimeoutJob?.cancel()
        forcedForegroundTimeoutJob = null
        state.update { it.copy(forcedForegroundStatus = LocationService.ForcedForegroundStatus()) }
        evaluateLocationState()
    }

    override fun stopService() {
        Timber.tag(TAG).d("stopService called")
        batteryTelemetryMonitor.setTrackingMode("inactive")
        isServiceStarted = false
        stopAcquisition()
        stopLocationSender()
        updateMotionRecognition(enabled = false)
        locationSendChannel.cancel()
        scope.cancel()
        stopForeground(STOP_FOREGROUND_REMOVE)
        stopSelf()
    }

    override fun toggleSharing() {
        scope.launch {
            try {
                sharingMutex.withLock {
                    val enabled = preferencesManager.get(PreferencesKey.LocationSharingEnabled) != false
                    preferencesManager.save(PreferencesKey.LocationSharingEnabled, !enabled)
                }
            } catch (exception: CancellationException) {
                throw exception
            } catch (exception: Exception) {
                Timber.tag(TAG).e(exception, "Unable to save location sharing preference")
            }
        }
    }

    override fun changeForegroundUpdateInterval(interval: Long) {
        state.update { it.copy(foregroundSettings = it.foregroundSettings.copy(interval = interval)) }
        evaluateLocationState()
    }

    override fun changeBackgroundUpdateInterval(interval: Long) {
        state.update { it.copy(backgroundSettings = it.backgroundSettings.copy(interval = interval)) }
        evaluateLocationState()
    }

    private fun updateProximityNotification(nearbyFriends: List<String>) {
        val current = nearbyFriends.toSet()
        val manager = getSystemService(NotificationManager::class.java)
        val isShowing = manager.activeNotifications.any { it.id == proximityNotificationID }
        val change = peopleNotificationChange(previousNearbyFriends, current, isShowing)
        val arrivals = current - previousNearbyFriends
        previousNearbyFriends = current
        when (change) {
            PeopleNotificationChange.None -> return
            PeopleNotificationChange.Cancel -> {
                proximityNotificationFriend = null
                manager.cancel(proximityNotificationID)
                return
            }
            PeopleNotificationChange.Alert, PeopleNotificationChange.Update -> Unit
        }

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) return
        if (!manager.areNotificationsEnabled()) return

        manager.createNotificationChannel(
            NotificationChannel(
                proximityChannelID,
                getString(R.string.proximity_channel_name),
                NotificationManager.IMPORTANCE_HIGH,
            )
        )

        val targetFriend = arrivals.minOrNull()
            ?: proximityNotificationFriend?.takeIf { it in current }
            ?: current.min()
        proximityNotificationFriend = targetFriend
        val names = listOf(targetFriend) + (current - targetFriend).sorted()
        val publicTitle = resources.getQuantityString(R.plurals.proximity_notification_title, names.size, names.size)
        val title = if (names.size == 1) getString(R.string.proximity_friend_nearby, names.single()) else publicTitle
        val notificationIntent = mainActivityIntentFactory.create(this)
            .setAction(MainActivityIntentFactory.ACTION_OPEN_MAP)
            .putExtra(MainActivityIntentFactory.EXTRA_FRIEND_USERNAME, targetFriend)
            .addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP)
        val pendingIntent = PendingIntent.getActivity(
            this,
            proximityNotificationID,
            notificationIntent,
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        val notification = peopleNotificationBuilder(proximityChannelID, R.drawable.ic_friends_nearby, publicTitle)
            .setContentTitle(title)
            .setContentIntent(pendingIntent)
            .addAction(R.drawable.ic_friends_nearby, getString(R.string.proximity_open_map), pendingIntent)
            .setOnlyAlertOnce(change == PeopleNotificationChange.Update)
            .apply {
                if (names.size > 1) setPeopleSummary(this@LocationForegroundService, names)
            }
            .build()

        manager.notify(proximityNotificationID, notification)
    }

    private fun startLocationSender() {
        locationSenderJob = scope.launch {
            while (isActive) {
                sendLocation(locationSendChannel.receive())
                // Keep GPS acquisition independent of network throughput. Conflation retains
                // the newest fix while a single upload is in flight, including on fast GNSS devices.
                delay(state.value.updateType.uploadIntervalMillis().milliseconds)
            }
        }
    }

    private fun startServiceInternal(startUpdates: Boolean = true) {
        if (!scope.isActive) return
        if (!checkPermissions()) {
            Timber.tag(TAG).e("Missing permissions to start LocationForegroundService")
            stopSelf()
            return
        }

        val manager = getSystemService(NotificationManager::class.java)
        createNotificationChannel(manager)

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            startForeground(420, createNotification(), ServiceInfo.FOREGROUND_SERVICE_TYPE_LOCATION)
        } else {
            startForeground(420, createNotification())
        }

        isServiceStarted = true
        if (startUpdates) {
            evaluateLocationState()
        }
    }

    private fun createNotification(): Notification {
        val notificationIntent = mainActivityIntentFactory.create(this)
        val pendingIntent = PendingIntent.getActivity(
            this,
            420, notificationIntent, PendingIntent.FLAG_IMMUTABLE
        )

        val toggleIntent = Intent(this, LocationForegroundService::class.java).apply {
            action = ACTION_TOGGLE_SHARING
        }
        val togglePendingIntent = PendingIntent.getService(
            this,
            422,
            toggleIntent,
            PendingIntent.FLAG_IMMUTABLE
        )

        val killIntent = Intent(this, LocationForegroundService::class.java).apply {
            action = ACTION_KILL_SERVICE
        }
        val killPendingIntent = PendingIntent.getService(
            this,
            421,
            killIntent,
            PendingIntent.FLAG_IMMUTABLE
        )

        val sharing = state.value
        val lastSharedAt = lastSendTimestamp
        val title = when {
            !sharing.isSharingEnabled -> R.string.notification_sharing_paused
            !sharing.isLocationUpdatesStarted || lastSharedAt == 0L -> R.string.notification_sharing_waiting
            else -> R.string.notification_sharing_active
        }
        val text = when {
            !sharing.isSharingEnabled -> getString(R.string.notification_sharing_paused_body)
            lastSharedAt == 0L -> null
            else -> {
                val flags = if (DateUtils.isToday(lastSharedAt)) {
                    DateUtils.FORMAT_SHOW_TIME
                } else {
                    DateUtils.FORMAT_SHOW_TIME or DateUtils.FORMAT_SHOW_DATE or DateUtils.FORMAT_ABBREV_MONTH
                }
                getString(R.string.notification_last_shared_at, DateUtils.formatDateTime(this, lastSharedAt, flags))
            }
        }
        val toggleAction = if (sharing.isSharingEnabled) R.string.notification_pause_sharing else R.string.resume_sharing

        return NotificationCompat.Builder(this, channelID)
            .setContentTitle(getString(title))
            .setContentText(text)
            .setSmallIcon(R.drawable.ic_share_location)
            .setColor(notificationAccentColor())
            .setCategory(NotificationCompat.CATEGORY_SERVICE)
            .setShowWhen(false)
            .setContentIntent(pendingIntent)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setSilent(true)
            .addAction(
                R.drawable.ic_share_location,
                getString(toggleAction),
                togglePendingIntent
            )
            .addAction(
                R.drawable.ic_share_location,
                getString(R.string.notification_stop_updates),
                killPendingIntent
            )
            .build()
    }

    private fun updateNotification() {
        if (!isServiceStarted) return
        val manager = getSystemService(NotificationManager::class.java)
        manager.notify(420, createNotification())
    }

    private fun checkPermissions(): Boolean {
        val backgroundPermission =
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                ContextCompat.checkSelfPermission(this, Manifest.permission.ACCESS_BACKGROUND_LOCATION)
            } else {
                PackageManager.PERMISSION_GRANTED
            }
        val fineLocationPermission = ContextCompat.checkSelfPermission(this, Manifest.permission.ACCESS_FINE_LOCATION)
        val coarseLocationPermission = ContextCompat.checkSelfPermission(this, Manifest.permission.ACCESS_COARSE_LOCATION)

        return backgroundPermission == PackageManager.PERMISSION_GRANTED ||
                fineLocationPermission == PackageManager.PERMISSION_GRANTED ||
                coarseLocationPermission == PackageManager.PERMISSION_GRANTED
    }

    private fun createNotificationChannel(notificationManager: NotificationManager) {
        val serviceChannel = NotificationChannel(
            channelID,
            getString(R.string.location_sharing),
            NotificationManager.IMPORTANCE_LOW
        )
        notificationManager.createNotificationChannel(serviceChannel)
    }

    /** Every input changes the same state; only a changed request restarts GPS acquisition. */
    private fun evaluateLocationState() {
        val snapshot = state.value
        val mode = resolveLocationUpdateType(
            appForeground = snapshot.isAppForeground,
            forcedForeground = snapshot.forcedForegroundStatus.isEnabled,
            isCharging = snapshot.isCharging,
            isCarMode = snapshot.isCarMode,
        )
        state.update { it.copy(updateType = mode) }
        locationServiceProxy.updateStatus(LocationService.Status(
            updateType = mode,
            isAppForeground = snapshot.isAppForeground,
            isCarMode = snapshot.isCarMode,
            isCharging = snapshot.isCharging,
            isSharingEnabled = snapshot.isSharingEnabled,
        ))
        locationServiceProxy.updateForcedForegroundStatus(snapshot.forcedForegroundStatus)
        val acquireLocations = isServiceStarted && scope.isActive &&
            shouldAcquireLocations(snapshot.isSharingEnabled, snapshot.isAppForeground)
        updateMotionRecognition(
            enabled = acquireLocations && mode == LocationService.UpdateType.Background &&
                hasActivityRecognitionPermission(),
        )
        val request = if (acquireLocations) {
            when (mode) {
                LocationService.UpdateType.Charging -> getChargingRequest()
                LocationService.UpdateType.CarMode -> getCarModeRequest()
                LocationService.UpdateType.Foreground -> snapshot.foregroundSettings.toLocationRequest()
                LocationService.UpdateType.Background ->
                    backgroundLocationSettings(snapshot.backgroundSettings, backgroundMotion).toLocationRequest()
            }
        } else null
        val trackingMode = when (mode) {
            LocationService.UpdateType.Charging -> "charging"
            LocationService.UpdateType.CarMode -> "car"
            LocationService.UpdateType.Foreground -> "foreground"
            LocationService.UpdateType.Background -> "background"
        }
        if (request != activeRequest || (request != null && locationUpdatesJob?.isActive != true)) {
            stopAcquisition()
            if (request != null) {
                val locationTrackingMode = if (mode == LocationService.UpdateType.Background) {
                    when (backgroundMotion) {
                        BackgroundMotion.Stationary -> "background_stationary"
                        BackgroundMotion.Walking -> "background_walking"
                        BackgroundMotion.Unknown -> trackingMode
                    }
                } else trackingMode
                startLocationUpdates(request, locationTrackingMode)
            }
        }
        if (snapshot.isSharingEnabled && locationUpdatesJob?.isActive == true) {
            if (locationSenderJob?.isActive != true) startLocationSender()
        } else stopLocationSender()
        batteryTelemetryMonitor.setTrackingMode(
            if (state.value.isLocationUpdatesStarted) trackingMode else "inactive"
        )
        updateNotification()
    }

    private fun updateMotionRecognition(enabled: Boolean) {
        if (!enabled) {
            motionUpdatesJob?.cancel()
            motionUpdatesJob = null
            backgroundMotion = BackgroundMotion.Unknown
        } else if (motionUpdatesJob == null) {
            motionUpdatesJob = scope.launch(Dispatchers.Main) {
                activityRecognitionClient.observeBackgroundMotion(this@LocationForegroundService)
                    .catch { exception ->
                        Timber.tag(TAG).w(exception, "Activity recognition unavailable")
                        emit(BackgroundMotion.Unknown)
                    }
                    .collect { motion ->
                        if (backgroundMotion != motion) {
                            backgroundMotion = motion
                            evaluateLocationState()
                        }
                    }
            }
        }
    }

    private fun startLocationUpdates(request: LocationRequest, trackingMode: String) {
        activeRequest = request
        state.update { it.copy(isLocationUpdatesStarted = true) }
        locationUpdatesJob = scope.launch(Dispatchers.Main) {
            val telemetry = if (diagnosticsReporter.isEnabled) {
                LocationTelemetryTracker(this@LocationForegroundService, diagnosticsReporter, trackingMode)
            } else null
            var telemetryTicker: Job? = null
            var registrationFailed = false
            try {
                if (telemetry != null) {
                    telemetry.start()
                    telemetryTicker = launch {
                        while (isActive) {
                            delay(15.minutes)
                            telemetry.report()
                        }
                    }
                }
                fusedLocationClient.locationUpdates(request, Looper.getMainLooper())
                    .catch { exception ->
                        registrationFailed = true
                        Timber.tag(TAG).e(exception, "Unable to receive location updates")
                    }
                    .collect { location ->
                        if (location.elapsedRealtimeNanos <= (latestLocation?.elapsedRealtimeNanos ?: -1L)) {
                            return@collect
                        }
                        val reportDue = telemetry?.recordFix(location) == true
                        latestLocation = location
                        locationServiceProxy.updateLocation(location)
                        if (state.value.isSharingEnabled) {
                            locationSendChannel.send(LocationUpload(location, isCarMode = state.value.isCarMode))
                        }
                        if (reportDue) telemetry.report()
                    }
            } finally {
                telemetryTicker?.cancel()
                // A cancelled collection must not reset a replacement collection's state.
                if (locationUpdatesJob === coroutineContext[Job]) {
                    stopAcquisition()
                    stopLocationSender()
                    updateMotionRecognition(enabled = false)
                    batteryTelemetryMonitor.setTrackingMode("inactive")
                    updateNotification()
                }
                if (telemetry != null) {
                    withContext(NonCancellable) {
                        telemetryTicker?.join()
                        telemetry.finish(registrationFailed)
                    }
                }
            }
        }
    }

    private fun stopAcquisition() {
        activeRequest = null
        val updates = locationUpdatesJob
        locationUpdatesJob = null
        updates?.cancel()
        state.update { it.copy(isLocationUpdatesStarted = false) }
    }

    private fun stopLocationSender() {
        locationSenderJob?.cancel()
        locationSenderJob = null
        locationSendChannel.tryReceive()
    }

    private suspend fun sendLocation(initialUpload: LocationUpload) {
        try {
            val fix = initialUpload.location
            // Persist paced fixes with suspend Room calls instead of blocking service teardown.
            userLocationRepository.saveLocation(LocationData(
                lat = fix.latitude,
                lon = fix.longitude,
                bearing = fix.bearing.takeIf { fix.hasBearing() },
                alt = fix.altitude.takeIf { fix.hasAltitude() },
                accuracy = fix.accuracy.takeIf { fix.hasAccuracy() },
                speed = fix.speed.takeIf { fix.hasSpeed() },
                lastUpdate = initialUpload.lastUpdate,
                isCarMode = initialUpload.isCarMode,
            ))
            val response = sendLocationWithRetry(
                initialUpload = initialUpload,
                takeLatestUpload = { locationSendChannel.tryReceive().getOrNull() }
            ) { upload ->
                val location = upload.location
                sendLocationUseCase.execute(
                    longitude = location.longitude,
                    latitude = location.latitude,
                    bearing = location.bearing.takeIf { location.hasBearing() },
                    altitude = location.altitude,
                    accuracy = location.accuracy,
                    speed = location.speed.takeIf { location.hasSpeed() },
                    lastUpdate = upload.lastUpdate,
                    isCarMode = upload.isCarMode,
                )
            }
            if (response is CodeResponse.SuccessNoContent) {
                lastSendTimestamp = System.currentTimeMillis()
                updateNotification()
            } else if (response is CodeResponse.ErrorData) {
                Timber.tag(TAG).d("Location update rejected")
            }
        } catch (exception: CancellationException) {
            throw exception
        } catch (error: Exception) {
            Timber.tag(TAG).w(error, "Unable to send location update")
        }
    }

    private fun getChargingRequest() = LocationRequest.Builder(0L)
        .setGranularity(GRANULARITY_FINE)
        .setPriority(Priority.PRIORITY_HIGH_ACCURACY)
        .setMinUpdateIntervalMillis(0L)
        .setMaxUpdateDelayMillis(0L)
        .setMaxUpdateAgeMillis(0L)
        .setWaitForAccurateLocation(false)
        .build()

    private fun getCarModeRequest() = LocationRequest.Builder(1_000L)
        .setGranularity(GRANULARITY_FINE)
        .setPriority(Priority.PRIORITY_HIGH_ACCURACY)
        .setMinUpdateIntervalMillis(1_000L)
        .setMaxUpdateDelayMillis(0L)
        .setMaxUpdateAgeMillis(0L)
        .build()

    private fun State.LocationRequestSettings.toLocationRequest() = LocationRequest.Builder(interval)
        .setGranularity(GRANULARITY_FINE)
        .setPriority(Priority.PRIORITY_HIGH_ACCURACY)
        .setWaitForAccurateLocation(true)
        .setMaxUpdateAgeMillis(maxAge)
        .setMinUpdateIntervalMillis(minInterval)
        .setMaxUpdateDelayMillis(maxDelay)
        .build()

    private suspend fun getLastLocation(): Location? {
        return userLocationRepository.getLastLocation()?.let { entity ->
            Location("fused").apply {
                latitude = entity.lat
                longitude = entity.lon
                entity.bearing?.let { bearing = it }
                entity.alt?.let { altitude = it }
                entity.accuracy?.let { accuracy = it }
                entity.speed?.let { speed = it }
                time = entity.lastUpdate
            }
        }
    }

    inner class LocationBinder : Binder() {
        val service: LocationForegroundService
            get() = this@LocationForegroundService
    }

    data class State(
        val foregroundSettings: LocationRequestSettings = LocationRequestSettings(
            interval = 5_000L,
            minInterval = 1_000L,
            maxDelay = 0L,
            maxAge = 5_000L,
        ),
        val backgroundSettings: LocationRequestSettings = LocationRequestSettings(
            interval = 300_000L,
            minInterval = 150_000L,
            maxDelay = 900_000L,
            maxAge = 150_000L
        ),
        val isLocationUpdatesStarted: Boolean = false,
        val isSharingEnabled: Boolean = false,
        val isCharging: Boolean = false,
        val isCarMode: Boolean = false,
        val isAppForeground: Boolean = true,
        val forcedForegroundStatus: LocationService.ForcedForegroundStatus = LocationService.ForcedForegroundStatus(),
        val updateType: LocationService.UpdateType = LocationService.UpdateType.Foreground
    ) {
        data class LocationRequestSettings(
            val minInterval: Long,
            val maxAge: Long,
            val maxDelay: Long,
            val interval: Long,
        )
    }

    companion object {
        private const val TAG = "LOCATION_SERVICE"
        const val ACTION_TOGGLE_SHARING = "TOGGLE_SHARING"
        const val ACTION_KILL_SERVICE = "KILL_LOCATION_SERVICE"
    }

}

internal fun backgroundLocationSettings(
    fallback: LocationForegroundService.State.LocationRequestSettings,
    motion: BackgroundMotion,
): LocationForegroundService.State.LocationRequestSettings = when (motion) {
    BackgroundMotion.Stationary -> fallback.copy(
        interval = 750_000L,
        minInterval = 600_000L,
        maxDelay = 0L,
    )
    BackgroundMotion.Walking -> fallback.copy(
        interval = 150_000L,
        minInterval = 120_000L,
        maxDelay = 0L,
        maxAge = 75_000L,
    )
    BackgroundMotion.Unknown -> fallback
}

internal fun FusedLocationProviderClient.locationUpdates(
    request: LocationRequest,
    looper: Looper
): Flow<Location> = callbackFlow {
    val callback = object : LocationCallback() {
        override fun onLocationResult(result: LocationResult) {
            result.lastLocation?.let { trySend(it) }
        }
    }

    try {
        requestLocationUpdates(request, callback, looper).await()
        awaitClose()
    } catch (exception: SecurityException) {
        close(exception)
    } finally {
        removeLocationUpdates(callback)
    }
}.conflate()
