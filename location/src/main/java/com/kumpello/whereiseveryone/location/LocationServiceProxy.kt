package com.kumpello.whereiseveryone.location

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.ServiceConnection
import android.location.Location
import android.os.IBinder
import com.kumpello.whereiseveryone.core.model.LocationData
import com.kumpello.whereiseveryone.main.map.presentation.LocationForegroundService
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import timber.log.Timber

/** Shares one acquisition source between the app and foreground service. */
class LocationServiceProxy(private val context: Context) : LocationService {

    @Volatile
    private var delegate: LocationServiceDelegate? = null

    private val _locationFlow = MutableStateFlow<Location?>(null)
    private val _forcedForegroundStatus = MutableStateFlow(LocationService.ForcedForegroundStatus())
    private val _isServiceRunning = MutableStateFlow(false)
    private val _status = MutableStateFlow(LocationService.Status())
    private val _mapDisplayLocation = MutableStateFlow<LocationData?>(null)
    val mapDisplayLocation = _mapDisplayLocation.asStateFlow()

    private var stopRequested = false
    private var appForeground = false

    fun registerDelegate(delegate: LocationServiceDelegate) {
        Timber.tag(TAG).d("Registering service delegate")
        this.delegate = delegate
        if (stopRequested) {
            delegate.stopService()
        } else {
            delegate.setAppForeground(appForeground)
            _isServiceRunning.value = true
        }
    }

    fun unregisterDelegate() {
        Timber.tag(TAG).d("Unregistering service delegate")
        this.delegate = null
        _mapDisplayLocation.value = null
        _isServiceRunning.value = false
        try {
            context.unbindService(connection)
        } catch (e: IllegalArgumentException) {
            Timber.tag(TAG).d(e, "Service already unbound during unregister")
        }
    }

    fun updateLocation(location: Location?) {
        _locationFlow.value = location
    }

    fun updateForcedForegroundStatus(status: LocationService.ForcedForegroundStatus) {
        _forcedForegroundStatus.value = status
    }

    fun updateStatus(status: LocationService.Status) {
        _status.value = status
        if (!status.isCarMode || !status.isAppForeground) _mapDisplayLocation.value = null
    }

    override fun startLocationService() {
        stopRequested = false
        Timber.tag(TAG).d("Starting foreground location service")
        val intent = Intent(context, LocationForegroundService::class.java)
        context.startForegroundService(intent)
        context.bindService(intent, connection, Context.BIND_AUTO_CREATE)
    }

    override fun stopLocationService() {
        stopRequested = true
        _isServiceRunning.value = false
        _mapDisplayLocation.value = null
        Timber.tag(TAG).d("Stopping foreground location service")
        delegate?.stopService()
        try {
            context.unbindService(connection)
        } catch (e: IllegalArgumentException) {
            Timber.tag(TAG).d(e, "Service already unbound during stop")
        }
        val intent = Intent(context, LocationForegroundService::class.java)
        context.stopService(intent)
    }

    override fun toggleSharing() {
        delegate?.toggleSharing()
    }

    override fun observeIsServiceRunning(): StateFlow<Boolean> {
        return _isServiceRunning.asStateFlow()
    }

    override fun changeForegroundUpdateInterval(interval: Long) {
        delegate?.changeForegroundUpdateInterval(interval)
    }

    override fun changeBackgroundUpdateInterval(interval: Long) {
        delegate?.changeBackgroundUpdateInterval(interval)
    }

    override fun observeLocation(): StateFlow<Location?> {
        return _locationFlow.asStateFlow()
    }

    override fun setAppForeground(isForeground: Boolean) {
        appForeground = isForeground
        delegate?.setAppForeground(isForeground)
    }

    override fun observeStatus(): StateFlow<LocationService.Status> = _status.asStateFlow()

    override fun setMapDisplayLocation(location: LocationData?) {
        _mapDisplayLocation.value = location
    }

    override fun setForcedForeground(durationSeconds: Long?) {
        delegate?.setForcedForeground(durationSeconds)
    }

    override fun disableForcedForeground() {
        delegate?.disableForcedForeground()
    }

    override fun observeForcedForegroundStatus(): StateFlow<LocationService.ForcedForegroundStatus> {
        return _forcedForegroundStatus.asStateFlow()
    }

    private val connection = object : ServiceConnection {
        override fun onServiceConnected(name: ComponentName?, service: IBinder?) {
            Timber.tag(TAG).d("Service bound")
            _isServiceRunning.value = delegate != null && !stopRequested
        }

        override fun onServiceDisconnected(name: ComponentName?) {
            Timber.tag(TAG).d("Service unbound")
            _isServiceRunning.value = false
        }
    }

    interface LocationServiceDelegate {
        fun changeForegroundUpdateInterval(interval: Long)
        fun changeBackgroundUpdateInterval(interval: Long)
        fun setAppForeground(isForeground: Boolean)
        fun setForcedForeground(durationSeconds: Long?)
        fun disableForcedForeground()
        fun stopService()
        fun toggleSharing()
    }

    companion object {
        private const val TAG = "LOCATION_PROXY"
    }
}
