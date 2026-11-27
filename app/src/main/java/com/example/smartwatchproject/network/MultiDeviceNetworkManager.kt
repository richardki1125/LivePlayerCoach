package com.example.smartwatchproject.network

import android.util.Log
import com.example.smartwatchproject.ActiveSessionInfo
import com.example.smartwatchproject.PlayerRole
import com.example.smartwatchproject.PlayerStats
import com.example.smartwatchproject.TeamColor
import com.example.smartwatchproject.network.dto.ActiveSessionDto
import com.example.smartwatchproject.network.dto.LivePlayerStateDto
import com.example.smartwatchproject.network.dto.LivePlayerTelemetryRequestDto
import com.example.smartwatchproject.network.dto.LivePlayerTelemetryResponseDto
import com.google.gson.Gson
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull

class MultiDeviceNetworkManager(
    private val apiServiceProvider: () -> CoachApiService = { ApiClient.apiService }
) {
    companion object {
        private const val TAG = "LivePlayerNetwork"
        private const val POLL_INTERVAL_MS = 1_500L
        private const val MIN_SEND_INTERVAL_MS = 350L
        private const val HEARTBEAT_SEND_INTERVAL_MS = 1_000L
        private const val CONSECUTIVE_FAILURES_BEFORE_DISCONNECT = 3
    }

    private val scope = CoroutineScope(Dispatchers.IO + SupervisorJob())
    private val gson = Gson()
    private val freshLocationSignal = Channel<Unit>(Channel.CONFLATED)
    private var listenJob: Job? = null
    private var sendJob: Job? = null

    fun notifyNewLocation() {
        freshLocationSignal.trySend(Unit)
    }

    private val _receivedPlayers = MutableStateFlow<List<PlayerStats>>(emptyList())
    val receivedPlayers: StateFlow<List<PlayerStats>> = _receivedPlayers.asStateFlow()

    private val _activeSession = MutableStateFlow<ActiveSessionInfo?>(null)
    val activeSession: StateFlow<ActiveSessionInfo?> = _activeSession.asStateFlow()

    private val _isConnected = MutableStateFlow(false)
    val isConnected: StateFlow<Boolean> = _isConnected.asStateFlow()

    private val _connectionStatus = MutableStateFlow("Kapcsolódás a backendhez...")
    val connectionStatus: StateFlow<String> = _connectionStatus.asStateFlow()

    fun startListening() {
        if (listenJob?.isActive == true) return

        listenJob = scope.launch {
            var consecutiveFailures = 0
            while (isActive) {
                try {
                    val response = apiServiceProvider().getLivePlayers()
                    val body = response.body()
                    if (response.isSuccessful && body?.status == "SUCCESS") {
                        consecutiveFailures = 0
                        _receivedPlayers.value = body.data.orEmpty().mapNotNull(::toPlayerStats)
                        _activeSession.value = body.activeSession?.let(::toActiveSessionInfo)
                        _isConnected.value = true
                        _connectionStatus.value = "Csatlakozva (${shortHost()})"
                    } else {
                        consecutiveFailures++
                        if (consecutiveFailures >= CONSECUTIVE_FAILURES_BEFORE_DISCONNECT) {
                            _isConnected.value = false
                            _connectionStatus.value = "Szerver hiba: HTTP ${response.code()}"
                        }
                        Log.w(TAG, "Élő játékosok lekérése sikertelen: HTTP ${response.code()}")
                    }
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    consecutiveFailures++
                    if (consecutiveFailures >= CONSECUTIVE_FAILURES_BEFORE_DISCONNECT) {
                        _isConnected.value = false
                        _connectionStatus.value = "Szerver nem érhető el (${shortHost()})"
                    }
                    Log.w(TAG, "Élő játékosok lekérése sikertelen ($consecutiveFailures)", e)
                }
                delay(POLL_INTERVAL_MS)
            }
        }
    }

    fun startSendingTelemetry(
        onRejected: ((String) -> Unit)? = null,
        getTelemetry: () -> LivePlayerTelemetryRequestDto
    ) {
        if (sendJob?.isActive == true) return

        sendJob = scope.launch {
            var consecutiveSendErrors = 0
            var lastSendStartedMs = 0L
            while (isActive) {
                val sinceLast = System.currentTimeMillis() - lastSendStartedMs
                if (sinceLast < MIN_SEND_INTERVAL_MS) {
                    delay(MIN_SEND_INTERVAL_MS - sinceLast)
                }
                lastSendStartedMs = System.currentTimeMillis()

                try {
                    val response = apiServiceProvider().updateLivePlayer(getTelemetry())
                    if (response.isSuccessful && response.body()?.status == "SUCCESS") {
                        consecutiveSendErrors = 0
                        _isConnected.value = true
                        _connectionStatus.value = "Élő adatok küldése a Web Coach-nak"
                    } else if (response.code() == 409 || response.code() == 404) {
                        val errorJson = runCatching { response.errorBody()?.string() }.getOrNull()
                        val parsed = runCatching {
                            gson.fromJson(errorJson, LivePlayerTelemetryResponseDto::class.java)
                        }.getOrNull()
                        val message = parsed?.message ?: when (response.code()) {
                            404 -> "Érvénytelen session kód!"
                            else -> "A session nem aktív vagy a mezszám már foglalt!"
                        }
                        _connectionStatus.value = message
                        Log.w(TAG, "Telemetria elutasítva (HTTP ${response.code()}): $message")
                        onRejected?.invoke(message)
                        break
                    } else {
                        consecutiveSendErrors++
                        if (consecutiveSendErrors >= CONSECUTIVE_FAILURES_BEFORE_DISCONNECT) {
                            _connectionStatus.value = "Adatküldési hiba: HTTP ${response.code()}"
                        }
                        Log.w(TAG, "Telemetria küldése sikertelen: HTTP ${response.code()}")
                    }
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    consecutiveSendErrors++
                    if (consecutiveSendErrors >= CONSECUTIVE_FAILURES_BEFORE_DISCONNECT) {
                        _isConnected.value = false
                        _connectionStatus.value = "Újracsatlakozás a szerverhez..."
                    }
                    Log.w(TAG, "Átmeneti küldési hiba ($consecutiveSendErrors)", e)
                }
                // Azonnal küld új GPS érkezésekor (min. 350ms), különben 1 mp heartbeat
                withTimeoutOrNull(HEARTBEAT_SEND_INTERVAL_MS) {
                    freshLocationSignal.receive()
                }
            }
        }
    }

    fun unregisterLivePlayer(playerId: String) {
        scope.launch {
            try {
                apiServiceProvider().removeLivePlayer(playerId)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.w(TAG, "Élő játékos kijelentkeztetése sikertelen", e)
            }
        }
    }

    fun stopSendingTelemetry() {
        sendJob?.cancel()
        sendJob = null
    }

    fun stopListening() {
        listenJob?.cancel()
        listenJob = null
    }

    private fun shortHost(): String {
        return NetworkConfig.BASE_URL.removePrefix("http://").removePrefix("https://").trimEnd('/')
    }

    private fun toActiveSessionInfo(dto: ActiveSessionDto): ActiveSessionInfo {
        return ActiveSessionInfo(
            sessionId = dto.sessionId,
            code = dto.code,
            title = dto.title,
            status = dto.status,
            gameNumber = dto.gameNumber,
            elapsedSeconds = dto.elapsedSeconds,
            coachPlatform = dto.coachPlatform ?: "WEB"
        )
    }

    private fun toPlayerStats(dto: LivePlayerStateDto): PlayerStats? {
        val team = TeamColor.fromApiValue(dto.team) ?: return null
        val role = runCatching { PlayerRole.valueOf(dto.role) }.getOrNull() ?: return null
        val hasLocation = dto.hasLocationData && dto.currentX != null && dto.currentY != null

        return PlayerStats(
            id = dto.playerId,
            name = dto.playerName,
            jerseyNumber = dto.jerseyNumber,
            team = team,
            role = role,
            heartRate = dto.currentHeartRate ?: 0,
            currentSpeedKmh = dto.currentSpeedKmh ?: 0f,
            distanceMeters = dto.distanceMeters ?: 0f,
            currentX = if (hasLocation) dto.currentX!! else 0.5,
            currentY = if (hasLocation) dto.currentY!! else 0.5,
            hasLocationData = hasLocation
        )
    }
}
