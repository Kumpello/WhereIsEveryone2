package com.kumpello.whereiseveryone.feature.main.location

import android.Manifest
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.os.Build
import android.os.SystemClock
import androidx.core.content.ContextCompat
import com.google.android.gms.location.ActivityRecognitionClient
import com.google.android.gms.location.ActivityRecognitionResult
import com.google.android.gms.location.DetectedActivity
import com.google.android.gms.tasks.Task
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.tasks.await
import timber.log.Timber
import java.util.UUID

private const val SAMPLE_INTERVAL_MS = 60_000L
private const val MIN_CONFIDENCE = 75

internal fun Context.hasActivityRecognitionPermission(): Boolean {
    val permission = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
        Manifest.permission.ACTIVITY_RECOGNITION
    } else {
        "com.google.android.gms.permission.ACTIVITY_RECOGNITION"
    }
    return ContextCompat.checkSelfPermission(this, permission) == PackageManager.PERMISSION_GRANTED
}

internal fun ActivityRecognitionClient.observeBackgroundMotion(context: Context): Flow<BackgroundMotion> = callbackFlow {
    if (!context.hasActivityRecognitionPermission()) {
        close()
        return@callbackFlow
    }

    // Each registration owns its callback, including when an earlier request is still being removed.
    val action = "${context.packageName}.BACKGROUND_MOTION.${UUID.randomUUID()}"
    val receiver = object : BroadcastReceiver() {
        private var lastSampleElapsedMs = 0L

        override fun onReceive(context: Context, intent: Intent) {
            val result = ActivityRecognitionResult.extractResult(intent) ?: return
            val elapsedMs = result.elapsedRealtimeMillis
            val sampleAgeMs = SystemClock.elapsedRealtime() - elapsedMs
            if ((elapsedMs <= lastSampleElapsedMs) || (sampleAgeMs !in 0L..(2 * SAMPLE_INTERVAL_MS))) return

            lastSampleElapsedMs = elapsedMs
            val activity = result.mostProbableActivity
            trySend(classifyBackgroundMotion(activity.type, activity.confidence))
        }
    }

    // Play services fills in the result. Scope the mutable intent to our private receiver.
    val callback = PendingIntent.getBroadcast(
        context,
        0,
        Intent(action).setPackage(context.packageName),
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) PendingIntent.FLAG_MUTABLE else 0,
    )
    var receiverRegistered = false
    var registration: Task<Void>? = null
    try {
        ContextCompat.registerReceiver(context, receiver, IntentFilter(action), ContextCompat.RECEIVER_NOT_EXPORTED)
        receiverRegistered = true
        val task = requestActivityUpdates(SAMPLE_INTERVAL_MS, callback)
        registration = task
        task.await()
        awaitClose()
    } catch (exception: SecurityException) {
        close(exception)
    } finally {
        if (receiverRegistered) context.unregisterReceiver(receiver)
        // Awaiting the registration is cancellable, while the Play services task can finish later.
        registration?.addOnCompleteListener { result ->
            if (result.isSuccessful) removeMotionUpdates(callback)
            else callback.cancel()
        } ?: callback.cancel()
    }
}.distinctUntilChanged()

internal fun classifyBackgroundMotion(type: Int, confidence: Int): BackgroundMotion =
    if (confidence < MIN_CONFIDENCE) BackgroundMotion.Unknown else when (type) {
        DetectedActivity.STILL -> BackgroundMotion.Stationary
        DetectedActivity.WALKING, DetectedActivity.ON_FOOT, DetectedActivity.RUNNING -> BackgroundMotion.Walking
        else -> BackgroundMotion.Unknown
    }

private fun ActivityRecognitionClient.removeMotionUpdates(callback: PendingIntent) {
    try {
        removeActivityUpdates(callback).addOnCompleteListener { callback.cancel() }
    } catch (exception: SecurityException) {
        callback.cancel()
        Timber.w(exception, "Unable to remove activity recognition updates")
    }
}

internal enum class BackgroundMotion {
    Unknown,
    Stationary,
    Walking,
}
