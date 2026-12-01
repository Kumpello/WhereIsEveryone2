package com.kumpello.whereiseveryone.feature.main.navigation

import android.content.Context
import android.content.Intent

fun interface MainActivityIntentFactory {
    fun create(context: Context): Intent

    companion object {
        const val ACTION_OPEN_FRIEND_REQUESTS = "com.kumpello.whereiseveryone.OPEN_FRIEND_REQUESTS"
        const val ACTION_OPEN_MAP = "com.kumpello.whereiseveryone.OPEN_MAP"
        const val EXTRA_FRIEND_USERNAME = "com.kumpello.whereiseveryone.extra.FRIEND_USERNAME"
    }
}
