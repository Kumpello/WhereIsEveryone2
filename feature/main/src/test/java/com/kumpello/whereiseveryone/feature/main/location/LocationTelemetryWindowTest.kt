package com.kumpello.whereiseveryone.feature.main.location

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class LocationTelemetryWindowTest {
    @Test
    fun `reports request latency accuracy percentiles and delivered fix spacing`() {
        val window = LocationTelemetryWindow(requestStartedAtMs = 1_000L)
        repeat(20) { index ->
            window.recordFix(receivedAtMs = 1_500L + index * 100, accuracyMeters = (index + 10).toDouble())
        }

        val sample = requireNotNull(window.takeSample(4_000L))
        assertEquals(3_000L, sample.durationMs)
        assertEquals(1, sample.acquisitions)
        assertEquals(0, sample.unsuccessfulAcquisitions)
        assertEquals(1, sample.latencySampleCount)
        assertEquals(500L, sample.averageAcquisitionLatencyMs)
        assertEquals(500L, sample.p95AcquisitionLatencyMs)
        assertEquals(20, sample.accuracySampleCount)
        assertEquals(19.5, requireNotNull(sample.averageAccuracyMeters), 0.0)
        assertEquals(28.0, requireNotNull(sample.p95AccuracyMeters), 0.0)
        assertEquals(11, sample.fixesWithin20Meters)
        assertEquals(19, sample.intervalSampleCount)
        assertEquals(100L, sample.averageDeliveryIntervalMs)
        assertEquals(100L, sample.p95DeliveryIntervalMs)
    }

    @Test
    fun `delivery intervals span report windows without comparing across different requests`() {
        val window = LocationTelemetryWindow(requestStartedAtMs = 1_000L)
        window.recordFix(receivedAtMs = 3_000L, accuracyMeters = 18.0)
        window.takeSample(5_000L)

        window.recordFix(receivedAtMs = 6_000L, accuracyMeters = Double.NaN)
        val sample = requireNotNull(window.takeSample(7_000L))
        assertEquals(0, sample.acquisitions)
        assertEquals(0, sample.accuracySampleCount)
        assertEquals(0, sample.fixesWithin20Meters)
        assertNull(sample.p95AccuracyMeters)
        assertEquals(1, sample.intervalSampleCount)
        assertEquals(3_000L, sample.averageDeliveryIntervalMs)
    }

    @Test
    fun `startup failures and deadline misses count once while short cancellations have no outcome`() {
        val interrupted = LocationTelemetryWindow(requestStartedAtMs = 1_000L)
        val early = requireNotNull(interrupted.takeSample(2_000L))
        assertEquals(0, early.acquisitions)
        assertEquals(0, early.unsuccessfulAcquisitions)

        val timeout = requireNotNull(interrupted.takeSample(61_000L))
        assertEquals(1, timeout.acquisitions)
        assertEquals(1, timeout.unsuccessfulAcquisitions)
        assertNull(timeout.averageAcquisitionLatencyMs)
        interrupted.recordFix(receivedAtMs = 63_000L, accuracyMeters = 20.0)
        val lateFix = requireNotNull(interrupted.takeSample(64_000L))
        assertEquals(0, lateFix.acquisitions)
        assertEquals(1, lateFix.fixesWithin20Meters)

        val failed = LocationTelemetryWindow(requestStartedAtMs = 1_000L)
        assertEquals(1, failed.takeSample(nowMs = 1_000L, registrationFailed = true)?.unsuccessfulAcquisitions)
        assertEquals(0, failed.takeSample(nowMs = 2_000L)?.unsuccessfulAcquisitions)
    }
}
