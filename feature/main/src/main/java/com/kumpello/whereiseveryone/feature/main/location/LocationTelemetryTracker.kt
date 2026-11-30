package com.kumpello.whereiseveryone.feature.main.location

import android.content.Context
import android.location.Location
import android.os.SystemClock
import com.kumpello.whereiseveryone.data.diagnostics.DiagnosticsReporter
import com.kumpello.whereiseveryone.data.diagnostics.LocationTelemetry
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

private const val FIRST_FIX_TIMEOUT_MS = 60_000L
private const val MAX_WINDOW_SAMPLES = 2_048
private const val TARGET_ACCURACY_METERS = 20.0

/** One tracker per fused location request. Its caller confines fix and resource events to Main. */
internal class LocationTelemetryTracker(
    context: Context,
    private val reporter: DiagnosticsReporter,
    private val trackingMode: String,
) {
    private val resources = TrackingResourceMetrics(context)
    private val reportMutex = Mutex()
    private var window: LocationTelemetryWindow? = null

    suspend fun start() {
        resources.start()
        window = LocationTelemetryWindow(SystemClock.elapsedRealtime())
    }

    fun recordFix(location: Location): Boolean {
        val receivedAt = SystemClock.elapsedRealtime()
        val accuracyMeters = if (location.hasAccuracy()) location.accuracy.toDouble() else null
        return window?.recordFix(receivedAt, accuracyMeters) == true
    }

    suspend fun report(registrationFailed: Boolean = false) {
        reportMutex.withLock {
            val metrics = window?.takeSample(SystemClock.elapsedRealtime(), registrationFailed) ?: return
            // Once the observations are drained, complete the resource sample and enqueue it.
            withContext(NonCancellable) {
                val (gnssActiveMs, energyConsumedNwh) = resources.sample(metrics.durationMs)
                reporter.reportLocation(
                    metrics.copy(
                        gnssActiveMs = gnssActiveMs,
                        energyConsumedNwh = energyConsumedNwh,
                    ),
                    trackingMode,
                )
            }
        }
    }

    suspend fun finish(registrationFailed: Boolean) {
        try {
            report(registrationFailed)
        } finally {
            resources.stop()
        }
    }
}

internal class LocationTelemetryWindow(private val requestStartedAtMs: Long) {
    private var windowStartedAtMs = requestStartedAtMs
    private var previousFixAtMs: Long? = null
    private var initialAcquisitionResolved = false
    private var latencyMs: Long? = null
    private var unsuccessfulAcquisitions = 0
    private val accuracy = ArrayList<Double>()
    private val deliveryIntervals = ArrayList<Long>()
    private var fixesWithin20Meters = 0

    fun recordFix(receivedAtMs: Long, accuracyMeters: Double?): Boolean {
        if (!initialAcquisitionResolved) {
            initialAcquisitionResolved = true
            val elapsedMs = receivedAtMs - requestStartedAtMs
            if (elapsedMs < FIRST_FIX_TIMEOUT_MS) latencyMs = elapsedMs
            else unsuccessfulAcquisitions = 1
        }

        previousFixAtMs?.let { deliveryIntervals.add(receivedAtMs - it) }
        previousFixAtMs = receivedAtMs
        if (accuracyMeters != null && accuracyMeters.isFinite() && (accuracyMeters >= 0)) {
            accuracy.add(accuracyMeters)
            if (accuracyMeters <= TARGET_ACCURACY_METERS) fixesWithin20Meters++
        }
        return accuracy.size >= MAX_WINDOW_SAMPLES || deliveryIntervals.size >= MAX_WINDOW_SAMPLES
    }

    fun takeSample(nowMs: Long, registrationFailed: Boolean = false): LocationTelemetry? {
        if (!initialAcquisitionResolved && (registrationFailed || nowMs - requestStartedAtMs >= FIRST_FIX_TIMEOUT_MS)) {
            initialAcquisitionResolved = true
            unsuccessfulAcquisitions = 1
        }
        val latency = latencyMs
        val successes = if (latency == null) 0 else 1
        val durationMs = nowMs - windowStartedAtMs
        if (durationMs <= 0 && successes + unsuccessfulAcquisitions == 0 &&
            accuracy.isEmpty() && deliveryIntervals.isEmpty()
        ) return null

        val sample = LocationTelemetry(
            durationMs = durationMs.coerceAtLeast(1L),
            acquisitions = successes + unsuccessfulAcquisitions,
            unsuccessfulAcquisitions = unsuccessfulAcquisitions,
            latencySampleCount = successes,
            averageAcquisitionLatencyMs = latency,
            p95AcquisitionLatencyMs = latency,
            accuracySampleCount = accuracy.size,
            averageAccuracyMeters = accuracy.takeIf { it.isNotEmpty() }?.average(),
            p95AccuracyMeters = accuracy.percentile95(),
            fixesWithin20Meters = fixesWithin20Meters,
            intervalSampleCount = deliveryIntervals.size,
            averageDeliveryIntervalMs = deliveryIntervals.takeIf { it.isNotEmpty() }?.let { it.sum() / it.size },
            p95DeliveryIntervalMs = deliveryIntervals.percentile95(),
        )

        windowStartedAtMs = nowMs
        latencyMs = null
        unsuccessfulAcquisitions = 0
        accuracy.clear()
        deliveryIntervals.clear()
        fixesWithin20Meters = 0
        return sample
    }

    private fun <T : Comparable<T>> List<T>.percentile95(): T? {
        if (isEmpty()) return null
        val index = (size * 95 + 99) / 100 - 1
        return sorted()[index]
    }
}
