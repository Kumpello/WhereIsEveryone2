package com.kumpello.whereiseveryone.feature.main.location

import android.Manifest
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.location.GnssStatus
import android.location.LocationManager
import android.os.BatteryManager
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import androidx.annotation.MainThread
import androidx.core.content.ContextCompat
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** Measures device-wide resources while a diagnostics window is active. Calls are serialized on Main. */
internal class TrackingResourceMetrics(context: Context) {
    private val context = context.applicationContext
    private val locationManager = platformCall { this.context.getSystemService(LocationManager::class.java) }
    private var generation = 0L
    private var started = false
    private var receiverRegistered = false

    private var gnssCallback: GnssStatus.Callback? = null
    private var gnssStateKnown = false
    private var gnssWindowHasBaseline = false
    private var gnssStartedAtMs: Long? = null
    private var gnssCompletedMs = 0L

    private var powerConnections = 0L
    private var energyBaselinePowerConnections = 0L
    private var energyBaselineNwh: Long? = null

    private val resourceReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            if (!started) return
            when (intent.action) {
                Intent.ACTION_POWER_CONNECTED -> powerConnections++
                LocationManager.PROVIDERS_CHANGED_ACTION -> resetGnssCoverage()
            }
        }
    }

    @MainThread
    suspend fun start() {
        if (started) return
        started = true
        val currentGeneration = ++generation
        try {
            val filter = IntentFilter(Intent.ACTION_POWER_CONNECTED).apply {
                addAction(LocationManager.PROVIDERS_CHANGED_ACTION)
            }
            receiverRegistered = platformCall {
                ContextCompat.registerReceiver(context, resourceReceiver, filter, ContextCompat.RECEIVER_NOT_EXPORTED)
                true
            } == true
            if (!receiverRegistered) return

            registerGnssCallback()
            val beforeRead = powerConnections
            val remainingEnergy = readBatteryEnergy()
            if (generation == currentGeneration && beforeRead == powerConnections) {
                energyBaselineNwh = remainingEnergy
                energyBaselinePowerConnections = beforeRead
            }
        } catch (exception: CancellationException) {
            if (generation == currentGeneration) stop()
            throw exception
        }
    }

    @MainThread
    suspend fun sample(durationMs: Long): TrackingResourceSample {
        if (!started || !receiverRegistered) return TrackingResourceSample()
        val currentGeneration = generation
        val gnssActiveMs = sampleGnss(durationMs)
        val previousEnergy = energyBaselineNwh
        val beforeRead = powerConnections
        val remainingEnergy = readBatteryEnergy()
        if (generation != currentGeneration) return TrackingResourceSample()

        val energyConsumedNwh = if (
            energyBaselinePowerConnections == beforeRead &&
            beforeRead == powerConnections &&
            previousEnergy != null &&
            remainingEnergy != null &&
            remainingEnergy <= previousEnergy
        ) {
            previousEnergy - remainingEnergy
        } else null
        energyBaselinePowerConnections = powerConnections
        energyBaselineNwh = remainingEnergy.takeIf { beforeRead == powerConnections }
        return TrackingResourceSample(gnssActiveMs, energyConsumedNwh)
    }

    @MainThread
    fun stop() {
        if (!started) return
        started = false
        generation++
        val callback = gnssCallback
        gnssCallback = null
        if (callback != null) platformCall { locationManager?.unregisterGnssStatusCallback(callback) }
        if (receiverRegistered) {
            receiverRegistered = false
            platformCall { context.unregisterReceiver(resourceReceiver) }
        }
        resetGnssCoverage()
        powerConnections = 0L
        energyBaselinePowerConnections = 0L
        energyBaselineNwh = null
    }

    // Android 9 and 10 require the Handler overload for callback dispatch.
    @Suppress("DEPRECATION")
    private fun registerGnssCallback() {
        val manager = locationManager ?: return
        val callback = object : GnssStatus.Callback() {
            override fun onStarted() {
                if (gnssCallback !== this) return
                gnssStateKnown = true
                if (gnssStartedAtMs == null) gnssStartedAtMs = SystemClock.elapsedRealtime()
            }

            override fun onStopped() {
                if (gnssCallback !== this) return
                gnssStateKnown = true
                gnssStartedAtMs?.let { startedAtMs ->
                    gnssCompletedMs += SystemClock.elapsedRealtime() - startedAtMs
                }
                gnssStartedAtMs = null
            }
        }

        val registered = platformCall {
            if (ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_FINE_LOCATION) !=
                PackageManager.PERMISSION_GRANTED
            ) return@platformCall false

            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                manager.registerGnssStatusCallback(context.mainExecutor, callback)
            } else {
                manager.registerGnssStatusCallback(callback, Handler(Looper.getMainLooper()))
            }
        } == true
        gnssCallback = callback.takeIf { registered }
    }

    private fun sampleGnss(durationMs: Long): Long? {
        val canObserveGnss = gnssCallback != null && platformCall {
            ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_FINE_LOCATION) ==
                PackageManager.PERMISSION_GRANTED &&
                locationManager?.isProviderEnabled(LocationManager.GPS_PROVIDER) == true
        } == true
        if (!canObserveGnss) {
            resetGnssCoverage()
            return null
        }

        val now = SystemClock.elapsedRealtime()
        val ongoingMs = gnssStartedAtMs?.let { now - it } ?: 0L
        // The first observed transition establishes a baseline for the next window.
        val activeMs = if (gnssWindowHasBaseline) {
            (gnssCompletedMs + ongoingMs).coerceIn(0L, durationMs.coerceAtLeast(0L))
        } else null
        gnssWindowHasBaseline = gnssStateKnown
        gnssStartedAtMs = gnssStartedAtMs?.let { now }
        gnssCompletedMs = 0L
        return activeMs
    }

    private fun resetGnssCoverage() {
        gnssStateKnown = false
        gnssWindowHasBaseline = false
        gnssStartedAtMs = null
        gnssCompletedMs = 0L
    }

    private suspend fun readBatteryEnergy(): Long? = withContext(Dispatchers.IO) {
        platformCall {
            val batteryState = context.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
            if (batteryState?.getIntExtra(BatteryManager.EXTRA_PLUGGED, -1) != 0) return@platformCall null
            context.getSystemService(BatteryManager::class.java)
                ?.getLongProperty(BatteryManager.BATTERY_PROPERTY_ENERGY_COUNTER)
                ?.takeIf { it >= 0L }
        }
    }

    // The diagnostic APIs may fail on devices without working providers or counters.
    private inline fun <T> platformCall(block: () -> T): T? = try {
        block()
    } catch (exception: CancellationException) {
        throw exception
    } catch (_: Exception) {
        null
    }
}

internal data class TrackingResourceSample(
    val gnssActiveMs: Long? = null,
    val energyConsumedNwh: Long? = null,
)
