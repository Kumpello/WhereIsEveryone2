package com.kumpello.whereiseveryone.data.session

import com.kumpello.whereiseveryone.data.model.AuthResponse
import com.kumpello.whereiseveryone.data.repository.preferences.PreferencesKey
import com.kumpello.whereiseveryone.data.repository.preferences.PreferencesManager

suspend fun PreferencesManager.saveSession(username: String, session: AuthResponse.AuthData) {
    save(PreferencesKey.AuthToken, session.token)
    save(PreferencesKey.AuthRefreshToken, session.refreshToken)
    save(PreferencesKey.UserName, username)
}
