package com.kumpello.whereiseveryone.data.diagnostics

import com.squareup.moshi.Json
import com.squareup.moshi.JsonClass

@JsonClass(generateAdapter = true)
internal data class TelemetryEvent(
    @Json(name = "event_id") val eventId: String,
    @Json(name = "occurred_at") val occurredAt: Long,
    val type: String,
    @Json(name = "app_version") val appVersion: String,
    @Json(name = "tracking_mode") val trackingMode: String,
    val component: String,
    val message: String? = null,
    @Json(name = "error_type") val errorType: String? = null,
    @Json(name = "stack_trace") val stackTrace: String? = null,
    val battery: BatteryTelemetry? = null,
    val location: LocationTelemetry? = null,
)

@JsonClass(generateAdapter = true)
data class BatteryTelemetry(
    @Json(name = "duration_ms") val durationMs: Long,
    @Json(name = "start_level_percent") val startLevelPercent: Int,
    @Json(name = "end_level_percent") val endLevelPercent: Int,
    val charging: Boolean,
    @Json(name = "start_charge_uah") val startChargeUah: Long? = null,
    @Json(name = "end_charge_uah") val endChargeUah: Long? = null,
)

/** Aggregate request timing and quality counters without individual fixes. */
@JsonClass(generateAdapter = true)
data class LocationTelemetry(
    @Json(name = "duration_ms") val durationMs: Long,
    val acquisitions: Int = 0,
    @Json(name = "unsuccessful_acquisitions") val unsuccessfulAcquisitions: Int = 0,
    @Json(name = "latency_sample_count") val latencySampleCount: Int = 0,
    @Json(name = "average_acquisition_latency_ms") val averageAcquisitionLatencyMs: Long? = null,
    @Json(name = "p95_acquisition_latency_ms") val p95AcquisitionLatencyMs: Long? = null,
    @Json(name = "accuracy_sample_count") val accuracySampleCount: Int = 0,
    @Json(name = "average_accuracy_meters") val averageAccuracyMeters: Double? = null,
    @Json(name = "p95_accuracy_meters") val p95AccuracyMeters: Double? = null,
    @Json(name = "fixes_within_20_meters") val fixesWithin20Meters: Int = 0,
    @Json(name = "interval_sample_count") val intervalSampleCount: Int = 0,
    @Json(name = "average_delivery_interval_ms") val averageDeliveryIntervalMs: Long? = null,
    @Json(name = "p95_delivery_interval_ms") val p95DeliveryIntervalMs: Long? = null,
    @Json(name = "gnss_active_ms") val gnssActiveMs: Long? = null,
    @Json(name = "energy_consumed_nwh") val energyConsumedNwh: Long? = null,
    @Json(name = "cpu_wake_lock_ms") val cpuWakeLockMs: Long? = null,
)

@JsonClass(generateAdapter = true)
internal data class TelemetryBatch(val events: List<TelemetryEvent>)

@JsonClass(generateAdapter = true)
internal data class TelemetrySession(@Json(name = "ID") val ownerId: String? = null)

@JsonClass(generateAdapter = true)
internal data class PendingCrash(val event: TelemetryEvent, val ownerId: String? = null)
