package com.kumpello.whereiseveryone.feature.map.location

import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.location.Location
import android.location.LocationManager
import android.os.Handler
import android.os.Looper
import com.kumpello.whereiseveryone.core.model.LocationData
import com.kumpello.whereiseveryone.location.LocationService
import com.kumpello.whereiseveryone.location.LocationServiceProxy
import com.mapbox.common.Cancelable
import com.mapbox.common.location.DeviceLocationProvider
import com.mapbox.common.location.GetLocationCallback
import com.mapbox.common.location.LocationObserver
import java.util.concurrent.ConcurrentHashMap
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.android.asCoroutineDispatcher
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.launch

/** Supplies the map with service fixes without a second GPS subscription. */
internal class MapboxLocationProvider(
    private val context: Context,
    service: LocationServiceProxy,
) : DeviceLocationProvider {
    private val rawLocation = service.observeLocation()
    private val displayLocation = service.mapDisplayLocation
    private val serviceStatus = service.observeStatus()
    private val mapScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val mapObservers = ConcurrentHashMap<LocationObserver, Job>()
    private val pendingObservers = ConcurrentHashMap<PendingIntent, LocationObserver>()

    override fun getName(): String = "whereiseveryone-location-service"

    override fun addLocationObserver(observer: LocationObserver) = addLocationObserver(observer, Looper.getMainLooper())

    override fun addLocationObserver(observer: LocationObserver, looper: Looper) {
        mapObservers.remove(observer)?.cancel()
        val dispatcher = Handler(looper).asCoroutineDispatcher().immediate
        val job = mapScope.launch(dispatcher, start = CoroutineStart.LAZY) {
            combine(rawLocation, displayLocation, serviceStatus) { raw, display, status ->
                mapDisplayFix(raw?.asLocationData(), display, status, System.currentTimeMillis())
            }.distinctUntilChanged().collect { fix ->
                if (fix != null) {
                    val location = fix.asMapboxLocation()
                    observer.onLocationUpdateReceived(listOf(location))
                }
            }
        }
        mapObservers[observer] = job
        job.start()
    }

    override fun removeLocationObserver(observer: LocationObserver) {
        mapObservers.remove(observer)?.cancel()
    }

    override fun getLastLocation(callback: GetLocationCallback): Cancelable {
        val fix = mapDisplayFix(rawLocation.value?.asLocationData(), displayLocation.value, serviceStatus.value, System.currentTimeMillis())
        callback.run(fix?.asMapboxLocation())
        return Cancelable { }
    }

    override fun requestLocationUpdates(pendingIntent: PendingIntent) {
        removeLocationUpdates(pendingIntent)
        var lastTime = Long.MIN_VALUE
        val observer = LocationObserver {
            val fix = rawLocation.value ?: return@LocationObserver
            if (fix.time == lastTime) return@LocationObserver
            lastTime = fix.time
            try {
                pendingIntent.send(context, 0, Intent().putExtra(LocationManager.KEY_LOCATION_CHANGED, Location(fix)))
            } catch (_: PendingIntent.CanceledException) {
                removeLocationUpdates(pendingIntent)
            }
        }
        pendingObservers[pendingIntent] = observer
        addLocationObserver(observer)
    }

    override fun removeLocationUpdates(pendingIntent: PendingIntent) {
        pendingObservers.remove(pendingIntent)?.let(::removeLocationObserver)
    }
}

private fun Location.asLocationData() = LocationData(
    lat = latitude, lon = longitude,
    bearing = bearing.takeIf { hasBearing() },
    alt = altitude.takeIf { hasAltitude() },
    accuracy = accuracy.takeIf { hasAccuracy() },
    speed = speed.takeIf { hasSpeed() },
    lastUpdate = time,
)

private fun LocationData.asMapboxLocation(): com.mapbox.common.location.Location =
    com.mapbox.common.location.Location.Builder()
        .latitude(lat).longitude(lon).timestamp(lastUpdate)
        .bearing(bearing?.toDouble()?.takeIf { it.isFinite() })
        .altitude(alt).horizontalAccuracy(accuracy?.toDouble())
        .speed(speed?.toDouble()).source("whereiseveryone")
        .build()


internal fun mapDisplayFix(
    raw: LocationData?,
    display: LocationData?,
    status: LocationService.Status,
    now: Long,
): LocationData? = if (raw != null && display != null && status.isCarMode && status.isAppForeground &&
    now - display.lastUpdate in 0..10_000L && raw.lastUpdate - display.lastUpdate in 0..1_000L &&
    display.lat.isFinite() && display.lat in -90.0..90.0 && display.lon.isFinite() && display.lon in -180.0..180.0) {
    raw.copy(lat = display.lat, lon = display.lon)
} else raw
