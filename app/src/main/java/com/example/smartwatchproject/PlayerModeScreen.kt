package com.example.smartwatchproject

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.EaseInOutCubic
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.GpsFixed
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.LockOpen
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.Speed
import androidx.compose.material.icons.filled.Wifi
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.onFocusEvent
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.smartwatchproject.ui.theme.LivePlayerColors
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.util.Locale

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun PlayerModeScreen(
    viewModel: CoachViewModel,
    modifier: Modifier = Modifier
) {
    val uiState by viewModel.uiState.collectAsState()
    val activeSession = uiState.activeSession
    val hasActiveSession = activeSession != null && activeSession.isActive
    val selectedTeam = uiState.selectedPlayerTeam
    val selectedNumber = uiState.selectedPlayerNumber
    val isLocked = uiState.isPlayerLocked
    val view = LocalView.current
    val scope = rememberCoroutineScope()
    val focusManager = LocalFocusManager.current
    val keyboardController = LocalSoftwareKeyboardController.current
    val serverCardRequester = remember { BringIntoViewRequester() }
    val codeFieldRequester = remember { BringIntoViewRequester() }

    var serverInput by remember { mutableStateOf(uiState.backendBaseUrl) }
    var serverExpanded by remember { mutableStateOf(!uiState.isBackendConnected) }
    var serverJustSaved by remember { mutableStateOf(false) }

    LaunchedEffect(uiState.backendBaseUrl) {
        if (serverInput.isBlank() && uiState.backendBaseUrl.isNotBlank()) {
            serverInput = uiState.backendBaseUrl
        }
    }

    LaunchedEffect(uiState.isBackendConnected) {
        if (!uiState.isBackendConnected && !isLocked) {
            serverExpanded = true
        }
    }

    LaunchedEffect(serverJustSaved) {
        if (serverJustSaved) {
            delay(1800)
            serverJustSaved = false
            if (uiState.isBackendConnected) {
                serverExpanded = false
            }
        }
    }

    val saveServerAddress: () -> Unit = {
        viewModel.updateBackendUrl(serverInput)
        serverJustSaved = true
        focusManager.clearFocus()
        keyboardController?.hide()
    }

    val pulseTransition = rememberInfiniteTransition(label = "live_gps_pulse")
    val livePulse by pulseTransition.animateFloat(
        initialValue = 0.35f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(900, easing = EaseInOutCubic),
            repeatMode = RepeatMode.Reverse
        ),
        label = "gps_pulse"
    )

    DisposableEffect(isLocked) {
        view.keepScreenOn = isLocked
        onDispose { view.keepScreenOn = false }
    }

    val canLock = !isLocked &&
        hasActiveSession &&
        selectedTeam != null &&
        selectedNumber != null &&
        !uiState.isSlotTakenByOther(selectedTeam, selectedNumber)

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    listOf(LivePlayerColors.BgDeep, LivePlayerColors.BgMid, Color(0xFF0A1D19))
                )
            )
    ) {
        BoxWithConstraints(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding()
                .imePadding()
        ) {
            val isWide = maxWidth >= 700.dp

            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 18.dp, vertical = 14.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                // --- FELSŐ BRAND + STÁTUSZ SÁV (CSAK JÁTÉKOS APP) ---
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .widthIn(max = if (isWide) 920.dp else 520.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.weight(1f)
                    ) {
                        Surface(
                            modifier = Modifier.size(44.dp),
                            shape = RoundedCornerShape(13.dp),
                            color = LivePlayerColors.BgDeep,
                            border = BorderStroke(1.5.dp, LivePlayerColors.Emerald.copy(alpha = 0.6f))
                        ) {
                            Box(modifier = Modifier.fillMaxSize().clip(RoundedCornerShape(13.dp))) {
                                Image(
                                    painter = painterResource(id = R.drawable.ic_launcher_background),
                                    contentDescription = null,
                                    modifier = Modifier.fillMaxSize()
                                )
                                Image(
                                    painter = painterResource(id = R.drawable.ic_launcher_foreground),
                                    contentDescription = "Live Player ikon",
                                    modifier = Modifier.fillMaxSize()
                                )
                            }
                        }
                        Spacer(modifier = Modifier.width(12.dp))
                        Column {
                            Text(
                                text = "LIVE PLAYER",
                                color = LivePlayerColors.Emerald,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Black,
                                letterSpacing = 1.6.sp
                            )
                            Text(
                                text = "5v5 Kispálya Tracker",
                                color = LivePlayerColors.TextPrimary,
                                fontSize = 16.sp,
                                fontWeight = FontWeight.ExtraBold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }

                    Spacer(modifier = Modifier.width(8.dp))

                    val pillColor = if (isLocked) LivePlayerColors.Emerald else LivePlayerColors.Orange
                    Surface(
                        color = pillColor.copy(alpha = 0.14f),
                        shape = RoundedCornerShape(50),
                        border = BorderStroke(1.dp, pillColor.copy(alpha = 0.7f))
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                imageVector = if (isLocked) Icons.Default.Lock else Icons.Default.LockOpen,
                                contentDescription = null,
                                tint = pillColor,
                                modifier = Modifier.size(14.dp)
                            )
                            Spacer(modifier = Modifier.width(5.dp))
                            Text(
                                text = if (isLocked) "ÉLŐ GPS" else "BEÁLLÍTÁS",
                                color = pillColor,
                                fontSize = 10.sp,
                                fontWeight = FontWeight.Black,
                                letterSpacing = 0.5.sp
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.height(14.dp))

                // --- WI-FI SZERVER KAPCSOLAT KÁRTYA (LENYITHATÓ, IME-BIZTOS) ---
                PlayerWifiServerCard(
                    isConnected = uiState.isBackendConnected,
                    statusText = uiState.backendStatusMessage,
                    serverInput = serverInput,
                    expanded = serverExpanded && !isLocked,
                    canToggle = !isLocked,
                    justSaved = serverJustSaved,
                    livePulse = livePulse,
                    onToggleExpand = { serverExpanded = !serverExpanded },
                    onValueChange = {
                        serverInput = it
                        serverJustSaved = false
                    },
                    onSave = saveServerAddress,
                    onFieldFocused = {
                        scope.launch {
                            delay(220)
                            serverCardRequester.bringIntoView()
                        }
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .widthIn(max = if (isWide) 920.dp else 520.dp)
                        .bringIntoViewRequester(serverCardRequester)
                )

                Spacer(modifier = Modifier.height(14.dp))

                if (isWide) {
                    // ═══ TABLET / FEKTETETT KÉTOSZLOPOS NÉZET ═══
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .widthIn(max = 920.dp),
                        horizontalArrangement = Arrangement.spacedBy(20.dp),
                        verticalAlignment = Alignment.Top
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            PlayerSessionCard(
                                activeSession = activeSession,
                                isLocked = isLocked,
                                codeInput = uiState.playerSessionCodeInput,
                                onCodeChange = { viewModel.updatePlayerSessionCode(it) },
                                onDone = {
                                    focusManager.clearFocus()
                                    keyboardController?.hide()
                                },
                                onFieldFocused = {
                                    scope.launch {
                                        delay(200)
                                        codeFieldRequester.bringIntoView()
                                    }
                                },
                                modifier = Modifier.bringIntoViewRequester(codeFieldRequester)
                            )
                            Spacer(modifier = Modifier.height(16.dp))
                            PlayerActionOrTelemetrySection(
                                uiState = uiState,
                                isLocked = isLocked,
                                hasActiveSession = hasActiveSession,
                                canLock = canLock,
                                livePulse = livePulse,
                                onLock = { viewModel.lockPlayerSelection() },
                                onUnlock = { viewModel.unlockPlayerSelection() }
                            )
                        }
                        Column(modifier = Modifier.weight(1f)) {
                            PlayerTeamAndNumberPicker(
                                uiState = uiState,
                                selectedTeam = selectedTeam,
                                selectedNumber = selectedNumber,
                                isLocked = isLocked,
                                onSelectTeam = { viewModel.selectPlayerTeam(it) },
                                onSelectNumber = { viewModel.selectPlayerNumber(it) }
                            )
                        }
                    }
                } else {
                    // ═══ TELEFONOS RESZPONZÍV NÉZET ═══
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .widthIn(max = 520.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        PlayerSessionCard(
                            activeSession = activeSession,
                            isLocked = isLocked,
                            codeInput = uiState.playerSessionCodeInput,
                            onCodeChange = { viewModel.updatePlayerSessionCode(it) },
                            onDone = {
                                focusManager.clearFocus()
                                keyboardController?.hide()
                            },
                            onFieldFocused = {
                                scope.launch {
                                    delay(200)
                                    codeFieldRequester.bringIntoView()
                                }
                            },
                            modifier = Modifier.bringIntoViewRequester(codeFieldRequester)
                        )

                        Spacer(modifier = Modifier.height(16.dp))

                        PlayerTeamAndNumberPicker(
                            uiState = uiState,
                            selectedTeam = selectedTeam,
                            selectedNumber = selectedNumber,
                            isLocked = isLocked,
                            onSelectTeam = { viewModel.selectPlayerTeam(it) },
                            onSelectNumber = { viewModel.selectPlayerNumber(it) }
                        )

                        Spacer(modifier = Modifier.height(18.dp))

                        PlayerActionOrTelemetrySection(
                            uiState = uiState,
                            isLocked = isLocked,
                            hasActiveSession = hasActiveSession,
                            canLock = canLock,
                            livePulse = livePulse,
                            onLock = { viewModel.lockPlayerSelection() },
                            onUnlock = { viewModel.unlockPlayerSelection() }
                        )
                    }
                }

                Spacer(modifier = Modifier.height(20.dp))
            }
        }
    }
}

@Composable
private fun PlayerWifiServerCard(
    isConnected: Boolean,
    statusText: String,
    serverInput: String,
    expanded: Boolean,
    canToggle: Boolean,
    justSaved: Boolean,
    livePulse: Float,
    onToggleExpand: () -> Unit,
    onValueChange: (String) -> Unit,
    onSave: () -> Unit,
    onFieldFocused: () -> Unit,
    modifier: Modifier = Modifier
) {
    val dotColor = if (isConnected) LivePlayerColors.Emerald else LivePlayerColors.Amber
    Card(
        modifier = modifier,
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = LivePlayerColors.SurfaceCard),
        border = BorderStroke(
            1.dp,
            if (isConnected) LivePlayerColors.Emerald.copy(alpha = 0.35f) else LivePlayerColors.Amber.copy(alpha = 0.5f)
        )
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable(enabled = canToggle) { onToggleExpand() }
                    .padding(horizontal = 14.dp, vertical = 11.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.weight(1f)
                ) {
                    Box(
                        modifier = Modifier
                            .size(8.dp)
                            .alpha(if (isConnected) livePulse else 1f)
                            .background(dotColor, CircleShape)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Icon(
                        imageVector = Icons.Default.Wifi,
                        contentDescription = null,
                        tint = LivePlayerColors.Sky,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = statusText,
                        color = LivePlayerColors.TextPrimary,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                if (canToggle) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            text = if (expanded) "Bezár" else "IP cím",
                            color = LivePlayerColors.Sky,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold
                        )
                        Icon(
                            imageVector = if (expanded) Icons.Default.ExpandLess else Icons.Default.ExpandMore,
                            contentDescription = null,
                            tint = LivePlayerColors.Sky,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
            }

            AnimatedVisibility(visible = expanded) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 14.dp, end = 14.dp, bottom = 14.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OutlinedTextField(
                            value = serverInput,
                            onValueChange = onValueChange,
                            singleLine = true,
                            placeholder = {
                                Text("pl. 192.168.1.42", color = LivePlayerColors.TextMuted, fontSize = 13.sp)
                            },
                            keyboardOptions = KeyboardOptions(
                                keyboardType = KeyboardType.Uri,
                                imeAction = ImeAction.Done
                            ),
                            keyboardActions = KeyboardActions(onDone = { onSave() }),
                            shape = RoundedCornerShape(12.dp),
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedTextColor = LivePlayerColors.TextPrimary,
                                unfocusedTextColor = LivePlayerColors.TextPrimary,
                                focusedContainerColor = LivePlayerColors.BgDeep,
                                unfocusedContainerColor = LivePlayerColors.BgDeep,
                                focusedBorderColor = LivePlayerColors.Emerald,
                                unfocusedBorderColor = LivePlayerColors.BorderBright,
                                cursorColor = LivePlayerColors.Emerald
                            ),
                            modifier = Modifier
                                .weight(1f)
                                .onFocusEvent { if (it.isFocused) onFieldFocused() }
                        )
                        Button(
                            onClick = onSave,
                            shape = RoundedCornerShape(12.dp),
                            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 15.dp),
                            colors = ButtonDefaults.buttonColors(containerColor = LivePlayerColors.Sky)
                        ) {
                            if (justSaved) {
                                Icon(
                                    imageVector = Icons.Default.Check,
                                    contentDescription = null,
                                    tint = Color(0xFF04131D),
                                    modifier = Modifier.size(16.dp)
                                )
                            } else {
                                Text(
                                    text = "Mentés",
                                    color = Color(0xFF04131D),
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 13.sp
                                )
                            }
                        }
                    }
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = "Add meg a Web Coach laptop/szerver Wi-Fi IP-címét (pl. 192.168.1.42), a :3000 port automatikus.",
                        color = LivePlayerColors.TextMuted,
                        fontSize = 11.sp,
                        lineHeight = 15.sp
                    )
                }
            }
        }
    }
}

@Composable
private fun PlayerSessionCard(
    activeSession: ActiveSessionInfo?,
    isLocked: Boolean,
    codeInput: String,
    onCodeChange: (String) -> Unit,
    onDone: () -> Unit,
    onFieldFocused: () -> Unit,
    modifier: Modifier = Modifier
) {
    val hasActiveSession = activeSession != null && activeSession.isActive
    Card(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(
            containerColor = if (hasActiveSession) LivePlayerColors.EmeraldDark else Color(0xFF231B10)
        ),
        border = BorderStroke(
            1.dp,
            if (hasActiveSession) LivePlayerColors.Emerald.copy(alpha = 0.7f) else LivePlayerColors.Amber.copy(alpha = 0.7f)
        )
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp)
        ) {
            if (activeSession != null && activeSession.isActive) {
                val statusHu = when (activeSession.status) {
                    "RUNNING" -> "JÁTÉK FUT (#${activeSession.gameNumber.coerceAtLeast(1)})"
                    "PAUSED" -> "JÁTÉK SZÜNETEL"
                    "FINISHED" -> "JÁTÉK VÉGE • SESSION NYITVA"
                    else -> "SESSION NYITVA • VÁRAKOZÁS"
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = statusHu,
                            color = LivePlayerColors.Emerald,
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Black,
                            letterSpacing = 0.8.sp
                        )
                        Spacer(modifier = Modifier.height(2.dp))
                        Text(
                            text = activeSession.title,
                            color = LivePlayerColors.TextPrimary,
                            fontSize = 16.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }
                    Surface(
                        color = LivePlayerColors.BgDeep,
                        shape = RoundedCornerShape(10.dp),
                        border = BorderStroke(1.dp, LivePlayerColors.Emerald)
                    ) {
                        Text(
                            text = activeSession.code,
                            color = LivePlayerColors.Emerald,
                            fontFamily = FontFamily.Monospace,
                            fontWeight = FontWeight.Black,
                            fontSize = 16.sp,
                            letterSpacing = 2.sp,
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                        )
                    }
                }

                if (!isLocked) {
                    Spacer(modifier = Modifier.height(10.dp))
                    OutlinedTextField(
                        value = codeInput,
                        onValueChange = onCodeChange,
                        singleLine = true,
                        label = { Text("Session kód", color = LivePlayerColors.TextSecondary, fontSize = 12.sp) },
                        keyboardOptions = KeyboardOptions(
                            capitalization = KeyboardCapitalization.Characters,
                            imeAction = ImeAction.Done
                        ),
                        keyboardActions = KeyboardActions(onDone = { onDone() }),
                        shape = RoundedCornerShape(12.dp),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedTextColor = LivePlayerColors.TextPrimary,
                            unfocusedTextColor = LivePlayerColors.TextPrimary,
                            focusedContainerColor = LivePlayerColors.BgDeep,
                            unfocusedContainerColor = LivePlayerColors.BgDeep,
                            focusedBorderColor = LivePlayerColors.Emerald,
                            unfocusedBorderColor = LivePlayerColors.BorderBright
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .onFocusEvent { if (it.isFocused) onFieldFocused() }
                    )
                }
            } else {
                Text(
                    text = "NINCS AKTÍV SESSION",
                    color = LivePlayerColors.Amber,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Black,
                    letterSpacing = 0.8.sp
                )
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = "A Coach-nak előbb el kell indítania egy sessiont a Web Coach böngészős felületen. A csapatod és mezszámod már most kiválaszthatod!",
                    color = Color(0xFFE2E8F0),
                    fontSize = 12.sp,
                    lineHeight = 17.sp
                )
            }
        }
    }
}

@Composable
private fun PlayerTeamAndNumberPicker(
    uiState: CoachDashboardUiState,
    selectedTeam: TeamColor?,
    selectedNumber: Int?,
    isLocked: Boolean,
    onSelectTeam: (TeamColor) -> Unit,
    onSelectNumber: (Int) -> Unit
) {
    Column(modifier = Modifier.fillMaxWidth()) {
        val headerTitle = when {
            selectedTeam != null && selectedNumber != null -> {
                val roleLabel = if (selectedNumber == 1) "Kapus" else "Játékos"
                "${selectedTeam.shortName} #$selectedNumber • $roleLabel"
            }
            selectedTeam != null -> "${selectedTeam.displayName} • Válassz számot"
            else -> "Játékos azonosító"
        }
        Text(
            text = headerTitle,
            style = MaterialTheme.typography.headlineSmall,
            color = LivePlayerColors.TextPrimary,
            fontWeight = FontWeight.ExtraBold
        )
        Text(
            text = "5v5 Kispálya • 1 kapus + 4 mezőnyjátékos / csapat",
            color = LivePlayerColors.TextSecondary,
            fontSize = 12.sp
        )

        Spacer(modifier = Modifier.height(14.dp))

        Text(
            text = "1. CSAPAT VÁLASZTÁS",
            color = LivePlayerColors.TextSecondary,
            fontSize = 11.sp,
            fontWeight = FontWeight.Bold,
            letterSpacing = 0.8.sp
        )
        Spacer(modifier = Modifier.height(8.dp))

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            TeamSelectionCard(
                team = TeamColor.WHITE,
                occupiedCount = uiState.occupiedCountForTeam(TeamColor.WHITE),
                isSelected = selectedTeam == TeamColor.WHITE,
                enabled = !isLocked,
                onClick = { onSelectTeam(TeamColor.WHITE) },
                modifier = Modifier.weight(1f)
            )
            TeamSelectionCard(
                team = TeamColor.BLACK,
                occupiedCount = uiState.occupiedCountForTeam(TeamColor.BLACK),
                isSelected = selectedTeam == TeamColor.BLACK,
                enabled = !isLocked,
                onClick = { onSelectTeam(TeamColor.BLACK) },
                modifier = Modifier.weight(1f)
            )
        }

        Spacer(modifier = Modifier.height(16.dp))

        Text(
            text = "2. POZÍCIÓ ÉS MEZSZÁM (1–5)",
            color = LivePlayerColors.TextSecondary,
            fontSize = 11.sp,
            fontWeight = FontWeight.Bold,
            letterSpacing = 0.8.sp
        )
        Spacer(modifier = Modifier.height(8.dp))

        val gkTaken = selectedTeam != null && uiState.isSlotTakenByOther(selectedTeam, 1)
        PlayerNumberSlotCard(
            number = 1,
            roleLabel = "Kapus (GK)",
            isGoalkeeper = true,
            isSelected = selectedNumber == 1,
            isTaken = gkTaken,
            enabled = !isLocked && selectedTeam != null && !gkTaken,
            selectedTeam = selectedTeam,
            onClick = { onSelectNumber(1) },
            modifier = Modifier.fillMaxWidth()
        )

        Spacer(modifier = Modifier.height(10.dp))

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            (2..3).forEach { number ->
                val taken = selectedTeam != null && uiState.isSlotTakenByOther(selectedTeam, number)
                PlayerNumberSlotCard(
                    number = number,
                    roleLabel = "Játékos",
                    isGoalkeeper = false,
                    isSelected = selectedNumber == number,
                    isTaken = taken,
                    enabled = !isLocked && selectedTeam != null && !taken,
                    selectedTeam = selectedTeam,
                    onClick = { onSelectNumber(number) },
                    modifier = Modifier.weight(1f)
                )
            }
        }
        Spacer(modifier = Modifier.height(10.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            (4..5).forEach { number ->
                val taken = selectedTeam != null && uiState.isSlotTakenByOther(selectedTeam, number)
                PlayerNumberSlotCard(
                    number = number,
                    roleLabel = "Játékos",
                    isGoalkeeper = false,
                    isSelected = selectedNumber == number,
                    isTaken = taken,
                    enabled = !isLocked && selectedTeam != null && !taken,
                    selectedTeam = selectedTeam,
                    onClick = { onSelectNumber(number) },
                    modifier = Modifier.weight(1f)
                )
            }
        }

        if (uiState.playerLockError != null) {
            Spacer(modifier = Modifier.height(12.dp))
            Text(
                text = uiState.playerLockError,
                color = LivePlayerColors.Red,
                fontSize = 13.sp,
                fontWeight = FontWeight.SemiBold,
                textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth()
            )
        }
    }
}

@Composable
private fun PlayerActionOrTelemetrySection(
    uiState: CoachDashboardUiState,
    isLocked: Boolean,
    hasActiveSession: Boolean,
    canLock: Boolean,
    livePulse: Float,
    onLock: () -> Unit,
    onUnlock: () -> Unit
) {
    Column(
        modifier = Modifier.fillMaxWidth(),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        if (!isLocked) {
            Button(
                onClick = onLock,
                enabled = canLock,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(56.dp),
                shape = RoundedCornerShape(16.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = LivePlayerColors.Emerald,
                    contentColor = Color(0xFF04140B),
                    disabledContainerColor = LivePlayerColors.SurfaceElevated,
                    disabledContentColor = LivePlayerColors.TextMuted
                )
            ) {
                Icon(Icons.Default.Lock, contentDescription = null, modifier = Modifier.size(20.dp))
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = if (hasActiveSession) "RÖGZÍTÉS ÉS GPS INDÍTÁSA" else "VÁRAKOZÁS AKTÍV SESSIONRE...",
                    fontWeight = FontWeight.Black,
                    fontSize = 13.sp,
                    letterSpacing = 0.4.sp
                )
            }
        } else {
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(18.dp),
                colors = CardDefaults.cardColors(containerColor = LivePlayerColors.SurfaceCard),
                border = BorderStroke(1.5.dp, LivePlayerColors.Emerald.copy(alpha = 0.65f))
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.Center
                    ) {
                        Box(
                            modifier = Modifier
                                .size(9.dp)
                                .alpha(livePulse)
                                .background(LivePlayerColors.Emerald, CircleShape)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = "ÉLŐ TELEMETRIA KÜLDÉS",
                            color = LivePlayerColors.Emerald,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Black,
                            letterSpacing = 1.sp
                        )
                    }

                    Spacer(modifier = Modifier.height(14.dp))

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        LiveMetricCard(
                            icon = Icons.Default.Favorite,
                            iconTint = LivePlayerColors.Red,
                            label = "PULZUS",
                            value = uiState.phoneHeartRate?.let { "$it" } ?: "--",
                            unit = "bpm",
                            modifier = Modifier.weight(1f)
                        )
                        LiveMetricCard(
                            icon = Icons.Default.Speed,
                            iconTint = LivePlayerColors.Amber,
                            label = "SEBESSÉG",
                            value = if (uiState.hasLocationData) {
                                String.format(Locale.US, "%.1f", uiState.phoneSpeedKmh)
                            } else "--",
                            unit = "km/h",
                            modifier = Modifier.weight(1f)
                        )
                        LiveMetricCard(
                            icon = Icons.Default.GpsFixed,
                            iconTint = if (uiState.hasLocationData) LivePlayerColors.Emerald else LivePlayerColors.TextMuted,
                            label = "TÁV",
                            value = if (uiState.hasLocationData) "${uiState.phoneDistanceMeters.toInt()}" else "--",
                            unit = "m",
                            modifier = Modifier.weight(1f)
                        )
                    }

                    Spacer(modifier = Modifier.height(12.dp))

                    Text(
                        text = uiState.phoneStatusMessage,
                        color = if (uiState.hasLocationData) LivePlayerColors.Emerald else LivePlayerColors.TextSecondary,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.SemiBold,
                        textAlign = TextAlign.Center
                    )
                    if (uiState.hasLocationData && uiState.phoneLatitude != null && uiState.phoneLongitude != null) {
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = String.format(
                                Locale.US,
                                "GPS: %.6f, %.6f",
                                uiState.phoneLatitude,
                                uiState.phoneLongitude
                            ),
                            color = LivePlayerColors.Sky,
                            fontFamily = FontFamily.Monospace,
                            fontSize = 11.sp,
                            textAlign = TextAlign.Center
                        )
                    }
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = uiState.backendStatusMessage,
                        color = LivePlayerColors.TextMuted,
                        fontSize = 11.sp,
                        textAlign = TextAlign.Center
                    )
                }
            }

            Spacer(modifier = Modifier.height(12.dp))

            OutlinedButton(
                onClick = onUnlock,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp),
                shape = RoundedCornerShape(14.dp),
                border = BorderStroke(1.dp, LivePlayerColors.Orange.copy(alpha = 0.8f))
            ) {
                Icon(
                    imageVector = Icons.Default.LockOpen,
                    contentDescription = null,
                    tint = LivePlayerColors.Orange,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = "FELOLDÁS (CSAPAT / SZÁM MÓDOSÍTÁSA)",
                    color = LivePlayerColors.Orange,
                    fontWeight = FontWeight.Bold,
                    fontSize = 12.sp
                )
            }
        }
    }
}

@Composable
private fun TeamSelectionCard(
    team: TeamColor,
    occupiedCount: Int,
    isSelected: Boolean,
    enabled: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val isWhite = team == TeamColor.WHITE
    val cardBg = when {
        isWhite && isSelected -> Color(0xFFF8FAFC)
        isWhite -> LivePlayerColors.SurfaceElevated
        isSelected -> Color(0xFF090D12)
        else -> LivePlayerColors.SurfaceCard
    }
    val contentColor = if (isWhite && isSelected) Color(0xFF0F172A) else LivePlayerColors.TextPrimary
    val borderColor = when {
        isSelected -> LivePlayerColors.Emerald
        isWhite -> Color.White.copy(alpha = 0.35f)
        else -> LivePlayerColors.BorderBright
    }

    Card(
        modifier = modifier
            .alpha(if (enabled || isSelected) 1f else 0.45f)
            .clip(RoundedCornerShape(16.dp))
            .clickable(enabled = enabled) { onClick() },
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = cardBg),
        border = BorderStroke(if (isSelected) 2.5.dp else 1.dp, borderColor)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 15.dp, horizontal = 12.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Surface(
                shape = CircleShape,
                color = if (isWhite) Color.White else Color(0xFF0B0F14),
                border = BorderStroke(2.dp, if (isWhite) Color(0xFFCBD5E1) else Color(0xFF94A3B8)),
                modifier = Modifier.size(38.dp)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    if (isSelected) {
                        Icon(
                            imageVector = Icons.Default.CheckCircle,
                            contentDescription = null,
                            tint = LivePlayerColors.Emerald,
                            modifier = Modifier.size(22.dp)
                        )
                    }
                }
            }
            Spacer(modifier = Modifier.height(8.dp))
            Text(
                text = if (isWhite) "FEHÉR" else "FEKETE",
                color = contentColor,
                fontWeight = FontWeight.Black,
                fontSize = 15.sp,
                letterSpacing = 0.8.sp
            )
            Text(
                text = "$occupiedCount/5 online",
                color = if (isWhite && isSelected) Color(0xFF475569) else LivePlayerColors.TextSecondary,
                fontSize = 11.sp
            )
        }
    }
}

@Composable
private fun PlayerNumberSlotCard(
    number: Int,
    roleLabel: String,
    isGoalkeeper: Boolean,
    isSelected: Boolean,
    isTaken: Boolean,
    enabled: Boolean,
    selectedTeam: TeamColor?,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val accentBg = when {
        isTaken -> Color(0xFF281619)
        isSelected && selectedTeam == TeamColor.WHITE -> Color(0xFFF1F5F9)
        isSelected -> Color(0xFF090D12)
        else -> LivePlayerColors.SurfaceCard
    }
    val textColor = when {
        isTaken -> Color(0xFFEF9A9A)
        isSelected && selectedTeam == TeamColor.WHITE -> Color(0xFF0F172A)
        else -> LivePlayerColors.TextPrimary
    }
    val borderColor = when {
        isTaken -> LivePlayerColors.Red.copy(alpha = 0.55f)
        isSelected -> LivePlayerColors.Emerald
        else -> LivePlayerColors.BorderSubtle
    }

    Card(
        modifier = modifier
            .alpha(if (enabled || isSelected) 1f else 0.5f)
            .clip(RoundedCornerShape(14.dp))
            .clickable(enabled = enabled) { onClick() },
        shape = RoundedCornerShape(14.dp),
        colors = CardDefaults.cardColors(containerColor = accentBg),
        border = BorderStroke(if (isSelected) 2.dp else 1.dp, borderColor)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center
        ) {
            if (isGoalkeeper) {
                Icon(
                    imageVector = Icons.Default.Shield,
                    contentDescription = null,
                    tint = if (isTaken) LivePlayerColors.Red else LivePlayerColors.Emerald,
                    modifier = Modifier.size(19.dp)
                )
                Spacer(modifier = Modifier.width(8.dp))
            }
            Text(
                text = "#$number",
                color = textColor,
                fontWeight = FontWeight.Black,
                fontSize = 18.sp
            )
            Spacer(modifier = Modifier.width(8.dp))
            Text(
                text = if (isTaken) "Foglalt" else roleLabel,
                color = if (isTaken) LivePlayerColors.Red else textColor.copy(alpha = 0.8f),
                fontSize = 13.sp,
                fontWeight = FontWeight.SemiBold
            )
        }
    }
}

@Composable
private fun LiveMetricCard(
    icon: ImageVector,
    iconTint: Color,
    label: String,
    value: String,
    unit: String,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(12.dp),
        color = LivePlayerColors.BgDeep,
        border = BorderStroke(1.dp, LivePlayerColors.BorderSubtle)
    ) {
        Column(
            modifier = Modifier.padding(vertical = 10.dp, horizontal = 8.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Icon(imageVector = icon, contentDescription = null, tint = iconTint, modifier = Modifier.size(18.dp))
            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = value,
                color = LivePlayerColors.TextPrimary,
                fontWeight = FontWeight.Black,
                fontSize = 18.sp,
                maxLines = 1
            )
            Text(
                text = "$label ($unit)",
                color = LivePlayerColors.TextMuted,
                fontSize = 9.sp,
                fontWeight = FontWeight.Bold,
                maxLines = 1
            )
        }
    }
}
