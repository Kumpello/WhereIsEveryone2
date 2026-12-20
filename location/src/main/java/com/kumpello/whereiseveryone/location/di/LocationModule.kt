package com.kumpello.whereiseveryone.location.di

import com.google.android.gms.location.ActivityRecognition
import com.google.android.gms.location.ActivityRecognitionClient
import com.google.android.gms.location.FusedLocationProviderClient
import com.google.android.gms.location.LocationServices
import com.kumpello.whereiseveryone.location.LocationService
import com.kumpello.whereiseveryone.location.LocationServiceProxy
import com.kumpello.whereiseveryone.location.notifications.FriendRequestNotifications
import com.kumpello.whereiseveryone.location.proximity.ProximityManager
import com.kumpello.whereiseveryone.location.upload.SendLocationUseCase
import org.koin.android.ext.koin.androidContext
import org.koin.dsl.module

val locationModule = module {
    single { LocationServiceProxy(androidContext()) }
    single<LocationService> { get<LocationServiceProxy>() }
    single<FusedLocationProviderClient> {
        LocationServices.getFusedLocationProviderClient(androidContext())
    }
    single<ActivityRecognitionClient> { ActivityRecognition.getClient(androidContext()) }

    single { ProximityManager(get(), get(), get()) }
    single { SendLocationUseCase(get()) }
    single { FriendRequestNotifications(androidContext(), get(), get(), get()) }
}
