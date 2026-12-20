package com.kumpello.whereiseveryone.feature.settings.di

import com.kumpello.whereiseveryone.feature.settings.domain.WipeLocationUseCase
import com.kumpello.whereiseveryone.feature.settings.ui.SettingsViewModel
import org.koin.core.module.dsl.viewModel
import org.koin.dsl.module

val settingsModule = module {
    viewModel {
        SettingsViewModel(
            locationService = get(),
            wipeLocationUseCase = get(),
            preferencesManager = get(),
            logoutUseCase = get()
        )
    }

    single { WipeLocationUseCase(get()) }
}
