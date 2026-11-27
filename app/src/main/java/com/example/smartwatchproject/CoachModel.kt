package com.example.smartwatchproject

enum class TeamColor(
    val displayName: String,
    val shortName: String
) {
    WHITE("Fehér csapat", "Fehér"),
    BLACK("Fekete csapat", "Fekete");

    companion object {
        fun fromApiValue(value: String?): TeamColor? = when (value?.uppercase()) {
            "WHITE", "BLUE" -> WHITE
            "BLACK", "RED" -> BLACK
            else -> null
        }
    }
}

enum class PlayerRole {
    GK,
    DEF,
    FWD
}

data class ActiveSessionInfo(
    val sessionId: String,
    val code: String,
    val title: String,
    val status: String, // "LOBBY", "RUNNING", "PAUSED", "FINISHED", "ENDED"
    val gameNumber: Int = 0,
    val elapsedSeconds: Long = 0L,
    val coachPlatform: String = "WEB"
) {
    val isActive: Boolean
        get() = status == "LOBBY" || status == "RUNNING" || status == "PAUSED" || status == "FINISHED"
    val isRunning: Boolean
        get() = status == "RUNNING"
}

data class PlayerStats(
    val id: String,
    val name: String,
    val jerseyNumber: Int,
    val team: TeamColor,
    val role: PlayerRole,
    val heartRate: Int = 0,
    val currentSpeedKmh: Float = 0f,
    val distanceMeters: Float = 0f,
    val currentX: Double = 0.5,
    val currentY: Double = 0.5,
    val hasLocationData: Boolean = false
)

data class CoachDashboardUiState(
    // Phone telemetry
    val phoneHeartRate: Int? = null,
    val phoneSpeedKmh: Float = 0f,
    val phonePitchX: Double = 0.5,
    val phonePitchY: Double = 0.5,
    val phoneDistanceMeters: Float = 0f,
    val phoneLatitude: Double? = null,
    val phoneLongitude: Double? = null,
    val hasLocationData: Boolean = false,
    val phoneStatusMessage: String = "Válassz csapatot és mezszámot, majd zárold a GPS küldéséhez.",

    // Backend & session connection
    val backendStatusMessage: String = "Kapcsolódás a backendhez...",
    val backendBaseUrl: String = "",
    val isBackendConnected: Boolean = false,
    val activeSession: ActiveSessionInfo? = null,
    val playerSessionCodeInput: String = "",

    // Player identity & lock
    val selectedPlayerTeam: TeamColor? = null,
    val selectedPlayerNumber: Int? = null,
    val isPlayerLocked: Boolean = false,
    val playerLockError: String? = null,
    val localDeviceId: String = "",
    val onlinePlayers: List<PlayerStats> = emptyList()
) {
    val localPlayerId: String
        get() = "phone_player_$localDeviceId"

    fun isSlotTakenByOther(team: TeamColor, number: Int): Boolean {
        return onlinePlayers.any {
            it.id != localPlayerId && it.team == team && it.jerseyNumber == number
        }
    }

    fun occupiedCountForTeam(team: TeamColor): Int {
        return onlinePlayers.count { it.team == team }
    }
}
