package com.example

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Logout
import androidx.compose.material.icons.filled.Build
import androidx.compose.material.icons.filled.EmojiEvents
import androidx.compose.material.icons.filled.Groups
import androidx.compose.material.icons.filled.VolumeOff
import androidx.compose.material.icons.filled.VolumeUp
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.credentials.CredentialManager
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.example.audio.SoundEngine
import com.example.audio.VoiceChatManager
import com.example.data.GameRepository
import com.example.data.authStateFlow
import com.example.data.signOut
import com.example.model.Difficulty
import com.example.model.GameMode
import com.example.ui.ArmoryScreen
import com.example.ui.AuthScreen
import com.example.ui.DeadzoneViewModel
import com.example.ui.GameArenaScreen
import com.example.ui.LobbyScreen
import com.example.ui.RankingsScreen
import com.example.ui.theme.AmberAccent
import com.example.ui.theme.CrimsonPrimary
import com.example.ui.theme.DeadzoneTheme
import com.example.ui.theme.GunmetalSurface
import com.example.ui.theme.ObsidianBg
import com.example.ui.theme.TacticalCyan
import com.google.firebase.Firebase
import com.google.firebase.auth.auth
import com.google.firebase.firestore.FirebaseFirestore

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            DeadzoneTheme {
                DeadzoneRoot()
            }
        }
    }
}

private enum class HubTab(val label: String) {
    LOBBY("Deploy"),
    ARMORY("Armory"),
    RANKINGS("Rankings")
}

@Composable
private fun DeadzoneRoot() {
    val currentUser by Firebase.auth.authStateFlow()
        .collectAsStateWithLifecycle(initialValue = Firebase.auth.currentUser)

    val user = currentUser
    if (user == null) {
        AuthScreen(onAuthSuccess = {})
    } else {
        key(user.uid) {
            AuthenticatedDeadzoneApp(
                currentUserId = user.uid,
                defaultCallsign = user.displayName ?: "Operator"
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun AuthenticatedDeadzoneApp(
    currentUserId: String,
    defaultCallsign: String
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val credentialManager = remember(context) { CredentialManager.create(context) }

    val viewModel: DeadzoneViewModel = viewModel(
        key = currentUserId,
        factory = viewModelFactory {
            initializer {
                val app = checkNotNull(this[APPLICATION_KEY])
                val dbId = app.getString(R.string.firestore_database_id)
                val db = FirebaseFirestore.getInstance(dbId)
                DeadzoneViewModel(GameRepository(db), currentUserId, defaultCallsign)
            }
        }
    )

    val soundEngine = remember(context) { SoundEngine(context) }
    val voiceManager = remember { VoiceChatManager() }
    DisposableEffect(Unit) {
        onDispose {
            voiceManager.release()
            soundEngine.release()
        }
    }

    val myRanking by viewModel.myRanking.collectAsStateWithLifecycle()
    val leaderboard by viewModel.leaderboard.collectAsStateWithLifecycle()
    val loadoutsMap by viewModel.loadoutsMap.collectAsStateWithLifecycle()
    val publicLobbies by viewModel.publicLobbies.collectAsStateWithLifecycle()
    val activeLobby by viewModel.activeLobby.collectAsStateWithLifecycle()
    val lobbyMembers by viewModel.lobbyMembers.collectAsStateWithLifecycle()
    val lobbyMessages by viewModel.lobbyMessages.collectAsStateWithLifecycle()
    val voicePackets by viewModel.voicePackets.collectAsStateWithLifecycle()
    val primaryWeaponId by viewModel.selectedPrimaryId.collectAsStateWithLifecycle()
    val secondaryWeaponId by viewModel.selectedSecondaryId.collectAsStateWithLifecycle()
    val isSavingLoadout by viewModel.isSavingLoadout.collectAsStateWithLifecycle()
    val actionMessage by viewModel.actionMessage.collectAsStateWithLifecycle()

    val micActive by voiceManager.micActive.collectAsStateWithLifecycle()
    val micLevel by voiceManager.micLevel.collectAsStateWithLifecycle()
    val isSpeaking by voiceManager.isSpeaking.collectAsStateWithLifecycle()

    var currentTab by remember { mutableStateOf(HubTab.LOBBY) }
    var sfxEnabled by remember { mutableStateOf(true) }
    var inArena by remember { mutableStateOf(false) }
    var arenaMode by remember { mutableStateOf(GameMode.SURVIVAL) }
    var arenaDifficulty by remember { mutableStateOf(Difficulty.VETERAN) }
    var arenaIsMultiplayer by remember { mutableStateOf(false) }

    val snackbarHostState = remember { SnackbarHostState() }

    LaunchedEffect(actionMessage) {
        val msg = actionMessage
        if (msg != null) {
            snackbarHostState.showSnackbar(msg)
            viewModel.clearMessage()
        }
    }

    // Keep squadUids synced on our member doc when new players join lobby
    LaunchedEffect(activeLobby?.memberUids) {
        val lobby = activeLobby
        if (lobby != null) {
            viewModel.syncSquadUidsOnMyMember(lobby)
        }
    }

    // Automatically launch all squad members when host switches lobby status to "playing"
    LaunchedEffect(activeLobby?.status) {
        val lobby = activeLobby
        if (lobby != null && lobby.status == "playing" && !inArena) {
            arenaMode = GameMode.entries.firstOrNull { it.id == lobby.mode } ?: GameMode.SURVIVAL
            arenaDifficulty = Difficulty.entries.firstOrNull { it.id == lobby.difficulty } ?: Difficulty.VETERAN
            arenaIsMultiplayer = true
            inArena = true
        }
    }

    // Play incoming voice chat packets from squadmates
    LaunchedEffect(voicePackets) {
        if (voicePackets.isNotEmpty()) {
            voiceManager.playIncomingPackets(currentUserId, voicePackets)
        }
    }

    fun handleMicToggle(enable: Boolean) {
        if (enable) {
            voiceManager.startCapture { seq, base64 ->
                viewModel.uploadVoicePacket(seq, base64)
            }
        } else {
            voiceManager.stopCapture()
        }
    }

    if (inArena) {
        GameArenaScreen(
            currentUserId = currentUserId,
            mode = arenaMode,
            difficulty = arenaDifficulty,
            loadoutsMap = loadoutsMap,
            primaryWeaponId = primaryWeaponId,
            secondaryWeaponId = secondaryWeaponId,
            lobbyMembers = lobbyMembers,
            isMultiplayer = arenaIsMultiplayer,
            micActive = micActive,
            isSpeaking = isSpeaking,
            soundEngine = soundEngine,
            onToggleMic = { handleMicToggle(it) },
            onSyncTelemetry = { speaking, inVeh, alive, x, z, angle, hp, kills, score ->
                viewModel.syncLobbyMemberInMatch(speaking, inVeh, alive, x, z, angle, hp, kills, score)
            },
            onMatchFinished = { kills, headshots, wave, won, rpEarned ->
                viewModel.finishMatchAndRecordStats(kills, headshots, wave, won, rpEarned)
            },
            onExitArena = {
                inArena = false
                if (arenaIsMultiplayer) {
                    viewModel.leaveLobby()
                }
            }
        )
        return
    }

    Scaffold(
        containerColor = ObsidianBg,
        snackbarHost = { SnackbarHost(snackbarHostState) },
        topBar = {
            TopAppBar(
                colors = TopAppBarDefaults.topAppBarColors(containerColor = GunmetalSurface),
                title = {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text("DEADZONE CITY", style = MaterialTheme.typography.titleLarge, color = CrimsonPrimary)
                        Spacer(Modifier.width(8.dp))
                        Text("HQ", style = MaterialTheme.typography.labelMedium, color = TacticalCyan)
                    }
                },
                actions = {
                    IconButton(
                        onClick = {
                            sfxEnabled = !sfxEnabled
                            soundEngine.sfxEnabled = sfxEnabled
                        }
                    ) {
                        Icon(
                            if (sfxEnabled) Icons.Default.VolumeUp else Icons.Default.VolumeOff,
                            contentDescription = "Toggle SFX",
                            tint = if (sfxEnabled) AmberAccent else MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    IconButton(
                        onClick = {
                            voiceManager.stopCapture()
                            signOut(credentialManager, scope)
                        },
                        modifier = Modifier.testTag("sign_out_button")
                    ) {
                        Icon(
                            Icons.AutoMirrored.Filled.Logout,
                            contentDescription = "Sign Out",
                            tint = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            )
        },
        bottomBar = {
            NavigationBar(
                containerColor = GunmetalSurface,
                modifier = Modifier.windowInsetsPadding(WindowInsets.navigationBars)
            ) {
                HubTab.entries.forEach { tab ->
                    val selected = currentTab == tab
                    val icon = when (tab) {
                        HubTab.LOBBY -> Icons.Default.Groups
                        HubTab.ARMORY -> Icons.Default.Build
                        HubTab.RANKINGS -> Icons.Default.EmojiEvents
                    }
                    NavigationBarItem(
                        selected = selected,
                        onClick = {
                            soundEngine.playUiTick()
                            currentTab = tab
                        },
                        icon = { Icon(icon, contentDescription = tab.label) },
                        label = { Text(tab.label, style = MaterialTheme.typography.labelMedium) },
                        colors = NavigationBarItemDefaults.colors(
                            selectedIconColor = CrimsonPrimary,
                            selectedTextColor = CrimsonPrimary,
                            indicatorColor = CrimsonPrimary.copy(alpha = 0.16f)
                        ),
                        modifier = Modifier.testTag("nav_tab_${tab.name.lowercase()}")
                    )
                }
            }
        }
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
        ) {
            when (currentTab) {
                HubTab.LOBBY -> LobbyScreen(
                    currentUserId = currentUserId,
                    publicLobbiesState = publicLobbies,
                    activeLobby = activeLobby,
                    lobbyMembers = lobbyMembers,
                    lobbyMessages = lobbyMessages,
                    micActive = micActive,
                    micLevel = micLevel,
                    isSpeaking = isSpeaking,
                    primaryWeaponId = primaryWeaponId,
                    onCreateLobby = { name, mode, diff, maxP, priv ->
                        viewModel.createLobby(name, mode, diff, maxP, priv)
                    },
                    onJoinLobby = { code -> viewModel.joinLobby(code) },
                    onLeaveLobby = { viewModel.leaveLobby() },
                    onToggleReady = { viewModel.toggleLobbyReady() },
                    onStartLobbyMatch = { viewModel.startLobbyMatch() },
                    onSendMessage = { viewModel.sendLobbyMessage(it) },
                    onToggleMic = { handleMicToggle(it) },
                    onLaunchSolo = { m, d ->
                        arenaMode = m
                        arenaDifficulty = d
                        arenaIsMultiplayer = false
                        inArena = true
                    },
                    onOpenArmory = { currentTab = HubTab.ARMORY }
                )

                HubTab.ARMORY -> ArmoryScreen(
                    loadoutsMap = loadoutsMap,
                    primaryWeaponId = primaryWeaponId,
                    secondaryWeaponId = secondaryWeaponId,
                    isSaving = isSavingLoadout,
                    soundEngine = soundEngine,
                    onSelectPrimary = { viewModel.selectPrimaryWeapon(it) },
                    onSelectSecondary = { viewModel.selectSecondaryWeapon(it) },
                    onSaveLoadout = { viewModel.saveWeaponLoadout(it) },
                    onDeployNow = {
                        arenaMode = GameMode.SURVIVAL
                        arenaDifficulty = Difficulty.VETERAN
                        arenaIsMultiplayer = false
                        inArena = true
                    }
                )

                HubTab.RANKINGS -> RankingsScreen(
                    currentUserId = currentUserId,
                    myRankingState = myRanking,
                    leaderboardState = leaderboard,
                    onUpdateCallsign = { viewModel.updateCallsign(it) }
                )
            }
        }
    }
}
