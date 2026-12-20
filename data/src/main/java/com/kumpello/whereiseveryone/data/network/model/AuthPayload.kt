package com.kumpello.whereiseveryone.data.network.model

import com.squareup.moshi.Json
import com.squareup.moshi.JsonClass

@JsonClass(generateAdapter = true)
internal data class AuthPayload(
    val id: String,
    @Json(name = "refresh_token") val refreshToken: String,
    val token: String,
)
