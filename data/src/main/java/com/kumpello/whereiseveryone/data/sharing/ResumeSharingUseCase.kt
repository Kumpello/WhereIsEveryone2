package com.kumpello.whereiseveryone.data.sharing

import com.kumpello.whereiseveryone.data.model.CodeResponse
import com.kumpello.whereiseveryone.data.repository.SharingRepository

class ResumeSharingUseCase(
    private val sharingRepository: SharingRepository
) {
    suspend fun execute(username: String): CodeResponse {
        return sharingRepository.resumeSharing(
            username = username
        )
    }
}
