package com.example.ui

import android.Manifest
import android.content.pm.PackageManager
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CenterFocusStrong
import androidx.compose.material.icons.filled.DirectionsCar
import androidx.compose.material.icons.filled.ExitToApp
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.MicOff
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.SwapHoriz
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import com.example.audio.SoundEngine
import com.example.game.City3DCanvas
import com.example.game.CityMap
import com.example.game.ControlInput
import com.example.game.FirstPersonWeaponOverlay
import com.example.game.GameEngine
import com.example.game.GameSnapshot
import com.example.game.ReloadStage
import com.example.model.Difficulty
import com.example.model.GameMode
import com.example.model.LobbyMember
import com.example.model.WeaponCatalog
import com.example.model.WeaponLoadout
import com.example.ui.theme.AmberAccent
import com.example.ui.theme.BioEmerald
import com.example.ui.theme.CrimsonPrimary
import com.example.ui.theme.GunmetalSurface
import com.example.ui.theme.ObsidianBg
import com.example.ui.theme.SteelBorder
import com.example.ui.theme.TacticalCyan
import com.example.ui.theme.TacticalSlate
import kotlinx.coroutines.delay
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.sin

@Composable
fun GameArenaScreen(
    currentUserId: String,
    mode: GameMode,
    difficulty: Difficulty,
    loadoutsMap: Map<String, WeaponLoadout>,
    primaryWeaponId: String,
    secondaryWeaponId: String,
    lobbyMembers: List<LobbyMember>,
    isMultiplayer: Boolean,
    micActive: Boolean,
    isSpeaking: Boolean,
    soundEngine: SoundEngine,
    onToggleMic: (Boolean) -> Unit,
    onSyncTelemetry: (speaking: Boolean, inVehicle: Boolean, alive: Boolean, x: Double, z: Double, angle: Double, hp: Long, kills: Long, score: Long) -> Unit,
    onMatchFinished: (kills: Int, headshots: Int, wave: Int, won: Boolean, rpEarned: Int) -> Unit,
    onExitArena: () -> Unit
) {
    val context = LocalContext.current

    val engine = remember(mode, difficulty, primaryWeaponId, secondaryWeaponId) {
        GameEngine(
            mode = mode,
            difficulty = difficulty,
            loadouts = loadoutsMap,
            primaryWeaponId = primaryWeaponId,
            secondaryWeaponId = secondaryWeaponId,
            onAudio = { event -> soundEngine.handleEvent(event) }
        )
    }

    LaunchedEffect(loadoutsMap) {
        engine.updateLoadouts(loadoutsMap)
    }

    LaunchedEffect(lobbyMembers) {
        engine.updateRemoteMembers(currentUserId, lobbyMembers)
    }

    var snapshot by remember { mutableStateOf(GameSnapshot()) }
    var isPaused by remember { mutableStateOf(false) }
    var statsSubmitted by remember { mutableStateOf(false) }

    // Touch input states
    var stickX by remember { mutableFloatStateOf(0f) }
    var stickY by remember { mutableFloatStateOf(0f) }
    var stickTouchActive by remember { mutableStateOf(false) }
    var stickOrigin by remember { mutableStateOf(Offset.Zero) }
    var stickThumb by remember { mutableStateOf(Offset.Zero) }

    var pendingLookX by remember { mutableFloatStateOf(0f) }
    var pendingLookY by remember { mutableFloatStateOf(0f) }
    var firingHeld by remember { mutableStateOf(false) }
    var adsToggled by remember { mutableStateOf(false) }

    // Driving controls
    var steerLeft by remember { mutableStateOf(false) }
    var steerRight by remember { mutableStateOf(false) }
    var gasHeld by remember { mutableStateOf(false) }
    var brakeHeld by remember { mutableStateOf(false) }
    var boostHeld by remember { mutableStateOf(false) }

    // Accessibility / Control Preferences
    var lookSensitivity by remember { mutableFloatStateOf(1.0f) }
    var autoFireEnabled by remember { mutableStateOf(true) }
    var aimAssistEnabled by remember { mutableStateOf(true) }

    val micPermLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        onToggleMic(granted)
    }

    BackHandler {
        isPaused = !isPaused
    }

    // Main 60Hz VSync Frame Loop
    LaunchedEffect(engine, isPaused) {
        var lastNs = 0L
        while (!isPaused) {
            withFrameNanos { frameNs ->
                if (lastNs == 0L) lastNs = frameNs
                val dt = ((frameNs - lastNs) / 1_000_000_000f).coerceIn(0.001f, 0.05f)
                lastNs = frameNs

                val dxLook = pendingLookX
                val dyLook = pendingLookY
                pendingLookX = 0f
                pendingLookY = 0f

                val steerVal = (if (steerRight) 1f else 0f) - (if (steerLeft) 1f else 0f)
                snapshot = engine.step(
                    dtRaw = dt,
                    controls = ControlInput(
                        moveX = stickX,
                        moveY = stickY,
                        lookDeltaX = dxLook,
                        lookDeltaY = dyLook,
                        firing = firingHeld,
                        ads = adsToggled,
                        gas = if (gasHeld) 1f else 0f,
                        brake = if (brakeHeld) 1f else 0f,
                        steer = steerVal,
                        boost = boostHeld,
                        autoFireEnabled = autoFireEnabled,
                        aimAssistEnabled = aimAssistEnabled
                    )
                )
            }
        }
    }

    // Multiplayer squad telemetry heartbeat
    LaunchedEffect(isMultiplayer, snapshot.gameOver) {
        if (isMultiplayer) {
            while (!snapshot.gameOver) {
                onSyncTelemetry(
                    isSpeaking,
                    snapshot.inVehicle,
                    !snapshot.gameOver,
                    snapshot.playerX.toDouble(),
                    snapshot.playerZ.toDouble(),
                    snapshot.playerAngle.toDouble(),
                    snapshot.playerHp.toLong(),
                    snapshot.kills.toLong(),
                    snapshot.score.toLong()
                )
                delay(480)
            }
        }
    }

    // Auto upload ranking stats when defeated or extracted
    fun computeRpEarned(snap: GameSnapshot, extracted: Boolean): Int {
        val raw = (snap.kills * 12 + snap.headshots * 8 + snap.roadkills * 10 + (snap.wave - 1) * 45 + if (extracted) 90 else 20)
        return (raw * difficulty.rpMult).toInt().coerceAtLeast(15)
    }

    LaunchedEffect(snapshot.gameOver) {
        if (snapshot.gameOver && !statsSubmitted) {
            statsSubmitted = true
            val rp = computeRpEarned(snapshot, extracted = false)
            onMatchFinished(snapshot.kills, snapshot.headshots, snapshot.wave, false, rp)
        }
    }

    val activeLoadout = loadoutsMap[snapshot.weaponState.weaponId] ?: WeaponLoadout(weaponId = snapshot.weaponState.weaponId)
    val activeSpec = WeaponCatalog.getWeapon(snapshot.weaponState.weaponId)
    val activeStats = WeaponCatalog.computeEffectiveStats(activeSpec, activeLoadout)

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(ObsidianBg)
    ) {
        // 1. 3D City Center + Zombie + Vehicle Canvas
        City3DCanvas(
            snapshot = snapshot,
            adsZoom = activeStats.adsZoom,
            modifier = Modifier.fillMaxSize()
        )

        // 2. First-Person Gun Viewmodel + Reload Animation + Optic Sight
        if (!snapshot.inVehicle) {
            FirstPersonWeaponOverlay(
                snapshot = snapshot,
                loadout = activeLoadout,
                modifier = Modifier.fillMaxSize()
            )
        }

        // 3. Red Damage Vignette
        if (snapshot.damageVignette > 0.02f) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .border(
                        width = (18f * snapshot.damageVignette).dp,
                        color = CrimsonPrimary.copy(alpha = snapshot.damageVignette * 0.65f)
                    )
            )
        }

        // 4. Right-Half Smooth Aim Touch Zone (when on foot)
        if (!snapshot.inVehicle) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .pointerInput(lookSensitivity) {
                        detectDragGestures { change, dragAmount ->
                            change.consume()
                            val sens = 0.0042f * lookSensitivity * (1f - snapshot.adsProgress * 0.42f)
                            pendingLookX += dragAmount.x * sens
                            pendingLookY += dragAmount.y * sens * 0.7f
                        }
                    }
            )
        }

        // 5. Dynamic Crosshair & Hitmarker (when on foot)
        if (!snapshot.inVehicle) {
            CrosshairAndHitmarkerOverlay(
                spread = snapshot.crosshairSpread,
                adsProgress = snapshot.adsProgress,
                hitmarkerTimer = snapshot.hitmarkerTimer,
                hitmarkerHeadshot = snapshot.hitmarkerHeadshot,
                modifier = Modifier.fillMaxSize()
            )
        }

        // 6. Floating Hit / Kill Feed Banner
        Column(
            modifier = Modifier
                .align(Alignment.Center)
                .padding(bottom = 140.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            if (snapshot.waveBannerTimer > 0f) {
                Surface(
                    color = CrimsonPrimary.copy(alpha = 0.85f),
                    shape = RoundedCornerShape(10.dp)
                ) {
                    Text(
                        text = "WAVE ${snapshot.wave} • ${snapshot.modeLabel.uppercase()}",
                        style = MaterialTheme.typography.titleLarge,
                        color = Color.White,
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp)
                    )
                }
            }
            snapshot.floatingHits.takeLast(3).forEach { hit ->
                Text(
                    text = hit.text,
                    style = MaterialTheme.typography.labelLarge,
                    color = if (hit.isHeadshot) AmberAccent else Color.White
                )
            }
        }

        // 7. Top Tactical HUD (Mini-Radar + Wave/Score + HP/Armor + Pause/Voice)
        Box(
            modifier = Modifier
                .fillMaxSize()
                .windowInsetsPadding(WindowInsets.safeDrawing)
                .padding(12.dp)
        ) {
            // Top-Left: Mini-Radar + Wave Counter
            Row(
                modifier = Modifier.align(Alignment.TopStart),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.Top
            ) {
                CityMiniRadar(snapshot = snapshot, modifier = Modifier.size(92.dp))
                Surface(
                    color = ObsidianBg.copy(alpha = 0.75f),
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier.border(1.dp, SteelBorder, RoundedCornerShape(10.dp))
                ) {
                    Column(modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)) {
                        Text("WAVE ${snapshot.wave}", style = MaterialTheme.typography.labelLarge, color = CrimsonPrimary)
                        Text("HOSTILES: ${snapshot.waveZombiesRemaining}", style = MaterialTheme.typography.labelSmall, color = Color.White)
                        Text("SCORE: ${snapshot.score}", style = MaterialTheme.typography.labelSmall, color = AmberAccent)
                    }
                }
            }

            // Top-Right: HP/Armor Bars + Voice + Pause
            Row(
                modifier = Modifier.align(Alignment.TopEnd),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.Top
            ) {
                Surface(
                    color = ObsidianBg.copy(alpha = 0.78f),
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier
                        .width(136.dp)
                        .border(1.dp, SteelBorder, RoundedCornerShape(10.dp))
                ) {
                    Column(modifier = Modifier.padding(8.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text("HP ${snapshot.playerHp}", style = MaterialTheme.typography.labelSmall, color = BioEmerald)
                        LinearProgressIndicator(
                            progress = { snapshot.playerHp / 100f },
                            color = if (snapshot.playerHp > 35) BioEmerald else CrimsonPrimary,
                            trackColor = TacticalSlate,
                            modifier = Modifier.fillMaxWidth().height(5.dp).clip(RoundedCornerShape(3.dp))
                        )
                        Text("ARMOR ${snapshot.armor}", style = MaterialTheme.typography.labelSmall, color = TacticalCyan)
                        LinearProgressIndicator(
                            progress = { snapshot.armor / 100f },
                            color = TacticalCyan,
                            trackColor = TacticalSlate,
                            modifier = Modifier.fillMaxWidth().height(4.dp).clip(RoundedCornerShape(2.dp))
                        )
                    }
                }

                if (isMultiplayer) {
                    IconButton(
                        onClick = {
                            if (micActive) onToggleMic(false)
                            else {
                                val granted = ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED
                                if (granted) onToggleMic(true) else micPermLauncher.launch(Manifest.permission.RECORD_AUDIO)
                            }
                        },
                        modifier = Modifier
                            .size(48.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .background(if (isSpeaking) BioEmerald else ObsidianBg.copy(alpha = 0.8f))
                            .border(1.dp, SteelBorder, RoundedCornerShape(12.dp))
                    ) {
                        Icon(
                            if (micActive) Icons.Default.Mic else Icons.Default.MicOff,
                            contentDescription = "Voice Chat",
                            tint = Color.White
                        )
                    }
                }

                IconButton(
                    onClick = { isPaused = true },
                    modifier = Modifier
                        .size(48.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(ObsidianBg.copy(alpha = 0.8f))
                        .border(1.dp, SteelBorder, RoundedCornerShape(12.dp))
                        .testTag("arena_pause_button")
                ) {
                    Icon(Icons.Default.Pause, contentDescription = "Pause", tint = Color.White)
                }
            }

            // 8. Bottom Controls: Either ON-FOOT FPS or DRIVING ARMORED SUV
            if (snapshot.inVehicle) {
                // Vehicle Dashboard Speedometer Top-Center
                Surface(
                    color = ObsidianBg.copy(alpha = 0.82f),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .align(Alignment.TopCenter)
                        .padding(top = 56.dp)
                        .border(1.dp, TacticalCyan.copy(alpha = 0.6f), RoundedCornerShape(12.dp))
                ) {
                    val kmh = (abs(snapshot.car.speed) * 9.5f).toInt()
                    Row(
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp),
                        horizontalArrangement = Arrangement.spacedBy(14.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("$kmh KM/H", style = MaterialTheme.typography.titleLarge, color = TacticalCyan)
                        Text("SUV HP ${snapshot.car.hp}", style = MaterialTheme.typography.labelMedium, color = AmberAccent)
                        Text("NITRO ${snapshot.car.boostFuel.toInt()}%", style = MaterialTheme.typography.labelSmall, color = BioEmerald)
                    }
                }

                // Bottom-Left Steering Buttons
                Row(
                    modifier = Modifier
                        .align(Alignment.BottomStart)
                        .padding(8.dp),
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    HoldControlButton(
                        label = "◀",
                        active = steerLeft,
                        onPressChanged = { steerLeft = it },
                        color = GunmetalSurface,
                        sizeDp = 72
                    )
                    HoldControlButton(
                        label = "▶",
                        active = steerRight,
                        onPressChanged = { steerRight = it },
                        color = GunmetalSurface,
                        sizeDp = 72
                    )
                }

                // Bottom-Right Vehicle Pedals + Exit SUV
                Column(
                    modifier = Modifier
                        .align(Alignment.BottomEnd)
                        .padding(8.dp),
                    horizontalAlignment = Alignment.End,
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedButton(
                            onClick = { engine.honkHorn() },
                            modifier = Modifier.height(48.dp)
                        ) { Text("HORN") }
                        Button(
                            onClick = { engine.toggleVehicle() },
                            colors = ButtonDefaults.buttonColors(containerColor = AmberAccent, contentColor = ObsidianBg),
                            modifier = Modifier.height(48.dp).testTag("exit_vehicle_button")
                        ) {
                            Icon(Icons.Default.ExitToApp, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("EXIT SUV")
                        }
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        HoldControlButton(
                            label = "REV",
                            active = brakeHeld,
                            onPressChanged = { brakeHeld = it },
                            color = CrimsonMutedBox,
                            sizeDp = 64
                        )
                        HoldControlButton(
                            label = "NITRO",
                            active = boostHeld,
                            onPressChanged = { boostHeld = it },
                            color = TacticalCyan.copy(alpha = 0.85f),
                            sizeDp = 64
                        )
                        HoldControlButton(
                            label = "GAS",
                            active = gasHeld,
                            onPressChanged = { gasHeld = it },
                            color = BioEmerald,
                            sizeDp = 76
                        )
                    }
                }
            } else {
                // ON-FOOT LEFT FLOATING THUMBSTICK ZONE
                Box(
                    modifier = Modifier
                        .align(Alignment.BottomStart)
                        .size(width = 190.dp, height = 220.dp)
                        .pointerInput(Unit) {
                            awaitEachGesture {
                                val down = awaitFirstDown(requireUnconsumed = false)
                                stickTouchActive = true
                                stickOrigin = down.position
                                stickThumb = down.position
                                val maxR = 110f
                                while (true) {
                                    val event = awaitPointerEvent()
                                    val ptr = event.changes.firstOrNull { it.id == down.id }
                                    if (ptr == null || !ptr.pressed) {
                                        stickTouchActive = false
                                        stickX = 0f
                                        stickY = 0f
                                        break
                                    }
                                    ptr.consume()
                                    val dx = ptr.position.x - stickOrigin.x
                                    val dy = ptr.position.y - stickOrigin.y
                                    val d = hypot(dx.toDouble(), dy.toDouble()).toFloat()
                                    val clamped = d.coerceAtMost(maxR)
                                    val nx = if (d > 1f) dx / d else 0f
                                    val ny = if (d > 1f) dy / d else 0f
                                    stickX = (nx * clamped) / maxR
                                    stickY = (ny * clamped) / maxR
                                    stickThumb = Offset(stickOrigin.x + nx * clamped, stickOrigin.y + ny * clamped)
                                }
                            }
                        }
                ) {
                    Canvas(modifier = Modifier.fillMaxSize()) {
                        val baseCenter = if (stickTouchActive) stickOrigin else Offset(size.width * 0.44f, size.height * 0.58f)
                        val knobCenter = if (stickTouchActive) stickThumb else baseCenter
                        drawCircle(
                            color = Color.White.copy(alpha = 0.16f),
                            radius = 74f,
                            center = baseCenter,
                            style = Stroke(width = 3f)
                        )
                        drawCircle(
                            color = Color.White.copy(alpha = 0.42f),
                            radius = 32f,
                            center = knobCenter
                        )
                    }
                }

                // Enter SUV Contextual Prompt Button
                if (snapshot.nearVehicle) {
                    Button(
                        onClick = { engine.toggleVehicle() },
                        colors = ButtonDefaults.buttonColors(containerColor = AmberAccent, contentColor = ObsidianBg),
                        modifier = Modifier
                            .align(Alignment.BottomCenter)
                            .padding(bottom = 94.dp)
                            .height(48.dp)
                            .testTag("enter_vehicle_button")
                    ) {
                        Icon(Icons.Default.DirectionsCar, contentDescription = "Drive SUV")
                        Spacer(Modifier.width(6.dp))
                        Text("DRIVE ARMORED SUV", style = MaterialTheme.typography.labelLarge)
                    }
                }

                // Bottom-Center Weapon & Ammo Bar
                Surface(
                    color = ObsidianBg.copy(alpha = 0.82f),
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .padding(bottom = 8.dp)
                        .border(1.dp, SteelBorder, RoundedCornerShape(14.dp))
                        .clickable { engine.switchWeapon() }
                        .testTag("hud_weapon_switch")
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Icon(Icons.Default.SwapHoriz, contentDescription = "Switch Weapon", tint = TacticalCyan, modifier = Modifier.size(20.dp))
                        Column {
                            Text(activeSpec.name, style = MaterialTheme.typography.labelMedium, color = Color.White)
                            val ammoText = if (snapshot.weaponState.reloadStage != ReloadStage.NONE) {
                                when (snapshot.weaponState.reloadStage) {
                                    ReloadStage.MAG_OUT -> "EJECTING MAG..."
                                    ReloadStage.MAG_IN -> "LOADING MAG..."
                                    ReloadStage.BOLT_RACK -> "RACKING BOLT..."
                                    ReloadStage.SHELL_INSERT -> "LOADING SHELL..."
                                    ReloadStage.NONE -> ""
                                }
                            } else {
                                "${snapshot.weaponState.ammoInMag} / ${snapshot.weaponState.reserveAmmo}"
                            }
                            Text(ammoText, style = MaterialTheme.typography.titleMedium, color = AmberAccent, fontWeight = FontWeight.Bold)
                        }
                    }
                }

                // Bottom-Right Combat Buttons (ADS, Reload, FIRE)
                Column(
                    modifier = Modifier
                        .align(Alignment.BottomEnd)
                        .padding(8.dp),
                    horizontalAlignment = Alignment.End,
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        IconButton(
                            onClick = { adsToggled = !adsToggled },
                            modifier = Modifier
                                .size(54.dp)
                                .clip(CircleShape)
                                .background(if (adsToggled) TacticalCyan else ObsidianBg.copy(alpha = 0.82f))
                                .border(2.dp, TacticalCyan, CircleShape)
                                .testTag("hud_ads_button")
                        ) {
                            Icon(
                                Icons.Default.CenterFocusStrong,
                                contentDescription = "Aim Down Sights",
                                tint = if (adsToggled) ObsidianBg else Color.White
                            )
                        }

                        IconButton(
                            onClick = { engine.startReload() },
                            modifier = Modifier
                                .size(54.dp)
                                .clip(CircleShape)
                                .background(ObsidianBg.copy(alpha = 0.82f))
                                .border(2.dp, AmberAccent, CircleShape)
                                .testTag("hud_reload_button")
                        ) {
                            Icon(Icons.Default.Refresh, contentDescription = "Reload", tint = AmberAccent)
                        }
                    }

                    // Ergonomic Hold-to-Fire Trigger
                    HoldControlButton(
                        label = "FIRE",
                        active = firingHeld,
                        onPressChanged = { firingHeld = it },
                        color = CrimsonPrimary,
                        sizeDp = 82
                    )
                }
            }
        }

        // 9. Pause & Control Sensitivity / Easy-Handle Settings Dialog
        if (isPaused && !snapshot.gameOver) {
            AlertDialog(
                onDismissRequest = { isPaused = false },
                title = { Text("TACTICAL PAUSE", style = MaterialTheme.typography.titleLarge) },
                text = {
                    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        Text("Look Sensitivity: ${String.format("%.1f", lookSensitivity)}x")
                        Slider(
                            value = lookSensitivity,
                            onValueChange = { lookSensitivity = it },
                            valueRange = 0.4f..2.2f
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text("Auto-Fire on Target Lock")
                            Switch(checked = autoFireEnabled, onCheckedChange = { autoFireEnabled = it })
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text("Magnetic Aim Assist")
                            Switch(checked = aimAssistEnabled, onCheckedChange = { aimAssistEnabled = it })
                        }
                    }
                },
                confirmButton = {
                    Button(onClick = { isPaused = false }) { Text("RESUME") }
                },
                dismissButton = {
                    OutlinedButton(
                        onClick = {
                            if (!statsSubmitted && snapshot.kills > 0) {
                                statsSubmitted = true
                                val rp = computeRpEarned(snapshot, extracted = true)
                                onMatchFinished(snapshot.kills, snapshot.headshots, snapshot.wave, true, rp)
                            }
                            onExitArena()
                        }
                    ) { Text("EXTRACT & SAVE RP") }
                }
            )
        }

        // 10. Game Over / Extraction Summary Modal
        if (snapshot.gameOver) {
            val rpEarned = computeRpEarned(snapshot, extracted = false)
            AlertDialog(
                onDismissRequest = {},
                title = { Text("OPERATOR DOWN", style = MaterialTheme.typography.headlineSmall, color = CrimsonPrimary) },
                text = {
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text("Wave Reached: ${snapshot.wave}", style = MaterialTheme.typography.titleMedium)
                        Text("Total Kills: ${snapshot.kills} (${snapshot.headshots} Headshots)")
                        Text("SUV Roadkills: ${snapshot.roadkills}")
                        Text("Combat Score: ${snapshot.score}")
                        Spacer(Modifier.height(6.dp))
                        Text("Rank Points Earned: +$rpEarned RP", style = MaterialTheme.typography.titleMedium, color = BioEmerald)
                    }
                },
                confirmButton = {
                    Button(onClick = onExitArena) { Text("RETURN TO HQ") }
                }
            )
        }
    }
}

private val CrimsonMutedBox = Color(0xFFB71C1C)

@Composable
private fun HoldControlButton(
    label: String,
    active: Boolean,
    onPressChanged: (Boolean) -> Unit,
    color: Color,
    sizeDp: Int
) {
    Box(
        modifier = Modifier
            .size(sizeDp.dp)
            .clip(CircleShape)
            .background(if (active) color else color.copy(alpha = 0.72f))
            .border(2.dp, Color.White.copy(alpha = if (active) 0.9f else 0.35f), CircleShape)
            .pointerInput(Unit) {
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false)
                    onPressChanged(true)
                    while (true) {
                        val event = awaitPointerEvent()
                        val ptr = event.changes.firstOrNull { it.id == down.id }
                        if (ptr == null || !ptr.pressed) {
                            onPressChanged(false)
                            break
                        }
                    }
                }
            },
        contentAlignment = Alignment.Center
    ) {
        Text(label, style = MaterialTheme.typography.labelLarge, color = Color.White, fontWeight = FontWeight.Bold)
    }
}

@Composable
private fun CrosshairAndHitmarkerOverlay(
    spread: Float,
    adsProgress: Float,
    hitmarkerTimer: Float,
    hitmarkerHeadshot: Boolean,
    modifier: Modifier = Modifier
) {
    Canvas(modifier = modifier) {
        val cx = size.width * 0.5f
        val cy = size.height * 0.5f
        val gap = (8f + spread * 4.5f) * (1f - adsProgress * 0.65f)
        val lineLen = 12f * (1f - adsProgress * 0.45f)
        val alpha = (1f - adsProgress * 0.7f).coerceAtLeast(0.2f)

        val col = Color.White.copy(alpha = alpha)
        drawLine(col, Offset(cx - gap - lineLen, cy), Offset(cx - gap, cy), strokeWidth = 2.5f)
        drawLine(col, Offset(cx + gap, cy), Offset(cx + gap + lineLen, cy), strokeWidth = 2.5f)
        drawLine(col, Offset(cx, cy - gap - lineLen), Offset(cx, cy - gap), strokeWidth = 2.5f)
        drawLine(col, Offset(cx, cy + gap), Offset(cx, cy + gap + lineLen), strokeWidth = 2.5f)
        drawCircle(Color(0xFFFF3B30).copy(alpha = alpha), radius = 2.5f, center = Offset(cx, cy))

        if (hitmarkerTimer > 0f) {
            val hmCol = if (hitmarkerHeadshot) Color(0xFFFFB020) else Color.White
            val d1 = 8f
            val d2 = 20f
            drawLine(hmCol, Offset(cx - d2, cy - d2), Offset(cx - d1, cy - d1), strokeWidth = 3.5f)
            drawLine(hmCol, Offset(cx + d1, cy - d1), Offset(cx + d2, cy - d2), strokeWidth = 3.5f)
            drawLine(hmCol, Offset(cx - d2, cy + d2), Offset(cx - d1, cy + d1), strokeWidth = 3.5f)
            drawLine(hmCol, Offset(cx + d1, cy + d1), Offset(cx + d2, cy + d2), strokeWidth = 3.5f)
        }
    }
}

@Composable
private fun CityMiniRadar(
    snapshot: GameSnapshot,
    modifier: Modifier = Modifier
) {
    Canvas(
        modifier = modifier
            .clip(RoundedCornerShape(12.dp))
            .background(ObsidianBg.copy(alpha = 0.82f))
            .border(1.dp, SteelBorder, RoundedCornerShape(12.dp))
    ) {
        val cellW = size.width / CityMap.SIZE.toFloat()
        val cellH = size.height / CityMap.SIZE.toFloat()

        for (gz in 0 until CityMap.SIZE) {
            for (gx in 0 until CityMap.SIZE) {
                if (CityMap.isSolid(gx, gz)) {
                    drawRect(
                        color = Color(0xFF2B3548),
                        topLeft = Offset(gx * cellW, gz * cellH),
                        size = Size(cellW + 0.5f, cellH + 0.5f)
                    )
                }
            }
        }

        // Armored SUV marker
        if (snapshot.car.hp > 0) {
            drawCircle(
                color = TacticalCyan,
                radius = 4f,
                center = Offset(snapshot.car.x * cellW, snapshot.car.z * cellH)
            )
        }

        // Zombies
        for (z in snapshot.zombies) {
            drawCircle(
                color = CrimsonPrimary,
                radius = 2.6f,
                center = Offset(z.x * cellW, z.z * cellH)
            )
        }

        // Squadmates
        for (ally in snapshot.squadBots) {
            drawCircle(
                color = BioEmerald,
                radius = 3.4f,
                center = Offset(ally.x * cellW, ally.z * cellH)
            )
        }

        // Player arrow
        val px = snapshot.playerX * cellW
        val pz = snapshot.playerZ * cellH
        drawCircle(AmberAccent, radius = 4f, center = Offset(px, pz))
        drawLine(
            color = AmberAccent,
            start = Offset(px, pz),
            end = Offset(px + cos(snapshot.playerAngle) * 9f, pz + sin(snapshot.playerAngle) * 9f),
            strokeWidth = 2.5f
        )
    }
}
