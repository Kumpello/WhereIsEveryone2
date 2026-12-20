package com.kumpello.whereiseveryone.data.sharing

import com.kumpello.whereiseveryone.data.model.CodeResponse
import com.kumpello.whereiseveryone.data.repository.SharingRepository

class StopSharingUseCase(
    private val sharingRepository: SharingRepository
) {
    suspend fun execute(username: String): CodeResponse {
        return sharingRepository.stopSharing(
            username = username
        )
    }
}
