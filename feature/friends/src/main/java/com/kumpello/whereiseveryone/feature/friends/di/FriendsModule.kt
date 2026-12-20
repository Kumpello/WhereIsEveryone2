package com.kumpello.whereiseveryone.feature.friends.di

import com.kumpello.whereiseveryone.feature.friends.domain.AcceptFriendUseCase
import com.kumpello.whereiseveryone.feature.friends.domain.AddFriendUseCase
import com.kumpello.whereiseveryone.feature.friends.domain.GetFriendsDataUseCase
import com.kumpello.whereiseveryone.feature.friends.domain.RejectFriendUseCase
import com.kumpello.whereiseveryone.feature.friends.domain.RemoveFriendUseCase
import com.kumpello.whereiseveryone.feature.friends.nfc.NfcSharingSession
import com.kumpello.whereiseveryone.feature.friends.ui.AddFriendViewModel
import com.kumpello.whereiseveryone.feature.friends.ui.FriendsViewModel
import org.koin.core.module.dsl.viewModel
import org.koin.dsl.module

val friendsModule = module {
    viewModel {
        FriendsViewModel(
            removeFriendUseCase = get(),
            getFriendsDataUseCase = get(),
            acceptFriendUseCase = get(),
            rejectFriendUseCase = get(),
            locationService = get(),
            mapFriendUseCase = get(),
            stopSharingUseCase = get(),
            resumeSharingUseCase = get(),
            getPausedFriendsUseCase = get(),
            preferencesManager = get(),
            nfcSharingSession = get()
        )
    }
    viewModel { AddFriendViewModel(get()) }

    single { NfcSharingSession() }

    single { GetFriendsDataUseCase(get()) }

    single { AddFriendUseCase(get()) }
    single { RemoveFriendUseCase(get()) }
    single { AcceptFriendUseCase(get(), get()) }
    single { RejectFriendUseCase(get(), get()) }
}
