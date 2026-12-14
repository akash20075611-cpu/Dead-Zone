package com.example.ui

import android.Manifest
import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.DirectionsCar
import androidx.compose.material.icons.filled.Groups
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.MicOff
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Public
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import com.example.R
import com.example.model.Difficulty
import com.example.model.GameMode
import com.example.model.Lobby
import com.example.model.LobbyMember
import com.example.model.LobbyMessage
import com.example.model.UiState
import com.example.model.WeaponCatalog
import com.example.ui.theme.AmberAccent
import com.example.ui.theme.BioEmerald
import com.example.ui.theme.CrimsonPrimary
import com.example.ui.theme.GunmetalSurface
import com.example.ui.theme.ObsidianBg
import com.example.ui.theme.SteelBorder
import com.example.ui.theme.TacticalCyan
import com.example.ui.theme.TacticalSlate

@Composable
fun LobbyScreen(
    currentUserId: String,
    publicLobbiesState: UiState<List<Lobby>>,
    activeLobby: Lobby?,
    lobbyMembers: List<LobbyMember>,
    lobbyMessages: List<LobbyMessage>,
    micActive: Boolean,
    micLevel: Float,
    isSpeaking: Boolean,
    primaryWeaponId: String,
    onCreateLobby: (name: String, mode: String, difficulty: String, maxPlayers: Int, privateRoom: Boolean) -> Unit,
    onJoinLobby: (roomCode: String) -> Unit,
    onLeaveLobby: () -> Unit,
    onToggleReady: () -> Unit,
    onStartLobbyMatch: () -> Unit,
    onSendMessage: (String) -> Unit,
    onToggleMic: (granted: Boolean) -> Unit,
    onLaunchSolo: (GameMode, Difficulty) -> Unit,
    onOpenArmory: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    var showCreateDialog by remember { mutableStateOf(false) }
    var roomCodeInput by remember { mutableStateOf("") }
    var soloMode by remember { mutableStateOf(GameMode.SURVIVAL) }
    var soloDifficulty by remember { mutableStateOf(Difficulty.VETERAN) }

    val micPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        onToggleMic(granted)
    }

    fun requestMicToggle() {
        if (micActive) {
            onToggleMic(false)
        } else {
            val granted = ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.RECORD_AUDIO
            ) == PackageManager.PERMISSION_GRANTED
            if (granted) onToggleMic(true)
            else micPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
        }
    }

    if (activeLobby != null) {
        ActiveSquadLobbyView(
            currentUserId = currentUserId,
            lobby = activeLobby,
            members = lobbyMembers,
            messages = lobbyMessages,
            micActive = micActive,
            micLevel = micLevel,
            isSpeaking = isSpeaking,
            onToggleMic = { requestMicToggle() },
            onToggleReady = onToggleReady,
            onStartMatch = onStartLobbyMatch,
            onLeaveLobby = onLeaveLobby,
            onSendMessage = onSendMessage,
            onOpenArmory = onOpenArmory,
            modifier = modifier
        )
        return
    }

    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .background(ObsidianBg),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        // 1. Hero Quick Deploy Card (Solo City Center + Vehicle)
        item {
            Card(
                colors = CardDefaults.cardColors(containerColor = GunmetalSurface),
                shape = RoundedCornerShape(18.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .border(1.dp, SteelBorder, RoundedCornerShape(18.dp))
            ) {
                Box(modifier = Modifier.fillMaxWidth()) {
                    Image(
                        painter = painterResource(id = R.drawable.img_city_banner),
                        contentDescription = "City Center Combat Zone",
                        contentScale = ContentScale.Crop,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(150.dp)
                    )
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(150.dp)
                            .background(
                                Brush.verticalGradient(
                                    listOf(Color(0x330B0E14), GunmetalSurface)
                                )
                            )
                    )
                    Column(modifier = Modifier.padding(16.dp)) {
                        Spacer(Modifier.height(68.dp))
                        Text("CITY CENTER DEPLOYMENT", style = MaterialTheme.typography.headlineSmall)
                        Text(
                            "Equipped: ${WeaponCatalog.getWeapon(primaryWeaponId).name} + Armored Police SUV",
                            style = MaterialTheme.typography.bodyMedium,
                            color = TacticalCyan
                        )
                        Spacer(Modifier.height(10.dp))

                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            GameMode.entries.forEach { m ->
                                FilterChip(
                                    selected = soloMode == m,
                                    onClick = { soloMode = m },
                                    label = { Text(m.label, style = MaterialTheme.typography.labelSmall) }
                                )
                            }
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            Difficulty.entries.forEach { d ->
                                FilterChip(
                                    selected = soloDifficulty == d,
                                    onClick = { soloDifficulty = d },
                                    label = { Text(d.label, style = MaterialTheme.typography.labelSmall) }
                                )
                            }
                        }
                        Spacer(Modifier.height(10.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            Button(
                                onClick = { onLaunchSolo(soloMode, soloDifficulty) },
                                colors = ButtonDefaults.buttonColors(containerColor = CrimsonPrimary),
                                modifier = Modifier
                                    .weight(1.4f)
                                    .height(48.dp)
                                    .testTag("instant_deploy_button")
                            ) {
                                Icon(Icons.Default.PlayArrow, contentDescription = null)
                                Spacer(Modifier.width(6.dp))
                                Text("INSTANT DEPLOY", style = MaterialTheme.typography.labelLarge)
                            }
                            OutlinedButton(
                                onClick = onOpenArmory,
                                modifier = Modifier
                                    .weight(1f)
                                    .height(48.dp)
                            ) {
                                Text("ARMORY", style = MaterialTheme.typography.labelLarge)
                            }
                        }
                    }
                }
            }
        }

        // 2. Custom Multiplayer Lobby Controls (Create + Join by Code)
        item {
            Card(
                colors = CardDefaults.cardColors(containerColor = GunmetalSurface),
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .border(1.dp, SteelBorder, RoundedCornerShape(16.dp))
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column {
                            Text("MULTIPLAYER CUSTOM LOBBIES", style = MaterialTheme.typography.titleLarge)
                            Text("Co-op squads up to 4 players with voice chat", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        Button(
                            onClick = { showCreateDialog = true },
                            colors = ButtonDefaults.buttonColors(containerColor = AmberAccent, contentColor = ObsidianBg),
                            modifier = Modifier.testTag("create_lobby_button")
                        ) {
                            Icon(Icons.Default.Add, contentDescription = "Create Lobby", modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("CREATE", style = MaterialTheme.typography.labelLarge)
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        OutlinedTextField(
                            value = roomCodeInput,
                            onValueChange = { roomCodeInput = it.uppercase().take(10) },
                            label = { Text("Room Code (e.g. DZ4829)") },
                            singleLine = true,
                            modifier = Modifier
                                .weight(1f)
                                .testTag("room_code_input")
                        )
                        Button(
                            onClick = { if (roomCodeInput.isNotBlank()) onJoinLobby(roomCodeInput) },
                            enabled = roomCodeInput.trim().length >= 4,
                            modifier = Modifier
                                .height(54.dp)
                                .testTag("join_code_button")
                        ) {
                            Text("JOIN", style = MaterialTheme.typography.labelLarge)
                        }
                    }
                }
            }
        }

        // 3. Open Public Squad Lobbies List
        item {
            Text(
                text = "OPEN PUBLIC SQUADS",
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }

        when (publicLobbiesState) {
            is UiState.Loading -> {
                item {
                    Box(Modifier.fillMaxWidth().padding(24.dp), contentAlignment = Alignment.Center) {
                        CircularProgressIndicator()
                    }
                }
            }
            is UiState.Error -> {
                item {
                    Text(publicLobbiesState.message, color = CrimsonPrimary, style = MaterialTheme.typography.bodyMedium)
                }
            }
            is UiState.Success -> {
                val lobbies = publicLobbiesState.data
                if (lobbies.isEmpty()) {
                    item {
                        Surface(
                            color = GunmetalSurface,
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .border(1.dp, SteelBorder, RoundedCornerShape(14.dp))
                        ) {
                            Column(
                                modifier = Modifier.padding(24.dp),
                                horizontalAlignment = Alignment.CenterHorizontally
                            ) {
                                Icon(Icons.Default.Groups, contentDescription = null, tint = TacticalCyan, modifier = Modifier.size(36.dp))
                                Spacer(Modifier.height(8.dp))
                                Text("No open squads right now", style = MaterialTheme.typography.titleMedium)
                                Text(
                                    "Create a custom lobby to invite friends or deploy solo immediately.",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                } else {
                    items(lobbies, key = { it.roomCode }) { lobby ->
                        Surface(
                            color = GunmetalSurface,
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .border(1.dp, SteelBorder, RoundedCornerShape(14.dp))
                        ) {
                            Row(
                                modifier = Modifier.padding(14.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                        Text(lobby.name, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                                        Surface(color = TacticalSlate, shape = RoundedCornerShape(6.dp)) {
                                            Text(
                                                lobby.roomCode,
                                                style = MaterialTheme.typography.labelSmall,
                                                color = AmberAccent,
                                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                            )
                                        }
                                    }
                                    Text(
                                        "Host: ${lobby.hostCallsign} • ${lobby.mode.uppercase()} • ${lobby.difficulty.uppercase()} • ${lobby.memberUids.size}/${lobby.maxPlayers}",
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                Button(
                                    onClick = { onJoinLobby(lobby.roomCode) },
                                    enabled = lobby.status == "waiting" && lobby.memberUids.size < lobby.maxPlayers,
                                    modifier = Modifier.testTag("join_lobby_${lobby.roomCode}")
                                ) {
                                    Text(if (lobby.status == "playing") "LIVE" else "JOIN")
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    if (showCreateDialog) {
        CreateCustomLobbyDialog(
            onDismiss = { showCreateDialog = false },
            onCreate = { name, mode, diff, maxP, priv ->
                showCreateDialog = false
                onCreateLobby(name, mode, diff, maxP, priv)
            }
        )
    }
}

@Composable
private fun ActiveSquadLobbyView(
    currentUserId: String,
    lobby: Lobby,
    members: List<LobbyMember>,
    messages: List<LobbyMessage>,
    micActive: Boolean,
    micLevel: Float,
    isSpeaking: Boolean,
    onToggleMic: () -> Unit,
    onToggleReady: () -> Unit,
    onStartMatch: () -> Unit,
    onLeaveLobby: () -> Unit,
    onSendMessage: (String) -> Unit,
    onOpenArmory: () -> Unit,
    modifier: Modifier = Modifier
) {
    var chatInput by remember { mutableStateOf("") }
    val isHost = lobby.hostId == currentUserId
    val me = members.firstOrNull { it.userId == currentUserId }

    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .background(ObsidianBg),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // Lobby Header Card
        item {
            Card(
                colors = CardDefaults.cardColors(containerColor = GunmetalSurface),
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .border(1.dp, CrimsonPrimary.copy(alpha = 0.6f), RoundedCornerShape(16.dp))
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column {
                            Text(lobby.name, style = MaterialTheme.typography.headlineSmall)
                            Text(
                                "CODE: ${lobby.roomCode} • ${lobby.mode.uppercase()} • ${lobby.difficulty.uppercase()}",
                                style = MaterialTheme.typography.labelMedium,
                                color = AmberAccent
                            )
                        }
                        Icon(
                            if (lobby.privateRoom) Icons.Default.Lock else Icons.Default.Public,
                            contentDescription = null,
                            tint = TacticalCyan
                        )
                    }

                    Spacer(Modifier.height(12.dp))

                    // Voice Chat Bar
                    Surface(
                        color = TacticalSlate,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.padding(12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                                Icon(
                                    if (micActive) Icons.Default.Mic else Icons.Default.MicOff,
                                    contentDescription = "Voice Chat Mic",
                                    tint = if (isSpeaking) BioEmerald else if (micActive) TacticalCyan else MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                Spacer(Modifier.width(10.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        if (micActive) (if (isSpeaking) "VOICE TRANSMITTING" else "MIC LIVE (SQUAD VOICE)") else "VOICE MUTED",
                                        style = MaterialTheme.typography.labelMedium,
                                        color = if (isSpeaking) BioEmerald else MaterialTheme.colorScheme.onBackground
                                    )
                                    LinearProgressIndicator(
                                        progress = { if (micActive) micLevel else 0f },
                                        color = BioEmerald,
                                        trackColor = ObsidianBg,
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(top = 4.dp)
                                            .height(4.dp)
                                            .clip(RoundedCornerShape(2.dp))
                                    )
                                }
                            }
                            Spacer(Modifier.width(10.dp))
                            OutlinedButton(
                                onClick = onToggleMic,
                                modifier = Modifier.testTag("lobby_voice_toggle")
                            ) {
                                Text(if (micActive) "MUTE" else "TALK")
                            }
                        }
                    }

                    Spacer(Modifier.height(12.dp))

                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        if (isHost) {
                            Button(
                                onClick = onStartMatch,
                                colors = ButtonDefaults.buttonColors(containerColor = CrimsonPrimary),
                                modifier = Modifier
                                    .weight(1.3f)
                                    .height(48.dp)
                                    .testTag("start_lobby_match_button")
                            ) {
                                Text("DEPLOY SQUAD", style = MaterialTheme.typography.labelLarge)
                            }
                        } else {
                            Button(
                                onClick = onToggleReady,
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = if (me?.ready == true) BioEmerald else AmberAccent,
                                    contentColor = ObsidianBg
                                ),
                                modifier = Modifier
                                    .weight(1.3f)
                                    .height(48.dp)
                            ) {
                                Text(if (me?.ready == true) "READY ✓" else "READY UP", style = MaterialTheme.typography.labelLarge)
                            }
                        }
                        OutlinedButton(onClick = onOpenArmory, modifier = Modifier.weight(0.9f).height(48.dp)) {
                            Text("ARMORY")
                        }
                        OutlinedButton(onClick = onLeaveLobby, modifier = Modifier.height(48.dp)) {
                            Text("LEAVE")
                        }
                    }
                }
            }
        }

        // Squad Roster
        item {
            Text("SQUAD ROSTER (${members.size}/${lobby.maxPlayers})", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }

        items(members, key = { it.userId }) { m ->
            Surface(
                color = GunmetalSurface,
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .border(
                        1.dp,
                        if (m.speaking) BioEmerald else SteelBorder,
                        RoundedCornerShape(12.dp)
                    )
            ) {
                Row(
                    modifier = Modifier.padding(12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(
                            modifier = Modifier
                                .size(36.dp)
                                .clip(CircleShape)
                                .background(if (m.speaking) BioEmerald.copy(alpha = 0.2f) else TacticalSlate),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                if (m.speaking) Icons.Default.Mic else Icons.Default.DirectionsCar,
                                contentDescription = null,
                                tint = if (m.speaking) BioEmerald else TacticalCyan,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                        Spacer(Modifier.width(10.dp))
                        Column {
                            Text(
                                text = m.callsign + if (m.userId == lobby.hostId) " (HOST)" else "",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = "${WeaponCatalog.getWeapon(m.weaponId).name} • ${WeaponCatalog.getSkin(m.skinId).name}",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                    if (m.ready) {
                        Icon(Icons.Default.CheckCircle, contentDescription = "Ready", tint = BioEmerald)
                    }
                }
            }
        }

        // Squad Tactical Text Comms
        item {
            Text("TACTICAL SQUAD CHAT", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }

        items(messages, key = { it.id }) { msg ->
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 2.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text("${msg.callsign}:", style = MaterialTheme.typography.labelMedium, color = TacticalCyan)
                Text(msg.text, style = MaterialTheme.typography.bodyMedium)
            }
        }

        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                OutlinedTextField(
                    value = chatInput,
                    onValueChange = { chatInput = it.take(200) },
                    label = { Text("Squad message...") },
                    singleLine = true,
                    modifier = Modifier.weight(1f)
                )
                IconButton(
                    onClick = {
                        if (chatInput.isNotBlank()) {
                            onSendMessage(chatInput)
                            chatInput = ""
                        }
                    },
                    modifier = Modifier
                        .size(48.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .background(CrimsonPrimary)
                ) {
                    Icon(Icons.AutoMirrored.Filled.Send, contentDescription = "Send", tint = Color.White)
                }
            }
        }
    }
}

@Composable
private fun CreateCustomLobbyDialog(
    onDismiss: () -> Unit,
    onCreate: (name: String, mode: String, difficulty: String, maxPlayers: Int, privateRoom: Boolean) -> Unit
) {
    var name by remember { mutableStateOf("Downtown Purge") }
    var mode by remember { mutableStateOf(GameMode.SURVIVAL) }
    var diff by remember { mutableStateOf(Difficulty.VETERAN) }
    var maxPlayers by remember { mutableIntStateOf(4) }
    var privateRoom by remember { mutableStateOf(false) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("CREATE CUSTOM LOBBY", style = MaterialTheme.typography.titleLarge) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it.take(40) },
                    label = { Text("Lobby Name") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Text("Mode", style = MaterialTheme.typography.labelMedium)
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    GameMode.entries.forEach { m ->
                        FilterChip(
                            selected = mode == m,
                            onClick = { mode = m },
                            label = { Text(m.label, style = MaterialTheme.typography.labelSmall) }
                        )
                    }
                }
                Text("Difficulty", style = MaterialTheme.typography.labelMedium)
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Difficulty.entries.forEach { d ->
                        FilterChip(
                            selected = diff == d,
                            onClick = { diff = d },
                            label = { Text(d.label, style = MaterialTheme.typography.labelSmall) }
                        )
                    }
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Max Squad Size: $maxPlayers", style = MaterialTheme.typography.bodyMedium)
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        listOf(2, 3, 4).forEach { count ->
                            FilterChip(
                                selected = maxPlayers == count,
                                onClick = { maxPlayers = count },
                                label = { Text("$count") }
                            )
                        }
                    }
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Private Room (Code Only)", style = MaterialTheme.typography.bodyMedium)
                    Switch(checked = privateRoom, onCheckedChange = { privateRoom = it })
                }
            }
        },
        confirmButton = {
            Button(onClick = { onCreate(name, mode.id, diff.id, maxPlayers, privateRoom) }) {
                Text("CREATE")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("CANCEL") }
        }
    )
}
