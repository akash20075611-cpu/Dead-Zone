package com.example.ui

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Build
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Save
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.ScrollableTabRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.audio.SoundEngine
import com.example.game.ArmoryWeaponPreviewCanvas
import com.example.game.GameAudioEvent
import com.example.model.AttachmentSlot
import com.example.model.EffectiveWeaponStats
import com.example.model.WeaponCatalog
import com.example.model.WeaponLoadout
import com.example.model.WeaponSpec
import com.example.ui.theme.AmberAccent
import com.example.ui.theme.BioEmerald
import com.example.ui.theme.CrimsonPrimary
import com.example.ui.theme.GunmetalSurface
import com.example.ui.theme.ObsidianBg
import com.example.ui.theme.SteelBorder
import com.example.ui.theme.TacticalCyan
import com.example.ui.theme.TacticalSlate
import kotlinx.coroutines.delay

@Composable
fun ArmoryScreen(
    loadoutsMap: Map<String, WeaponLoadout>,
    primaryWeaponId: String,
    secondaryWeaponId: String,
    isSaving: Boolean,
    soundEngine: SoundEngine,
    onSelectPrimary: (String) -> Unit,
    onSelectSecondary: (String) -> Unit,
    onSaveLoadout: (WeaponLoadout) -> Unit,
    onDeployNow: () -> Unit,
    modifier: Modifier = Modifier
) {
    var editingWeaponId by remember { mutableStateOf(primaryWeaponId) }
    val savedLoadout = loadoutsMap[editingWeaponId] ?: WeaponLoadout(weaponId = editingWeaponId)
    var draftLoadout by remember(editingWeaponId, savedLoadout) { mutableStateOf(savedLoadout) }
    var selectedTab by remember { mutableStateOf(AttachmentSlot.OPTIC) }

    // Workbench interactive preview animations
    var recoilPulse by remember { mutableFloatStateOf(0f) }
    var muzzleFlash by remember { mutableFloatStateOf(0f) }
    var isReloadingPreview by remember { mutableStateOf(false) }
    var reloadFrac by remember { mutableFloatStateOf(0f) }

    LaunchedEffect(recoilPulse, muzzleFlash) {
        if (recoilPulse > 0f || muzzleFlash > 0f) {
            delay(16)
            recoilPulse = (recoilPulse - 0.14f).coerceAtLeast(0f)
            muzzleFlash = (muzzleFlash - 0.18f).coerceAtLeast(0f)
        }
    }

    LaunchedEffect(isReloadingPreview) {
        if (isReloadingPreview) {
            soundEngine.handleEvent(GameAudioEvent.MagOut)
            val steps = 40
            for (i in 1..steps) {
                reloadFrac = i / steps.toFloat()
                if (i == 20) soundEngine.handleEvent(GameAudioEvent.MagIn)
                if (i == 33) soundEngine.handleEvent(GameAudioEvent.BoltRack)
                delay(28)
            }
            reloadFrac = 0f
            isReloadingPreview = false
        }
    }

    val spec = WeaponCatalog.getWeapon(editingWeaponId)
    val baseStats = WeaponCatalog.computeEffectiveStats(spec, WeaponLoadout(weaponId = editingWeaponId))
    val modStats = WeaponCatalog.computeEffectiveStats(spec, draftLoadout)
    val hasChanges = draftLoadout.opticId != savedLoadout.opticId ||
        draftLoadout.muzzleId != savedLoadout.muzzleId ||
        draftLoadout.magazineId != savedLoadout.magazineId ||
        draftLoadout.underbarrelId != savedLoadout.underbarrelId ||
        draftLoadout.skinId != savedLoadout.skinId

    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .background(ObsidianBg),
        contentPadding = PaddingValues(bottom = 24.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // 1. Gunsmith Workbench Preview Banner
        item {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(235.dp)
                    .padding(horizontal = 16.dp, vertical = 8.dp)
                    .clip(RoundedCornerShape(18.dp))
                    .border(1.dp, SteelBorder, RoundedCornerShape(18.dp))
            ) {
                Image(
                    painter = painterResource(id = R.drawable.img_armory_backdrop),
                    contentDescription = "Gunsmith Workbench",
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize()
                )
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(
                            Brush.verticalGradient(
                                listOf(Color(0x660B0E14), Color(0xCC0B0E14))
                            )
                        )
                )

                ArmoryWeaponPreviewCanvas(
                    spec = spec,
                    loadout = draftLoadout,
                    recoilPulse = recoilPulse,
                    muzzleFlash = muzzleFlash,
                    reloadFrac = reloadFrac,
                    isReloading = isReloadingPreview,
                    modifier = Modifier.fillMaxSize()
                )

                // Top Header inside Workbench
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(14.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.Top
                ) {
                    Column {
                        Text(
                            text = spec.name.uppercase(),
                            style = MaterialTheme.typography.headlineSmall,
                            color = MaterialTheme.colorScheme.onBackground
                        )
                        Text(
                            text = "${spec.category.label} • ${WeaponCatalog.getSkin(draftLoadout.skinId).name}",
                            style = MaterialTheme.typography.labelMedium,
                            color = TacticalCyan
                        )
                    }
                    Surface(
                        color = GunmetalSurface.copy(alpha = 0.85f),
                        shape = RoundedCornerShape(8.dp),
                        modifier = Modifier.border(1.dp, SteelBorder, RoundedCornerShape(8.dp))
                    ) {
                        Text(
                            text = when (editingWeaponId) {
                                primaryWeaponId -> "PRIMARY SLOT"
                                secondaryWeaponId -> "SECONDARY SLOT"
                                else -> "RESERVE"
                            },
                            style = MaterialTheme.typography.labelSmall,
                            color = if (editingWeaponId == primaryWeaponId) AmberAccent else BioEmerald,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                        )
                    }
                }

                // Bottom Test Fire / Test Reload controls on Workbench
                Row(
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .fillMaxWidth()
                        .padding(12.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    FilledTonalButton(
                        onClick = {
                            recoilPulse = 1f
                            muzzleFlash = modStats.flashScale
                            soundEngine.handleEvent(GameAudioEvent.Shot(spec.id, modStats.suppressed))
                        },
                        modifier = Modifier
                            .weight(1f)
                            .testTag("armory_test_fire_button")
                    ) {
                        Icon(Icons.Default.PlayArrow, contentDescription = "Test Fire", modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("TEST FIRE", style = MaterialTheme.typography.labelMedium)
                    }
                    FilledTonalButton(
                        onClick = { if (!isReloadingPreview) isReloadingPreview = true },
                        modifier = Modifier
                            .weight(1f)
                            .testTag("armory_test_reload_button")
                    ) {
                        Icon(Icons.Default.Refresh, contentDescription = "Test Reload", modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("RELOAD SIM", style = MaterialTheme.typography.labelMedium)
                    }
                }
            }
        }

        // 2. Weapon Selector Carousel
        item {
            LazyRow(
                contentPadding = PaddingValues(horizontal = 16.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                items(WeaponCatalog.weapons, key = { it.id }) { weapon ->
                    val selected = weapon.id == editingWeaponId
                    val isPrimary = weapon.id == primaryWeaponId
                    val isSecondary = weapon.id == secondaryWeaponId
                    Surface(
                        color = if (selected) TacticalSlate else GunmetalSurface,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .clip(RoundedCornerShape(12.dp))
                            .border(
                                width = if (selected) 2.dp else 1.dp,
                                color = if (selected) CrimsonPrimary else SteelBorder,
                                shape = RoundedCornerShape(12.dp)
                            )
                            .clickable {
                                soundEngine.playUiTick()
                                editingWeaponId = weapon.id
                            }
                            .testTag("weapon_card_${weapon.id}")
                    ) {
                        Column(modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp)) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text(
                                    text = weapon.name,
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.onBackground
                                )
                                if (isPrimary || isSecondary) {
                                    Spacer(Modifier.width(6.dp))
                                    Box(
                                        modifier = Modifier
                                            .size(8.dp)
                                            .clip(CircleShape)
                                            .background(if (isPrimary) AmberAccent else BioEmerald)
                                    )
                                }
                            }
                            Text(
                                text = weapon.category.label,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }
        }

        // 3. Equip Primary / Secondary & Save Cloud Loadout Row
        item {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedButton(
                    onClick = { onSelectPrimary(editingWeaponId) },
                    enabled = editingWeaponId != primaryWeaponId,
                    modifier = Modifier
                        .weight(1f)
                        .testTag("equip_primary_button")
                ) {
                    Text(
                        if (editingWeaponId == primaryWeaponId) "PRIMARY ✓" else "SET PRIMARY",
                        style = MaterialTheme.typography.labelMedium
                    )
                }
                OutlinedButton(
                    onClick = { onSelectSecondary(editingWeaponId) },
                    enabled = editingWeaponId != secondaryWeaponId && editingWeaponId != primaryWeaponId,
                    modifier = Modifier
                        .weight(1f)
                        .testTag("equip_secondary_button")
                ) {
                    Text(
                        if (editingWeaponId == secondaryWeaponId) "SECONDARY ✓" else "SET SECONDARY",
                        style = MaterialTheme.typography.labelMedium
                    )
                }
                Button(
                    onClick = { onSaveLoadout(draftLoadout) },
                    enabled = hasChanges && !isSaving,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = if (hasChanges) BioEmerald else TacticalSlate
                    ),
                    modifier = Modifier
                        .weight(1f)
                        .testTag("save_loadout_button")
                ) {
                    Icon(
                        if (hasChanges) Icons.Default.Save else Icons.Default.CheckCircle,
                        contentDescription = "Save Loadout",
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(Modifier.width(4.dp))
                    Text(if (hasChanges) "SAVE" else "SAVED", style = MaterialTheme.typography.labelMedium)
                }
            }
        }

        // 4. Real-Time Ballistics & Physics Stats Comparison Card
        item {
            Card(
                colors = CardDefaults.cardColors(containerColor = GunmetalSurface),
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp)
                    .border(1.dp, SteelBorder, RoundedCornerShape(14.dp))
            ) {
                Column(
                    modifier = Modifier.padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Default.Build, contentDescription = null, tint = TacticalCyan, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("BALLISTICS & PHYSICS TELEMETRY", style = MaterialTheme.typography.labelLarge, color = TacticalCyan)
                        }
                        if (modStats.suppressed) {
                            Text("SUPPRESSED", style = MaterialTheme.typography.labelSmall, color = BioEmerald)
                        }
                    }

                    StatDeltaBar("DAMAGE", baseStats.damage * spec.pellets, modStats.damage * spec.pellets, 180f)
                    StatDeltaBar("MAGAZINE", baseStats.magSize, modStats.magSize, 55f)
                    StatDeltaBar("ACCURACY", (100f - baseStats.spreadDeg * 10f).toInt(), (100f - modStats.spreadDeg * 10f).toInt(), 100f)
                    StatDeltaBar("CONTROL", (100f - baseStats.recoilKick * 42f).toInt(), (100f - modStats.recoilKick * 42f).toInt(), 100f)
                    StatDeltaBar("RELOAD SPD", (100f / baseStats.reloadSec).toInt(), (100f / modStats.reloadSec).toInt(), 180f)
                }
            }
        }

        // 5. Attachment Slot Tabs
        item {
            ScrollableTabRow(
                selectedTabIndex = AttachmentSlot.entries.indexOf(selectedTab),
                containerColor = ObsidianBg,
                contentColor = CrimsonPrimary,
                edgePadding = 16.dp
            ) {
                AttachmentSlot.entries.forEach { slot ->
                    Tab(
                        selected = selectedTab == slot,
                        onClick = {
                            soundEngine.playUiTick()
                            selectedTab = slot
                        },
                        text = {
                            Text(
                                text = slot.label.uppercase(),
                                style = MaterialTheme.typography.labelLarge,
                                color = if (selectedTab == slot) CrimsonPrimary else MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    )
                }
            }
        }

        // 6. Options for Active Attachment Slot
        when (selectedTab) {
            AttachmentSlot.OPTIC -> {
                items(WeaponCatalog.optics, key = { it.id }) { opt ->
                    AttachmentOptionCard(
                        title = opt.name,
                        subtitle = opt.subtitle,
                        selected = draftLoadout.opticId == opt.id,
                        accentColor = TacticalCyan,
                        onClick = {
                            soundEngine.playUiTick()
                            draftLoadout = draftLoadout.copy(opticId = opt.id)
                        }
                    )
                }
            }
            AttachmentSlot.MUZZLE -> {
                items(WeaponCatalog.muzzles, key = { it.id }) { muz ->
                    AttachmentOptionCard(
                        title = muz.name,
                        subtitle = muz.subtitle,
                        selected = draftLoadout.muzzleId == muz.id,
                        accentColor = AmberAccent,
                        onClick = {
                            soundEngine.playUiTick()
                            draftLoadout = draftLoadout.copy(muzzleId = muz.id)
                        }
                    )
                }
            }
            AttachmentSlot.MAGAZINE -> {
                items(WeaponCatalog.magazines, key = { it.id }) { mag ->
                    AttachmentOptionCard(
                        title = mag.name,
                        subtitle = mag.subtitle,
                        selected = draftLoadout.magazineId == mag.id,
                        accentColor = BioEmerald,
                        onClick = {
                            soundEngine.playUiTick()
                            draftLoadout = draftLoadout.copy(magazineId = mag.id)
                        }
                    )
                }
            }
            AttachmentSlot.UNDERBARREL -> {
                items(WeaponCatalog.underbarrels, key = { it.id }) { grip ->
                    AttachmentOptionCard(
                        title = grip.name,
                        subtitle = grip.subtitle,
                        selected = draftLoadout.underbarrelId == grip.id,
                        accentColor = TacticalCyan,
                        onClick = {
                            soundEngine.playUiTick()
                            draftLoadout = draftLoadout.copy(underbarrelId = grip.id)
                        }
                    )
                }
            }
            AttachmentSlot.SKIN -> {
                items(WeaponCatalog.skins, key = { it.id }) { skin ->
                    val selected = draftLoadout.skinId == skin.id
                    Surface(
                        color = if (selected) TacticalSlate else GunmetalSurface,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .border(
                                width = if (selected) 2.dp else 1.dp,
                                color = if (selected) skin.accentColor else SteelBorder,
                                shape = RoundedCornerShape(12.dp)
                            )
                            .clickable {
                                soundEngine.playUiTick()
                                draftLoadout = draftLoadout.copy(skinId = skin.id)
                            }
                    ) {
                        Row(
                            modifier = Modifier.padding(14.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Box(
                                    modifier = Modifier
                                        .size(38.dp)
                                        .clip(RoundedCornerShape(8.dp))
                                        .background(
                                            Brush.linearGradient(
                                                listOf(skin.primaryColor, skin.secondaryColor, skin.accentColor)
                                            )
                                        )
                                        .border(1.dp, Color.White.copy(alpha = 0.25f), RoundedCornerShape(8.dp))
                                )
                                Spacer(Modifier.width(12.dp))
                                Column {
                                    Text(skin.name, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                                    Text(skin.subtitle, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                            }
                            if (selected) {
                                Icon(Icons.Default.CheckCircle, contentDescription = "Equipped", tint = skin.accentColor)
                            }
                        }
                    }
                }
            }
        }

        // 7. Quick Deploy CTA at bottom
        item {
            Spacer(Modifier.height(4.dp))
            Button(
                onClick = {
                    if (hasChanges) onSaveLoadout(draftLoadout)
                    onDeployNow()
                },
                colors = ButtonDefaults.buttonColors(containerColor = CrimsonPrimary),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp)
                    .height(52.dp)
                    .testTag("armory_deploy_button")
            ) {
                Text("DEPLOY TO CITY CENTER", style = MaterialTheme.typography.labelLarge)
            }
        }
    }
}

@Composable
private fun StatDeltaBar(
    label: String,
    baseVal: Int,
    modVal: Int,
    maxScale: Float
) {
    val delta = modVal - baseVal
    val frac by animateFloatAsState(
        targetValue = (modVal / maxScale).coerceIn(0.05f, 1f),
        animationSpec = tween(250),
        label = label
    )
    Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Text("$modVal", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onBackground)
                if (delta != 0) {
                    Text(
                        text = if (delta > 0) "+$delta" else "$delta",
                        style = MaterialTheme.typography.labelSmall,
                        color = if (delta > 0) BioEmerald else CrimsonPrimary
                    )
                }
            }
        }
        LinearProgressIndicator(
            progress = { frac },
            color = if (delta >= 0) TacticalCyan else AmberAccent,
            trackColor = TacticalSlate,
            modifier = Modifier
                .fillMaxWidth()
                .height(6.dp)
                .clip(RoundedCornerShape(3.dp))
        )
    }
}

@Composable
private fun AttachmentOptionCard(
    title: String,
    subtitle: String,
    selected: Boolean,
    accentColor: Color,
    onClick: () -> Unit
) {
    Surface(
        color = if (selected) TacticalSlate else GunmetalSurface,
        shape = RoundedCornerShape(12.dp),
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp)
            .clip(RoundedCornerShape(12.dp))
            .border(
                width = if (selected) 2.dp else 1.dp,
                color = if (selected) accentColor else SteelBorder,
                shape = RoundedCornerShape(12.dp)
            )
            .clickable(onClick = onClick)
    ) {
        Row(
            modifier = Modifier.padding(14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                Text(subtitle, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            if (selected) {
                Icon(Icons.Default.CheckCircle, contentDescription = "Equipped", tint = accentColor)
            }
        }
    }
}
