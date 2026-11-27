package com.example.smartwatchproject.network.dto

import com.google.gson.annotations.SerializedName

data class LivePlayerTelemetryRequestDto(
    @SerializedName("id") val id: String,
    @SerializedName("name") val name: String,
    @SerializedName("jerseyNumber") val jerseyNumber: Int,
    @SerializedName("team") val team: String,
    @SerializedName("role") val role: String,
    @SerializedName("sessionCode") val sessionCode: String? = null,
    @SerializedName("heartRate") val heartRate: Int?,
    @SerializedName("speedKmh") val speedKmh: Float?,
    @SerializedName("currentX") val currentX: Double?,
    @SerializedName("currentY") val currentY: Double?,
    @SerializedName("distanceMeters") val distanceMeters: Float?,
    @SerializedName("latitude") val latitude: Double?,
    @SerializedName("longitude") val longitude: Double?,
    @SerializedName("accuracyMeters") val accuracyMeters: Float? = null,
    @SerializedName("clientTimestampMs") val clientTimestampMs: Long? = null,
    @SerializedName("hasLocationData") val hasLocationData: Boolean
)

data class LivePlayerTelemetryResponseDto(
    @SerializedName("status") val status: String,
    @SerializedName("code") val code: String? = null,
    @SerializedName("message") val message: String? = null
)

data class ActiveSessionDto(
    @SerializedName("sessionId") val sessionId: String,
    @SerializedName("code") val code: String,
    @SerializedName("title") val title: String,
    @SerializedName("status") val status: String,
    @SerializedName("gameNumber") val gameNumber: Int = 0,
    @SerializedName("coachPlatform") val coachPlatform: String? = null,
    @SerializedName("elapsedSeconds") val elapsedSeconds: Long = 0L
)

data class LivePlayerStateResponseDto(
    @SerializedName("status") val status: String,
    @SerializedName("data") val data: List<LivePlayerStateDto>?,
    @SerializedName("activeSession") val activeSession: ActiveSessionDto? = null
)

data class LivePlayerStateDto(
    @SerializedName("playerId") val playerId: String,
    @SerializedName("playerName") val playerName: String,
    @SerializedName("jerseyNumber") val jerseyNumber: Int,
    @SerializedName("team") val team: String,
    @SerializedName("role") val role: String,
    @SerializedName("currentHeartRate") val currentHeartRate: Int?,
    @SerializedName("currentSpeedKmh") val currentSpeedKmh: Float?,
    @SerializedName("distanceMeters") val distanceMeters: Float?,
    @SerializedName("currentX") val currentX: Double?,
    @SerializedName("currentY") val currentY: Double?,
    @SerializedName("hasLocationData") val hasLocationData: Boolean
)
