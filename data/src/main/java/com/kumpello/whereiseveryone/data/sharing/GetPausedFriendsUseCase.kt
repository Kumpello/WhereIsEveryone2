package com.kumpello.whereiseveryone.data.sharing

import com.kumpello.whereiseveryone.data.model.SharingResponse
import com.kumpello.whereiseveryone.data.repository.SharingRepository

class GetPausedFriendsUseCase(
    private val sharingRepository: SharingRepository
) {
    suspend fun execute(): SharingResponse {
        return sharingRepository.getPausedFriends()
    }
}
