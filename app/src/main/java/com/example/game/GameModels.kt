package com.example.game

import androidx.compose.ui.graphics.Color

enum class ZombieType(
    val displayName: String,
    val baseHp: Int,
    val speed: Float,
    val damage: Int,
    val scale: Float,
    val scoreValue: Int,
    val bodyColor: Color,
    val accentColor: Color
) {
    WALKER("Shambler", 95, 1.85f, 12, 1.0f, 100, Color(0xFF4C6450), Color(0xFF9DE87C)),
    SPRINTER("Feral Sprinter", 68, 3.65f, 15, 0.94f, 140, Color(0xFF6B2A2E), Color(0xFFFF3B30)),
    RIOT_BRUTE("Riot Brute", 320, 1.35f, 26, 1.28f, 320, Color(0xFF283345), Color(0xFFFFB020)),
    SPITTER("Hazmat Spitter", 110, 2.05f, 18, 1.02f, 180, Color(0xFF7B6B1E), Color(0xFF10B981))
}

data class ZombieEntity(
    val id: Int,
    val type: ZombieType,
    val x: Float,
    val z: Float,
    val hp: Int,
    val maxHp: Int,
    val animPhase: Float,
    val hitFlash: Float = 0f,
    val attackCooldown: Float = 0f,
    val knockbackVx: Float = 0f,
    val knockbackVz: Float = 0f
)

enum class PickupType { AMMO, MEDKIT, ARMOR }

data class DroppedPickup(
    val id: Int,
    val type: PickupType,
    val x: Float,
    val z: Float,
    val bobPhase: Float = 0f
)

data class Particle3D(
    val x: Float,
    val y: Float,
    val z: Float,
    val vx: Float,
    val vy: Float,
    val vz: Float,
    val color: Color,
    val size: Float,
    val life: Float,
    val maxLife: Float
)

data class ShellCasing(
    val x: Float,
    val y: Float,
    val vx: Float,
    val vy: Float,
    val angle: Float,
    val spin: Float,
    val life: Float
)

data class FloatingHit(
    val id: Int,
    val text: String,
    val isHeadshot: Boolean,
    val life: Float
)

enum class ReloadStage {
    NONE,
    MAG_OUT,
    MAG_IN,
    BOLT_RACK,
    SHELL_INSERT
}

data class CarState(
    val x: Float = 14.5f,
    val z: Float = 17.5f,
    val angle: Float = -1.57f,
    val speed: Float = 0f,
    val steerAngle: Float = 0f,
    val hp: Int = 500,
    val maxHp: Int = 500,
    val headlightsOn: Boolean = true,
    val sirenPhase: Float = 0f,
    val boostFuel: Float = 100f
)

data class WeaponRuntimeState(
    val weaponId: String,
    val ammoInMag: Int,
    val reserveAmmo: Int,
    val fireCooldown: Float = 0f,
    val reloadStage: ReloadStage = ReloadStage.NONE,
    val reloadTimer: Float = 0f,
    val reloadDuration: Float = 1.8f,
    val recoilKick: Float = 0f,
    val recoilPitchOffset: Float = 0f,
    val recoilRoll: Float = 0f,
    val muzzleFlashAlpha: Float = 0f,
    val boltCycleProgress: Float = 0f
)

data class ControlInput(
    val moveX: Float = 0f,
    val moveY: Float = 0f,
    val lookDeltaX: Float = 0f,
    val lookDeltaY: Float = 0f,
    val firing: Boolean = false,
    val ads: Boolean = false,
    val gas: Float = 0f,
    val brake: Float = 0f,
    val steer: Float = 0f,
    val boost: Boolean = false,
    val autoFireEnabled: Boolean = true,
    val aimAssistEnabled: Boolean = true
)

sealed interface GameAudioEvent {
    data class Shot(val weaponId: String, val suppressed: Boolean) : GameAudioEvent
    data object DryFire : GameAudioEvent
    data object MagOut : GameAudioEvent
    data object MagIn : GameAudioEvent
    data object BoltRack : GameAudioEvent
    data object ShellInsert : GameAudioEvent
    data object Hitmarker : GameAudioEvent
    data object Headshot : GameAudioEvent
    data object PlayerHurt : GameAudioEvent
    data object CarImpact : GameAudioEvent
    data object CarHorn : GameAudioEvent
    data object Pickup : GameAudioEvent
    data object WaveClear : GameAudioEvent
}

data class GameSnapshot(
    val playerX: Float = 13.5f,
    val playerZ: Float = 14.5f,
    val playerAngle: Float = 0f,
    val playerPitch: Float = 0f,
    val playerHp: Int = 100,
    val maxHp: Int = 100,
    val armor: Int = 50,
    val maxArmor: Int = 100,
    val inVehicle: Boolean = false,
    val nearVehicle: Boolean = false,
    val car: CarState = CarState(),
    val wave: Int = 1,
    val waveZombiesRemaining: Int = 0,
    val waveBannerTimer: Float = 0f,
    val kills: Int = 0,
    val headshots: Int = 0,
    val roadkills: Int = 0,
    val score: Int = 0,
    val activeSlot: Int = 0,
    val weaponState: WeaponRuntimeState = WeaponRuntimeState("m4a1", 30, 180),
    val adsProgress: Float = 0f,
    val walkBobPhase: Float = 0f,
    val moveSpeed: Float = 0f,
    val screenShake: Float = 0f,
    val damageVignette: Float = 0f,
    val hitmarkerTimer: Float = 0f,
    val hitmarkerHeadshot: Boolean = false,
    val crosshairSpread: Float = 1f,
    val zombies: List<ZombieEntity> = emptyList(),
    val pickups: List<DroppedPickup> = emptyList(),
    val particles: List<Particle3D> = emptyList(),
    val shellCasings: List<ShellCasing> = emptyList(),
    val floatingHits: List<FloatingHit> = emptyList(),
    val squadBots: List<SquadAllyVisual> = emptyList(),
    val gameOver: Boolean = false,
    val modeLabel: String = "City Survival"
)

data class SquadAllyVisual(
    val id: String,
    val callsign: String,
    val x: Float,
    val z: Float,
    val angle: Float,
    val inVehicle: Boolean,
    val weaponId: String,
    val speaking: Boolean,
    val hp: Int
)
