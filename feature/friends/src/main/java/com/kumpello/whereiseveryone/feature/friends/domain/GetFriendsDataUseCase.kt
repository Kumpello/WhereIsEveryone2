package com.kumpello.whereiseveryone.feature.friends.domain

import com.kumpello.whereiseveryone.data.model.FriendsResponse
import com.kumpello.whereiseveryone.data.repository.FriendsStateRepository

class GetFriendsDataUseCase(
    private val friendsRepository: FriendsStateRepository
) {
    suspend fun execute(): FriendsResponse {
        return friendsRepository.refresh()
    }
}
