package com.example.smartwatchproject

import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.smartwatchproject.network.MultiDeviceNetworkManager
import com.example.smartwatchproject.network.NetworkConfig
import com.example.smartwatchproject.network.dto.LivePlayerTelemetryRequestDto
import com.example.smartwatchproject.sensors.PhoneTelemetryManager
import com.example.smartwatchproject.sensors.PlayerTelemetryService
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.util.UUID

class CoachViewModel : ViewModel() {
    private val _uiState = MutableStateFlow(CoachDashboardUiState())
    val uiState: StateFlow<CoachDashboardUiState> = _uiState.asStateFlow()

    private var telemetryManager: PhoneTelemetryManager? = null
    private var networkManager: MultiDeviceNetworkManager? = null
    private var phoneDeviceId = UUID.randomUUID().toString()
    private var appContext: Context? = null

    fun initTelemetry(context: Context) {
        if (networkManager != null) return
        appContext = context.applicationContext
        NetworkConfig.init(context.applicationContext)

        val preferences = context.applicationContext.getSharedPreferences("player_mode", Context.MODE_PRIVATE)
        phoneDeviceId = preferences.getString("player_device_id", null) ?: UUID.randomUUID().toString().also {
            preferences.edit().putString("player_device_id", it).apply()
        }
        _uiState.update {
            it.copy(
                localDeviceId = phoneDeviceId,
                backendBaseUrl = NetworkConfig.BASE_URL
            )
        }

        val network = MultiDeviceNetworkManager()
        networkManager = network
        network.startListening()

        viewModelScope.launch {
            network.receivedPlayers.collect { remotePlayers ->
                _uiState.update { current ->
                    val combined = (remotePlayers + listOfNotNull(localPlayer(current))).distinctBy { it.id }
                    current.copy(onlinePlayers = combined)
                }
            }
        }

        viewModelScope.launch {
            network.activeSession.collect { remoteSession ->
                val wasLocked = _uiState.value.isPlayerLocked
                // Csak akkor oldjuk fel a playert, ha a szerver valóban elérhető ÉS bezárta a sessiont
                if (wasLocked && network.isConnected.value && remoteSession == null) {
                    unlockPlayerSelection("A Coach bezárta a sessiont.")
                }

                _uiState.update { current ->
                    val updatedCodeInput = when {
                        remoteSession == null -> current.playerSessionCodeInput
                        current.playerSessionCodeInput.isBlank() ||
                            current.activeSession?.sessionId != remoteSession.sessionId -> remoteSession.code
                        else -> current.playerSessionCodeInput
                    }
                    val newGameStarted = remoteSession != null &&
                        remoteSession.isRunning &&
                        (current.activeSession?.gameNumber != remoteSession.gameNumber ||
                            current.activeSession?.sessionId != remoteSession.sessionId)
                    if (newGameStarted && current.isPlayerLocked) {
                        telemetryManager?.resetSessionDistance()
                    }
                    current.copy(
                        activeSession = remoteSession,
                        playerSessionCodeInput = updatedCodeInput
                    )
                }
            }
        }

        viewModelScope.launch {
            network.isConnected.collect { connected ->
                _uiState.update { it.copy(isBackendConnected = connected) }
            }
        }

        viewModelScope.launch {
            network.connectionStatus.collect { status ->
                _uiState.update { it.copy(backendStatusMessage = status) }
            }
        }
    }

    fun updateBackendUrl(rawUrl: String) {
        val context = appContext ?: return
        val normalized = NetworkConfig.updateBaseUrl(context, rawUrl)
        _uiState.update {
            it.copy(
                backendBaseUrl = normalized,
                backendStatusMessage = "Kapcsolódás: ${normalized.removePrefix("http://").trimEnd('/')}..."
            )
        }
    }

    fun updatePlayerSessionCode(code: String) {
        if (_uiState.value.isPlayerLocked) return
        val cleaned = code.uppercase().filter { it.isLetterOrDigit() }.take(6)
        _uiState.update { it.copy(playerSessionCodeInput = cleaned, playerLockError = null) }
    }

    fun selectPlayerTeam(team: TeamColor) {
        val current = _uiState.value
        if (current.isPlayerLocked) return
        val keepNumber = current.selectedPlayerNumber?.takeUnless { number ->
            current.isSlotTakenByOther(team, number)
        }
        _uiState.update {
            it.copy(
                selectedPlayerTeam = team,
                selectedPlayerNumber = keepNumber,
                playerLockError = null
            )
        }
    }

    fun selectPlayerNumber(jerseyNumber: Int) {
        val current = _uiState.value
        if (current.isPlayerLocked || jerseyNumber !in 1..5) return
        val team = current.selectedPlayerTeam
        if (team != null && current.isSlotTakenByOther(team, jerseyNumber)) {
            _uiState.update {
                it.copy(playerLockError = "A #$jerseyNumber mezszám már foglalt (${team.displayName}).")
            }
            return
        }
        _uiState.update {
            it.copy(
                selectedPlayerNumber = jerseyNumber,
                playerLockError = null
            )
        }
    }

    fun lockPlayerSelection() {
        val current = _uiState.value
        if (current.isPlayerLocked) return

        val activeSession = current.activeSession
        if (activeSession == null || !activeSession.isActive) {
            _uiState.update {
                it.copy(playerLockError = "Nincs aktív session! A Coach-nak előbb el kell indítania egy sessiont a Web Coach felületen.")
            }
            return
        }

        val enteredCode = current.playerSessionCodeInput.trim().uppercase()
        if (enteredCode.isNotEmpty() && enteredCode != activeSession.code) {
            _uiState.update {
                it.copy(playerLockError = "Hibás session kód! Az aktív session kódja: ${activeSession.code}")
            }
            return
        }

        val team = current.selectedPlayerTeam
        val jerseyNumber = current.selectedPlayerNumber
        if (team == null || jerseyNumber == null) {
            _uiState.update {
                it.copy(playerLockError = "Válassz ki csapatot (Fehér/Fekete) és mezszámot (1–5)!")
            }
            return
        }
        if (current.isSlotTakenByOther(team, jerseyNumber)) {
            _uiState.update {
                it.copy(playerLockError = "Ez a mezszám már foglalt a ${team.displayName}ban!")
            }
            return
        }

        val deviceId = "phone_player_$phoneDeviceId"
        val targetCode = activeSession.code
        val playerName = formatPlayerName(team, jerseyNumber)

        _uiState.update {
            updateLocalPhonePlayer(
                it.copy(
                    isPlayerLocked = true,
                    playerSessionCodeInput = targetCode,
                    playerLockError = null,
                    phoneStatusMessage = "GPS-helymeghatározás indítása..."
                )
            )
        }

        // Foreground service indítása, hogy zsebre tett telefonnál se szakadjon meg a GPS és a Wi-Fi
        appContext?.let { PlayerTelemetryService.start(it, "$playerName • Session $targetCode") }

        if (telemetryManager == null) {
            val context = appContext ?: return
            telemetryManager = PhoneTelemetryManager(
                context = context.applicationContext,
                onFreshLocation = { networkManager?.notifyNewLocation() }
            ).also { manager ->
                viewModelScope.launch {
                    manager.heartRate.collect { value ->
                        _uiState.update { state -> updateLocalPhonePlayer(state.copy(phoneHeartRate = value)) }
                    }
                }
                viewModelScope.launch {
                    manager.speedKmh.collect { value ->
                        _uiState.update { state -> updateLocalPhonePlayer(state.copy(phoneSpeedKmh = value)) }
                    }
                }
                viewModelScope.launch {
                    manager.pitchX.collect { value ->
                        _uiState.update { state -> updateLocalPhonePlayer(state.copy(phonePitchX = value)) }
                    }
                }
                viewModelScope.launch {
                    manager.pitchY.collect { value ->
                        _uiState.update { state -> updateLocalPhonePlayer(state.copy(phonePitchY = value)) }
                    }
                }
                viewModelScope.launch {
                    manager.distanceMeters.collect { value ->
                        _uiState.update { state -> updateLocalPhonePlayer(state.copy(phoneDistanceMeters = value)) }
                    }
                }
                viewModelScope.launch {
                    manager.latitude.collect { value ->
                        _uiState.update { state -> updateLocalPhonePlayer(state.copy(phoneLatitude = value)) }
                    }
                }
                viewModelScope.launch {
                    manager.longitude.collect { value ->
                        _uiState.update { state -> updateLocalPhonePlayer(state.copy(phoneLongitude = value)) }
                    }
                }
                viewModelScope.launch {
                    manager.hasLocationData.collect { value ->
                        _uiState.update { state -> updateLocalPhonePlayer(state.copy(hasLocationData = value)) }
                    }
                }
                viewModelScope.launch {
                    manager.status.collect { status ->
                        _uiState.update { state ->
                            if (state.isPlayerLocked) state.copy(phoneStatusMessage = status) else state
                        }
                    }
                }
            }
        }
        telemetryManager?.start()

        val role = playerRole(jerseyNumber)
        networkManager?.stopSendingTelemetry()
        networkManager?.startSendingTelemetry(
            onRejected = { reason ->
                viewModelScope.launch {
                    unlockPlayerSelection(reason)
                }
            }
        ) {
            val state = _uiState.value
            LivePlayerTelemetryRequestDto(
                id = deviceId,
                name = playerName,
                jerseyNumber = jerseyNumber,
                team = team.name,
                role = role.name,
                sessionCode = targetCode,
                heartRate = state.phoneHeartRate,
                speedKmh = state.phoneSpeedKmh.takeIf { state.hasLocationData },
                currentX = state.phonePitchX.takeIf { state.hasLocationData },
                currentY = state.phonePitchY.takeIf { state.hasLocationData },
                distanceMeters = state.phoneDistanceMeters.takeIf { state.hasLocationData },
                latitude = state.phoneLatitude.takeIf { state.hasLocationData },
                longitude = state.phoneLongitude.takeIf { state.hasLocationData },
                accuracyMeters = telemetryManager?.accuracyMeters?.value?.takeIf { state.hasLocationData },
                clientTimestampMs = System.currentTimeMillis(),
                hasLocationData = state.hasLocationData
            )
        }
    }

    fun unlockPlayerSelection(errorMessage: String? = null) {
        val wasLocked = _uiState.value.isPlayerLocked
        telemetryManager?.stop()
        networkManager?.stopSendingTelemetry()
        appContext?.let { PlayerTelemetryService.stop(it) }
        val deviceId = "phone_player_$phoneDeviceId"
        if (wasLocked) {
            networkManager?.unregisterLivePlayer(deviceId)
        }
        _uiState.update { current ->
            val remaining = current.onlinePlayers.filterNot { it.id == deviceId }
            current.copy(
                isPlayerLocked = false,
                playerLockError = errorMessage,
                phoneHeartRate = null,
                phoneSpeedKmh = 0f,
                phoneDistanceMeters = 0f,
                phoneLatitude = null,
                phoneLongitude = null,
                hasLocationData = false,
                phoneStatusMessage = "Feloldva – válassz csapatot és mezszámot, majd zárold.",
                onlinePlayers = remaining
            )
        }
    }

    override fun onCleared() {
        super.onCleared()
        telemetryManager?.stop()
        appContext?.let { PlayerTelemetryService.stop(it) }
        if (_uiState.value.isPlayerLocked) {
            networkManager?.unregisterLivePlayer("phone_player_$phoneDeviceId")
        }
        networkManager?.stopSendingTelemetry()
        networkManager?.stopListening()
    }

    private fun updateLocalPhonePlayer(state: CoachDashboardUiState): CoachDashboardUiState {
        if (!state.isPlayerLocked) return state
        val team = state.selectedPlayerTeam ?: return state
        val number = state.selectedPlayerNumber ?: return state
        val id = "phone_player_$phoneDeviceId"
        val player = PlayerStats(
            id = id,
            name = formatPlayerName(team, number),
            jerseyNumber = number,
            team = team,
            role = playerRole(number),
            heartRate = state.phoneHeartRate ?: 0,
            currentSpeedKmh = if (state.hasLocationData) state.phoneSpeedKmh else 0f,
            distanceMeters = state.phoneDistanceMeters,
            currentX = state.phonePitchX,
            currentY = state.phonePitchY,
            hasLocationData = state.hasLocationData
        )
        val onlinePlayers = (state.onlinePlayers.filterNot { it.id == id } + player).distinctBy { it.id }
        return state.copy(onlinePlayers = onlinePlayers)
    }

    private fun localPlayer(state: CoachDashboardUiState): PlayerStats? {
        if (!state.isPlayerLocked) return null
        return state.onlinePlayers.firstOrNull { it.id == "phone_player_$phoneDeviceId" }
    }

    private fun formatPlayerName(team: TeamColor, number: Int): String {
        val roleSuffix = if (number == 1) " (Kapus)" else ""
        return "${team.shortName} #$number$roleSuffix"
    }

    private fun playerRole(number: Int) = when (number) {
        1 -> PlayerRole.GK
        2, 3 -> PlayerRole.DEF
        else -> PlayerRole.FWD
    }
}
