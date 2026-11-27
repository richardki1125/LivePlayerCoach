package com.example.smartwatchproject.network

import com.example.smartwatchproject.network.dto.LivePlayerStateResponseDto
import com.example.smartwatchproject.network.dto.LivePlayerTelemetryRequestDto
import com.example.smartwatchproject.network.dto.LivePlayerTelemetryResponseDto
import retrofit2.Response
import retrofit2.http.Body
import retrofit2.http.DELETE
import retrofit2.http.GET
import retrofit2.http.POST
import retrofit2.http.Path

interface CoachApiService {

    @POST("api/live-players")
    suspend fun updateLivePlayer(
        @Body request: LivePlayerTelemetryRequestDto
    ): Response<LivePlayerTelemetryResponseDto>

    @DELETE("api/live-players/{id}")
    suspend fun removeLivePlayer(
        @Path("id") id: String
    ): Response<LivePlayerTelemetryResponseDto>

    @GET("api/live-players")
    suspend fun getLivePlayers(): Response<LivePlayerStateResponseDto>
}
