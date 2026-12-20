package com.kumpello.whereiseveryone.feature.map.di

import com.kumpello.whereiseveryone.core.ui.mapper.MapLocationUseCase
import com.kumpello.whereiseveryone.feature.map.domain.UpdateStatusUseCase
import com.kumpello.whereiseveryone.feature.map.location.MapboxLocationProvider
import com.kumpello.whereiseveryone.feature.map.permissions.GetNeededPermissionsUseCase
import com.kumpello.whereiseveryone.feature.map.permissions.GetPermissionsStatusUseCase
import com.kumpello.whereiseveryone.feature.map.ui.MapScreenViewModel
import com.kumpello.whereiseveryone.feature.map.ui.MapViewModel
import com.kumpello.whereiseveryone.feature.map.ui.MessageViewModel
import org.koin.android.ext.koin.androidContext
import org.koin.core.module.dsl.viewModel
import org.koin.dsl.module

val mapModule = module {
    single {
        MapboxLocationProvider(androidContext(), get()).also { provider ->
            com.mapbox.common.location.LocationServiceFactory.getOrCreate()
                .setUserDefinedDeviceLocationProviderFactory {
                    com.mapbox.bindgen.ExpectedFactory.createValue(provider)
                }
        }
    }

    viewModel {
        // Install the shared source before MapView creates its first location consumer.
        get<MapboxLocationProvider>()
        MapViewModel(
            locationService = get(),
            friendsManager = get(),
            mapLocationUseCase = get(),
            mapFriendUseCase = get(),
            stopSharingUseCase = get(),
            resumeSharingUseCase = get(),
            getPausedFriendsUseCase = get(),
            preferencesManager = get(),
            roadNavigationRepository = get(),
            pointsOfInterestRepository = get(),
        )
    }
    viewModel {
        MapScreenViewModel(
            getPermissionsStatusUseCase = get(),
            locationService = get(),
            friendsStateRepository = get(),
        )
    }
    viewModel {
        MessageViewModel(
            preferencesManager = get(),
            updateStatusUseCase = get(),
        )
    }
    single { GetPermissionsStatusUseCase(get()) }
    single { GetNeededPermissionsUseCase() }

    single { UpdateStatusUseCase(get()) }

    single { MapLocationUseCase() }
}
