package com.kumpello.whereiseveryone.data.repository

import com.kumpello.whereiseveryone.core.model.MAX_POINTS_OF_INTEREST
import com.kumpello.whereiseveryone.core.model.PointOfInterest
import com.kumpello.whereiseveryone.data.network.api.PointsOfInterestApi
import com.kumpello.whereiseveryone.data.network.model.PointOfInterestRequest
import com.kumpello.whereiseveryone.data.network.model.toPointOfInterest
import java.io.IOException
import java.net.HttpURLConnection
import retrofit2.HttpException
import retrofit2.Response

class PointsOfInterestRepository internal constructor(private val api: PointsOfInterestApi) {
    suspend fun getOwnPoints(): List<PointOfInterest> {
        val points = api.getOwnPoints().requiredBody()
        if (points.size > MAX_POINTS_OF_INTEREST || points.map { it.id }.distinct().size != points.size) {
            throw IOException("Invalid points of interest response")
        }
        return points.map { it.toPointOfInterest(isOwn = true) }
    }

    suspend fun create(point: PointInput): PointOfInterest =
        api.create(point.toRequest()).savedPoint().toPointOfInterest(isOwn = true)

    suspend fun update(id: String, point: PointInput): PointOfInterest =
        api.update(id, point.toRequest()).savedPoint().toPointOfInterest(isOwn = true)

    suspend fun delete(id: String) {
        val response = api.delete(id)
        if (!response.isSuccessful) throw HttpException(response)
    }

    private fun PointInput.toRequest() = PointOfInterestRequest(name, description, latitude, longitude)

    private fun <T> Response<T>.savedPoint(): T {
        if (code() == HttpURLConnection.HTTP_CONFLICT) throw PointLimitReachedException()
        return requiredBody()
    }

    private fun <T> Response<T>.requiredBody(): T {
        if (!isSuccessful) throw HttpException(this)
        return body() ?: throw IOException("Missing points of interest response")
    }
}

class PointLimitReachedException : IOException("Point limit reached")

data class PointInput(
    val name: String,
    val description: String,
    val latitude: Double,
    val longitude: Double,
)
