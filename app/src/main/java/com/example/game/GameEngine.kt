package com.example.game

import androidx.compose.ui.graphics.Color
import com.example.model.Difficulty
import com.example.model.GameMode
import com.example.model.LobbyMember
import com.example.model.ReloadStyle
import com.example.model.WeaponCatalog
import com.example.model.WeaponLoadout
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.random.Random

class GameEngine(
    private val mode: GameMode = GameMode.SURVIVAL,
    private val difficulty: Difficulty = Difficulty.VETERAN,
    private var loadouts: Map<String, WeaponLoadout> = emptyMap(),
    private val primaryWeaponId: String = "m4a1",
    private val secondaryWeaponId: String = "spas12",
    private val onAudio: (GameAudioEvent) -> Unit = {}
) {
    private var nextId = 1

    private var playerX = 13.5f
    private var playerZ = 14.5f
    private var playerAngle = 0f
    private var playerPitch = 0f
    private var playerHp = 100
    private var armor = 50

    private var inVehicle = false
    private var car = CarState(
        x = 14.5f,
        z = 17.5f,
        angle = -1.57f,
        hp = if (mode == GameMode.RAMPAGE) 900 else 500,
        maxHp = if (mode == GameMode.RAMPAGE) 900 else 500
    )

    private var wave = 1
    private var zombiesToSpawn = 0
    private var spawnTimer = 0.5f
    private var wavePauseTimer = 0f
    private var waveBannerTimer = 2.6f

    private var kills = 0
    private var headshots = 0
    private var roadkills = 0
    private var score = 0
    private var gameOver = false

    private val slotWeapons = mutableListOf(primaryWeaponId, secondaryWeaponId)
    private var activeSlot = 0
    private val weaponStates = mutableMapOf<String, WeaponRuntimeState>()

    private var adsProgress = 0f
    private var walkBobPhase = 0f
    private var currentSpeed = 0f
    private var screenShake = 0f
    private var damageVignette = 0f
    private var hitmarkerTimer = 0f
    private var hitmarkerHeadshot = false
    private var triggerWasDown = false
    private var lastStageFired = ReloadStage.NONE

    private val zombies = mutableListOf<ZombieEntity>()
    private val pickups = mutableListOf<DroppedPickup>()
    private val particles = mutableListOf<Particle3D>()
    private val shellCasings = mutableListOf<ShellCasing>()
    private val floatingHits = mutableListOf<FloatingHit>()
    private var remoteMembers: List<LobbyMember> = emptyList()
    private var selfUid: String = ""

    init {
        initWeaponStates()
        startWave(1)
    }

    private fun initWeaponStates() {
        slotWeapons.forEach { wId ->
            val spec = WeaponCatalog.getWeapon(wId)
            val loadout = loadouts[wId] ?: WeaponLoadout(weaponId = wId)
            val stats = WeaponCatalog.computeEffectiveStats(spec, loadout)
            weaponStates[wId] = WeaponRuntimeState(
                weaponId = wId,
                ammoInMag = stats.magSize,
                reserveAmmo = stats.reserveMax,
                reloadDuration = stats.reloadSec
            )
        }
    }

    fun updateLoadouts(newLoadouts: Map<String, WeaponLoadout>) {
        loadouts = newLoadouts
    }

    fun setPrimarySecondary(primaryId: String, secondaryId: String) {
        slotWeapons[0] = primaryId
        slotWeapons[1] = if (secondaryId == primaryId) {
            if (primaryId == "viper50") "spas12" else "viper50"
        } else secondaryId
        initWeaponStates()
    }

    fun updateRemoteMembers(uid: String, members: List<LobbyMember>) {
        selfUid = uid
        remoteMembers = members.filter { it.userId != uid }
    }

    fun switchWeapon() {
        if (inVehicle || gameOver) return
        val cur = currentWeaponState()
        if (cur.reloadStage != ReloadStage.NONE) {
            weaponStates[cur.weaponId] = cur.copy(reloadStage = ReloadStage.NONE, reloadTimer = 0f)
        }
        activeSlot = (activeSlot + 1) % slotWeapons.size
        onAudio(GameAudioEvent.BoltRack)
    }

    fun startReload() {
        if (inVehicle || gameOver) return
        val wId = slotWeapons[activeSlot]
        val spec = WeaponCatalog.getWeapon(wId)
        val loadout = loadouts[wId] ?: WeaponLoadout(weaponId = wId)
        val stats = WeaponCatalog.computeEffectiveStats(spec, loadout)
        val state = weaponStates[wId] ?: return
        if (state.reloadStage != ReloadStage.NONE) return
        if (state.ammoInMag >= stats.magSize || state.reserveAmmo <= 0) return

        val initialStage = if (spec.reloadStyle == ReloadStyle.SHELL_BY_SHELL) {
            ReloadStage.SHELL_INSERT
        } else {
            ReloadStage.MAG_OUT
        }
        lastStageFired = initialStage
        if (initialStage == ReloadStage.MAG_OUT) onAudio(GameAudioEvent.MagOut)
        else onAudio(GameAudioEvent.ShellInsert)

        weaponStates[wId] = state.copy(
            reloadStage = initialStage,
            reloadTimer = 0f,
            reloadDuration = stats.reloadSec
        )
    }

    fun toggleVehicle() {
        if (gameOver) return
        if (inVehicle) {
            inVehicle = false
            // Step out safely to driver side
            val sideAngle = car.angle - (PI / 2).toFloat()
            val (ex, ez) = CityMap.moveWithCollision(
                car.x, car.z,
                cos(sideAngle) * 1.15f,
                sin(sideAngle) * 1.15f,
                0.30f
            )
            playerX = ex
            playerZ = ez
            playerAngle = car.angle
            car = car.copy(speed = car.speed * 0.2f)
        } else {
            val dist = hypot((playerX - car.x).toDouble(), (playerZ - car.z).toDouble()).toFloat()
            if (dist < 2.6f && car.hp > 0) {
                inVehicle = true
                playerX = car.x
                playerZ = car.z
                playerAngle = car.angle
                playerPitch = 0f
                adsProgress = 0f
            }
        }
    }

    fun honkHorn() {
        if (inVehicle) onAudio(GameAudioEvent.CarHorn)
    }

    private fun startWave(waveNum: Int) {
        wave = waveNum
        val count = when (mode) {
            GameMode.OUTBREAK -> 6 + waveNum * 4
            GameMode.RAMPAGE -> 10 + waveNum * 5
            GameMode.SURVIVAL -> 7 + waveNum * 4
        }
        zombiesToSpawn = count
        spawnTimer = 0.6f
        waveBannerTimer = 2.6f
    }

    private fun spawnZombie() {
        val candidates = CityMap.spawnPoints.filter { (sx, sz) ->
            hypot((sx - playerX).toDouble(), (sz - playerZ).toDouble()) > 6.5
        }.ifEmpty { CityMap.spawnPoints }
        val (sx, sz) = candidates.random()

        val roll = Random.nextFloat()
        val type = when {
            mode == GameMode.OUTBREAK && (wave >= 2 && roll < 0.32f) -> ZombieType.RIOT_BRUTE
            wave >= 3 && roll < 0.18f -> ZombieType.RIOT_BRUTE
            wave >= 2 && roll < 0.42f -> ZombieType.SPITTER
            roll < 0.68f -> ZombieType.SPRINTER
            else -> ZombieType.WALKER
        }
        val hpScale = (1f + (wave - 1) * 0.16f) * difficulty.hpMult
        val maxHp = (type.baseHp * hpScale).toInt()
        zombies.add(
            ZombieEntity(
                id = nextId++,
                type = type,
                x = sx + (Random.nextFloat() - 0.5f) * 0.6f,
                z = sz + (Random.nextFloat() - 0.5f) * 0.6f,
                hp = maxHp,
                maxHp = maxHp,
                animPhase = Random.nextFloat() * 6.28f
            )
        )
    }

    fun step(dtRaw: Float, controls: ControlInput): GameSnapshot {
        val dt = dtRaw.coerceIn(0.001f, 0.05f)
        if (gameOver) return buildSnapshot()

        // Decay screen feedback
        screenShake = (screenShake - dt * 2.8f).coerceAtLeast(0f)
        damageVignette = (damageVignette - dt * 1.8f).coerceAtLeast(0f)
        hitmarkerTimer = (hitmarkerTimer - dt).coerceAtLeast(0f)
        waveBannerTimer = (waveBannerTimer - dt).coerceAtLeast(0f)

        if (inVehicle) {
            stepVehicle(dt, controls)
        } else {
            stepPlayerFoot(dt, controls)
            stepWeapon(dt, controls)
        }

        stepZombies(dt)
        stepPickups(dt)
        stepParticles(dt)
        stepWaveManager(dt)

        return buildSnapshot()
    }

    private fun stepPlayerFoot(dt: Float, controls: ControlInput) {
        val wId = slotWeapons[activeSlot]
        val spec = WeaponCatalog.getWeapon(wId)
        val loadout = loadouts[wId] ?: WeaponLoadout(weaponId = wId)
        val stats = WeaponCatalog.computeEffectiveStats(spec, loadout)

        // Look rotation
        playerAngle = normalizeAngle(playerAngle + controls.lookDeltaX)
        playerPitch = (playerPitch - controls.lookDeltaY).coerceIn(-0.48f, 0.48f)

        // Subtle Aim Assist when aiming near a zombie
        if (controls.aimAssistEnabled && zombies.isNotEmpty() && !controls.firing) {
            var bestDelta = 0.09f
            for (z in zombies) {
                val dx = z.x - playerX
                val dz = z.z - playerZ
                val dist = hypot(dx.toDouble(), dz.toDouble()).toFloat()
                if (dist < 14f && hasLineOfSight(playerX, playerZ, z.x, z.z)) {
                    val targetAngle = atan2(dz, dx)
                    val diff = angleDiff(playerAngle, targetAngle)
                    if (abs(diff) < bestDelta) {
                        bestDelta = abs(diff)
                        playerAngle = normalizeAngle(playerAngle + diff * dt * 4.5f)
                    }
                }
            }
        }

        // ADS transition
        val targetAds = if (controls.ads && currentWeaponState().reloadStage == ReloadStage.NONE) 1f else 0f
        adsProgress += (targetAds - adsProgress) * (dt * 12f).coerceAtMost(1f)

        // Movement
        val baseMoveSpeed = 4.35f * stats.moveMult * (1f - adsProgress * 0.30f)
        val forwardX = cos(playerAngle)
        val forwardZ = sin(playerAngle)
        val rightX = -sin(playerAngle)
        val rightZ = cos(playerAngle)

        val rawX = controls.moveX
        val rawY = controls.moveY
        val mag = hypot(rawX.toDouble(), rawY.toDouble()).toFloat().coerceAtMost(1f)
        val vx = (forwardX * (-rawY) + rightX * rawX) * baseMoveSpeed
        val vz = (forwardZ * (-rawY) + rightZ * rawX) * baseMoveSpeed

        val (nx, nz) = CityMap.moveWithCollision(playerX, playerZ, vx * dt, vz * dt, 0.30f)
        playerX = nx
        playerZ = nz
        currentSpeed = mag * baseMoveSpeed
        if (mag > 0.08f) {
            walkBobPhase += dt * (7.5f + mag * 4.5f) * (1f - adsProgress * 0.45f)
        }
    }

    private fun stepVehicle(dt: Float, controls: ControlInput) {
        val accel = if (controls.boost && car.boostFuel > 2f) 14.5f else 9.5f
        val maxFwd = if (controls.boost && car.boostFuel > 2f) 12.8f else 9.2f
        val maxRev = -4.2f

        var speed = car.speed
        if (controls.gas > 0.05f) {
            speed += controls.gas * accel * dt
        } else if (controls.brake > 0.05f) {
            speed -= controls.brake * 12.5f * dt
        } else {
            // Rolling friction
            val drag = 4.2f * dt
            speed = when {
                speed > drag -> speed - drag
                speed < -drag -> speed + drag
                else -> 0f
            }
        }
        speed = speed.coerceIn(maxRev, maxFwd)

        val targetSteer = controls.steer * 0.65f
        val steerAngle = car.steerAngle + (targetSteer - car.steerAngle) * (dt * 9f).coerceAtMost(1f)
        val turnAuthority = (abs(speed) / 4.5f).coerceIn(0f, 1.15f) * (if (speed >= -0.05f) 1f else -1f)
        val newAngle = normalizeAngle(car.angle + steerAngle * 2.7f * turnAuthority * dt)

        val dx = cos(newAngle) * speed * dt
        val dz = sin(newAngle) * speed * dt
        val (nx, nz) = CityMap.moveWithCollision(car.x, car.z, dx, dz, 0.62f)

        // Wall collision slowdown & feedback
        val collidedWall = abs(nx - (car.x + dx)) > 0.01f || abs(nz - (car.z + dz)) > 0.01f
        if (collidedWall && abs(speed) > 3.5f) {
            speed *= 0.35f
            screenShake = maxOf(screenShake, 0.35f)
            onAudio(GameAudioEvent.CarImpact)
        }

        val fuel = if (controls.boost && controls.gas > 0.1f) {
            (car.boostFuel - dt * 28f).coerceAtLeast(0f)
        } else {
            (car.boostFuel + dt * 10f).coerceAtMost(100f)
        }

        car = car.copy(
            x = nx,
            z = nz,
            angle = newAngle,
            speed = speed,
            steerAngle = steerAngle,
            sirenPhase = car.sirenPhase + dt * 5.5f,
            boostFuel = fuel
        )
        playerX = car.x
        playerZ = car.z
        playerAngle = car.angle
        currentSpeed = abs(speed)
    }

    private fun stepWeapon(dt: Float, controls: ControlInput) {
        val wId = slotWeapons[activeSlot]
        val spec = WeaponCatalog.getWeapon(wId)
        val loadout = loadouts[wId] ?: WeaponLoadout(weaponId = wId)
        val stats = WeaponCatalog.computeEffectiveStats(spec, loadout)
        var state = weaponStates[wId] ?: return

        // Spring recovery for recoil & muzzle flash
        val nextCooldown = (state.fireCooldown - dt).coerceAtLeast(0f)
        val nextKick = (state.recoilKick - dt * 6.5f).coerceAtLeast(0f)
        val nextPitchOff = (state.recoilPitchOffset - dt * 0.14f).coerceAtLeast(0f)
        val nextRoll = state.recoilRoll * (1f - (dt * 12f).coerceAtMost(1f))
        val nextFlash = (state.muzzleFlashAlpha - dt * 14f).coerceAtLeast(0f)
        val nextBolt = (state.boltCycleProgress - dt * 4.5f).coerceAtLeast(0f)

        state = state.copy(
            fireCooldown = nextCooldown,
            recoilKick = nextKick,
            recoilPitchOffset = nextPitchOff,
            recoilRoll = nextRoll,
            muzzleFlashAlpha = nextFlash,
            boltCycleProgress = nextBolt
        )

        // Multi-stage mechanical reload progression
        if (state.reloadStage != ReloadStage.NONE) {
            val nextTimer = state.reloadTimer + dt
            val progress = (nextTimer / state.reloadDuration).coerceIn(0f, 1.2f)

            if (spec.reloadStyle == ReloadStyle.SHELL_BY_SHELL) {
                if (controls.firing && state.ammoInMag > 0) {
                    // Shotgun shell reload can be interrupted to fire immediately!
                    state = state.copy(reloadStage = ReloadStage.NONE, reloadTimer = 0f)
                } else if (nextTimer >= state.reloadDuration) {
                    if (state.ammoInMag < stats.magSize && state.reserveAmmo > 0) {
                        val loaded = state.ammoInMag + 1
                        val res = state.reserveAmmo - 1
                        if (loaded < stats.magSize && res > 0) {
                            onAudio(GameAudioEvent.ShellInsert)
                            state = state.copy(
                                ammoInMag = loaded,
                                reserveAmmo = res,
                                reloadTimer = 0f
                            )
                        } else {
                            onAudio(GameAudioEvent.BoltRack)
                            state = state.copy(
                                ammoInMag = loaded,
                                reserveAmmo = res,
                                reloadStage = ReloadStage.NONE,
                                reloadTimer = 0f
                            )
                        }
                    } else {
                        state = state.copy(reloadStage = ReloadStage.NONE, reloadTimer = 0f)
                    }
                } else {
                    state = state.copy(reloadTimer = nextTimer)
                }
            } else {
                val newStage = when {
                    progress < 0.34f -> ReloadStage.MAG_OUT
                    progress < 0.72f -> ReloadStage.MAG_IN
                    progress < 1.0f -> ReloadStage.BOLT_RACK
                    else -> ReloadStage.NONE
                }
                if (newStage != lastStageFired) {
                    lastStageFired = newStage
                    when (newStage) {
                        ReloadStage.MAG_IN -> onAudio(GameAudioEvent.MagIn)
                        ReloadStage.BOLT_RACK -> onAudio(GameAudioEvent.BoltRack)
                        else -> {}
                    }
                }
                if (newStage == ReloadStage.NONE) {
                    val needed = (stats.magSize - state.ammoInMag).coerceAtLeast(0)
                    val take = minOf(needed, state.reserveAmmo)
                    state = state.copy(
                        ammoInMag = state.ammoInMag + take,
                        reserveAmmo = state.reserveAmmo - take,
                        reloadStage = ReloadStage.NONE,
                        reloadTimer = 0f
                    )
                } else {
                    state = state.copy(reloadStage = newStage, reloadTimer = nextTimer)
                }
            }
            weaponStates[wId] = state
            return
        }

        // Firing logic (Manual trigger OR Easy-Handle Auto-Fire when crosshair is on zombie)
        val autoTargetDetected = controls.autoFireEnabled && isCrosshairOnZombie()
        val wantFire = controls.firing || autoTargetDetected
        val canFireSemiOrAuto = if (spec.isAutomatic) wantFire else (controls.firing && !triggerWasDown) || autoTargetDetected
        triggerWasDown = controls.firing

        if (canFireSemiOrAuto && state.fireCooldown <= 0f) {
            if (state.ammoInMag <= 0) {
                onAudio(GameAudioEvent.DryFire)
                weaponStates[wId] = state.copy(fireCooldown = 0.25f)
                startReload()
                return
            }

            // Fire shot!
            val interval = 60f / stats.fireRateRpm.toFloat()
            val newAmmo = state.ammoInMag - 1
            val kickImpulse = stats.recoilKick * (1f - adsProgress * 0.25f)
            val pitchImpulse = stats.recoilPitch * (1f - adsProgress * 0.28f)

            onAudio(GameAudioEvent.Shot(wId, stats.suppressed))
            screenShake = maxOf(screenShake, kickImpulse * 0.22f)

            // Eject brass shell casing
            shellCasings.add(
                ShellCasing(
                    x = 0.65f,
                    y = 0.68f,
                    vx = 0.45f + Random.nextFloat() * 0.45f,
                    vy = -0.75f - Random.nextFloat() * 0.35f,
                    angle = Random.nextFloat() * 3.14f,
                    spin = 10f + Random.nextFloat() * 12f,
                    life = 0.55f
                )
            )

            // Cast ballistic ray(s)
            val spreadScale = stats.spreadDeg * (1f - adsProgress * 0.68f) * (1f + currentSpeed * 0.12f)
            val spreadRad = (spreadScale * PI / 180.0).toFloat()
            var anyHit = false
            var anyHeadshot = false

            repeat(spec.pellets) {
                val jitterYaw = (Random.nextFloat() - 0.5f) * 2f * spreadRad
                val jitterPitch = (Random.nextFloat() - 0.5f) * 1.4f * spreadRad
                val hitResult = castBulletRay(
                    rayAngle = playerAngle + jitterYaw,
                    rayPitch = playerPitch + state.recoilPitchOffset + jitterPitch,
                    baseDamage = stats.damage,
                    headshotMult = spec.headshotMult
                )
                if (hitResult.hit) {
                    anyHit = true
                    if (hitResult.headshot) anyHeadshot = true
                }
            }

            if (anyHit) {
                hitmarkerTimer = 0.18f
                hitmarkerHeadshot = anyHeadshot
                onAudio(if (anyHeadshot) GameAudioEvent.Headshot else GameAudioEvent.Hitmarker)
            }

            weaponStates[wId] = state.copy(
                ammoInMag = newAmmo,
                fireCooldown = interval,
                recoilKick = (state.recoilKick + kickImpulse * 0.55f).coerceAtMost(1.35f),
                recoilPitchOffset = (state.recoilPitchOffset + pitchImpulse).coerceAtMost(0.18f),
                recoilRoll = (Random.nextFloat() - 0.5f) * 0.08f,
                muzzleFlashAlpha = stats.flashScale,
                boltCycleProgress = 1f
            )

            if (newAmmo == 0 && state.reserveAmmo > 0) {
                startReload()
            }
        } else {
            weaponStates[wId] = state
        }
    }

    private data class BulletHitResult(val hit: Boolean, val headshot: Boolean)

    private fun isCrosshairOnZombie(): Boolean {
        for (z in zombies) {
            val dx = z.x - playerX
            val dz = z.z - playerZ
            val dist = hypot(dx.toDouble(), dz.toDouble()).toFloat()
            if (dist < 18f) {
                val angleToZ = atan2(dz, dx)
                val angularWidth = (0.34f * z.type.scale / dist.coerceAtLeast(0.7f)).coerceAtLeast(0.045f)
                if (abs(angleDiff(playerAngle, angleToZ)) <= angularWidth &&
                    hasLineOfSight(playerX, playerZ, z.x, z.z)
                ) {
                    return true
                }
            }
        }
        return false
    }

    private fun castBulletRay(
        rayAngle: Float,
        rayPitch: Float,
        baseDamage: Int,
        headshotMult: Float
    ): BulletHitResult {
        val dirX = cos(rayAngle)
        val dirZ = sin(rayAngle)

        // Find wall hit distance first
        val wallDist = raycastWallDistance(playerX, playerZ, dirX, dirZ, 30f)

        // Find closest zombie hit inside wallDist
        var closestZombie: ZombieEntity? = null
        var closestDist = wallDist
        var isHeadshot = false

        for (z in zombies) {
            val toZx = z.x - playerX
            val toZz = z.z - playerZ
            val proj = toZx * dirX + toZz * dirZ
            if (proj <= 0.2f || proj >= closestDist) continue
            val perpSq = (toZx * toZx + toZz * toZz) - proj * proj
            val hitRadius = 0.42f * z.type.scale
            if (perpSq <= hitRadius * hitRadius) {
                // Check vertical pitch alignment for headshot vs body shot
                val hitY = 0.5f + rayPitch * proj * 1.15f
                val headCenter = 0.58f + (z.type.scale - 1f) * 0.1f
                isHeadshot = hitY >= headCenter - 0.14f && hitY <= headCenter + 0.25f && sqrt(perpSq.coerceAtLeast(0f)) < hitRadius * 0.65f
                closestDist = proj
                closestZombie = z
            }
        }

        val target = closestZombie
        if (target == null) {
            // Wall spark impact
            val wx = playerX + dirX * (wallDist - 0.08f)
            val wz = playerZ + dirZ * (wallDist - 0.08f)
            spawnImpactParticles(wx, 0.5f, wz, Color(0xFFFFD166), 4)
            return BulletHitResult(false, false)
        }

        val finalDmg = if (isHeadshot) (baseDamage * headshotMult).toInt() else baseDamage
        val newHp = target.hp - finalDmg
        val idx = zombies.indexOfFirst { it.id == target.id }
        if (idx >= 0) {
            val knock = 2.4f / target.type.scale
            if (newHp <= 0) {
                zombies.removeAt(idx)
                kills++
                if (isHeadshot) headshots++
                val pts = target.type.scoreValue + if (isHeadshot) 50 else 0
                score += pts
                floatingHits.add(
                    FloatingHit(
                        id = nextId++,
                        text = if (isHeadshot) "HEADSHOT +$pts" else "+$pts",
                        isHeadshot = isHeadshot,
                        life = 0.9f
                    )
                )
                spawnImpactParticles(target.x, 0.55f, target.z, Color(0xFFFF3B30), 14)
                maybeDropPickup(target.x, target.z)
            } else {
                zombies[idx] = target.copy(
                    hp = newHp,
                    hitFlash = 0.14f,
                    knockbackVx = dirX * knock,
                    knockbackVz = dirZ * knock
                )
                floatingHits.add(
                    FloatingHit(
                        id = nextId++,
                        text = if (isHeadshot) "$finalDmg CRIT!" else "$finalDmg",
                        isHeadshot = isHeadshot,
                        life = 0.55f
                    )
                )
                spawnImpactParticles(target.x, 0.55f, target.z, Color(0xFFDC2626), 7)
            }
        }
        return BulletHitResult(true, isHeadshot)
    }

    private fun maybeDropPickup(x: Float, z: Float) {
        if (pickups.size >= 8) return
        val r = Random.nextFloat()
        val type = when {
            r < 0.20f -> PickupType.AMMO
            r < 0.31f -> PickupType.MEDKIT
            r < 0.38f -> PickupType.ARMOR
            else -> return
        }
        pickups.add(DroppedPickup(nextId++, type, x, z))
    }

    private fun spawnImpactParticles(x: Float, y: Float, z: Float, color: Color, count: Int) {
        repeat(count) {
            if (particles.size > 90) particles.removeAt(0)
            particles.add(
                Particle3D(
                    x = x,
                    y = y,
                    z = z,
                    vx = (Random.nextFloat() - 0.5f) * 3.2f,
                    vy = 0.6f + Random.nextFloat() * 2.4f,
                    vz = (Random.nextFloat() - 0.5f) * 3.2f,
                    color = color,
                    size = 0.07f + Random.nextFloat() * 0.08f,
                    life = 0.45f,
                    maxLife = 0.45f
                )
            )
        }
    }

    private fun stepZombies(dt: Float) {
        val iter = zombies.listIterator()
        while (iter.hasNext()) {
            val z = iter.next()
            val dx = playerX - z.x
            val dz = playerZ - z.z
            val dist = hypot(dx.toDouble(), dz.toDouble()).toFloat().coerceAtLeast(0.01f)
            val dirX = dx / dist
            val dirZ = dz / dist

            // Vehicle collision check (even if player is driving)
            val carDx = z.x - car.x
            val carDz = z.z - car.z
            val carDist = hypot(carDx.toDouble(), carDz.toDouble()).toFloat()
            if (inVehicle && carDist < 0.95f && abs(car.speed) > 2.2f) {
                val ramDamage = (abs(car.speed) * 32f).toInt()
                val remainingHp = z.hp - ramDamage
                onAudio(GameAudioEvent.CarImpact)
                screenShake = maxOf(screenShake, 0.35f)
                spawnImpactParticles(z.x, 0.45f, z.z, Color(0xFFFF3B30), 12)
                if (remainingHp <= 0) {
                    iter.remove()
                    kills++
                    roadkills++
                    val pts = z.type.scoreValue + 40
                    score += pts
                    floatingHits.add(FloatingHit(nextId++, "ROADKILL +$pts", true, 0.95f))
                    maybeDropPickup(z.x, z.z)
                    continue
                } else {
                    val pushX = if (carDist > 0.01f) carDx / carDist else cos(car.angle)
                    val pushZ = if (carDist > 0.01f) carDz / carDist else sin(car.angle)
                    val (px, pz) = CityMap.moveWithCollision(z.x, z.z, pushX * 0.8f, pushZ * 0.8f, 0.3f)
                    iter.set(z.copy(x = px, z = pz, hp = remainingHp, hitFlash = 0.2f))
                    continue
                }
            }

            // Zombie movement & knockback decay
            val moveVx = dirX * z.type.speed + z.knockbackVx
            val moveVz = dirZ * z.type.speed + z.knockbackVz
            val (nx, nz) = if (dist > 0.75f || abs(z.knockbackVx) > 0.2f) {
                CityMap.moveWithCollision(z.x, z.z, moveVx * dt, moveVz * dt, 0.28f)
            } else {
                z.x to z.z
            }

            var nextAtkCd = (z.attackCooldown - dt).coerceAtLeast(0f)
            val attackRange = if (z.type == ZombieType.SPITTER) 3.8f else 0.95f
            if (dist <= attackRange && nextAtkCd <= 0f) {
                nextAtkCd = if (z.type == ZombieType.SPRINTER) 0.85f else 1.25f
                applyDamageToPlayer(z.type.damage)
            }

            iter.set(
                z.copy(
                    x = nx,
                    z = nz,
                    animPhase = z.animPhase + dt * z.type.speed * 2.6f,
                    hitFlash = (z.hitFlash - dt).coerceAtLeast(0f),
                    attackCooldown = nextAtkCd,
                    knockbackVx = z.knockbackVx * (1f - (dt * 8f).coerceAtMost(1f)),
                    knockbackVz = z.knockbackVz * (1f - (dt * 8f).coerceAtMost(1f))
                )
            )
        }
    }

    private fun applyDamageToPlayer(dmg: Int) {
        if (inVehicle) {
            val carDmg = (dmg * 0.8f).toInt().coerceAtLeast(4)
            val newCarHp = (car.hp - carDmg).coerceAtLeast(0)
            car = car.copy(hp = newCarHp)
            onAudio(GameAudioEvent.CarImpact)
            screenShake = maxOf(screenShake, 0.22f)
            if (newCarHp == 0) {
                toggleVehicle()
            }
            return
        }

        val absorbed = minOf(armor, (dmg * 0.6f).toInt())
        armor -= absorbed
        val hpDmg = (dmg - absorbed).coerceAtLeast(1)
        playerHp = (playerHp - hpDmg).coerceAtLeast(0)
        damageVignette = 0.85f
        screenShake = maxOf(screenShake, 0.30f)
        onAudio(GameAudioEvent.PlayerHurt)
        if (playerHp <= 0) {
            gameOver = true
        }
    }

    private fun stepPickups(dt: Float) {
        val iter = pickups.listIterator()
        while (iter.hasNext()) {
            val p = iter.next()
            val dist = hypot((playerX - p.x).toDouble(), (playerZ - p.z).toDouble()).toFloat()
            if (dist < 1.15f) {
                when (p.type) {
                    PickupType.AMMO -> {
                        slotWeapons.forEach { wId ->
                            val spec = WeaponCatalog.getWeapon(wId)
                            val cur = weaponStates[wId]
                            if (cur != null) {
                                weaponStates[wId] = cur.copy(
                                    reserveAmmo = (cur.reserveAmmo + spec.baseMagSize * 2).coerceAtMost(spec.reserveMax)
                                )
                            }
                        }
                    }
                    PickupType.MEDKIT -> {
                        playerHp = (playerHp + 35).coerceAtMost(100)
                    }
                    PickupType.ARMOR -> {
                        armor = (armor + 40).coerceAtMost(100)
                    }
                }
                onAudio(GameAudioEvent.Pickup)
                iter.remove()
            } else {
                iter.set(p.copy(bobPhase = p.bobPhase + dt * 3.5f))
            }
        }
    }

    private fun stepParticles(dt: Float) {
        val pIter = particles.listIterator()
        while (pIter.hasNext()) {
            val p = pIter.next()
            val nextLife = p.life - dt
            if (nextLife <= 0f) {
                pIter.remove()
            } else {
                pIter.set(
                    p.copy(
                        x = p.x + p.vx * dt,
                        y = (p.y + p.vy * dt).coerceAtLeast(0.05f),
                        z = p.z + p.vz * dt,
                        vy = p.vy - 6.5f * dt,
                        life = nextLife
                    )
                )
            }
        }

        val sIter = shellCasings.listIterator()
        while (sIter.hasNext()) {
            val s = sIter.next()
            val nextLife = s.life - dt
            if (nextLife <= 0f) {
                sIter.remove()
            } else {
                sIter.set(
                    s.copy(
                        x = s.x + s.vx * dt,
                        y = s.y + s.vy * dt,
                        vy = s.vy + 3.8f * dt,
                        angle = s.angle + s.spin * dt,
                        life = nextLife
                    )
                )
            }
        }

        val fIter = floatingHits.listIterator()
        while (fIter.hasNext()) {
            val f = fIter.next()
            val nextLife = f.life - dt
            if (nextLife <= 0f) fIter.remove()
            else fIter.set(f.copy(life = nextLife))
        }
    }

    private fun stepWaveManager(dt: Float) {
        if (zombiesToSpawn > 0) {
            spawnTimer -= dt
            if (spawnTimer <= 0f && zombies.size < 16) {
                spawnZombie()
                zombiesToSpawn--
                spawnTimer = (1.1f - wave * 0.08f).coerceAtLeast(0.35f)
            }
        } else if (zombies.isEmpty()) {
            if (wavePauseTimer <= 0f) {
                wavePauseTimer = 2.8f
                onAudio(GameAudioEvent.WaveClear)
                // Repair SUV slightly between waves
                car = car.copy(hp = (car.hp + 100).coerceAtMost(car.maxHp))
            } else {
                wavePauseTimer -= dt
                if (wavePauseTimer <= 0f) {
                    startWave(wave + 1)
                }
            }
        }
    }

    private fun raycastWallDistance(ox: Float, oz: Float, dx: Float, dz: Float, maxDist: Float): Float {
        var t = 0.05f
        while (t < maxDist) {
            val gx = (ox + dx * t).toInt()
            val gz = (oz + dz * t).toInt()
            if (CityMap.isSolid(gx, gz) && !CityMap.cellAt(gx, gz).halfHeight) {
                return t
            }
            t += 0.08f
        }
        return maxDist
    }

    private fun hasLineOfSight(x1: Float, z1: Float, x2: Float, z2: Float): Boolean {
        val dx = x2 - x1
        val dz = z2 - z1
        val dist = hypot(dx.toDouble(), dz.toDouble()).toFloat().coerceAtLeast(0.01f)
        val steps = (dist / 0.25f).toInt().coerceAtLeast(1)
        for (i in 1 until steps) {
            val t = i.toFloat() / steps
            val gx = (x1 + dx * t).toInt()
            val gz = (z1 + dz * t).toInt()
            if (CityMap.isSolid(gx, gz) && !CityMap.cellAt(gx, gz).halfHeight) return false
        }
        return true
    }

    private fun currentWeaponState(): WeaponRuntimeState {
        val wId = slotWeapons[activeSlot]
        return weaponStates[wId] ?: WeaponRuntimeState(wId, 30, 180)
    }

    private fun buildSnapshot(): GameSnapshot {
        val nearVeh = !inVehicle && car.hp > 0 &&
            hypot((playerX - car.x).toDouble(), (playerZ - car.z).toDouble()) < 2.6
        val allyVisuals = remoteMembers.map { m ->
            SquadAllyVisual(
                id = m.userId,
                callsign = m.callsign,
                x = m.posX.toFloat(),
                z = m.posZ.toFloat(),
                angle = m.angle.toFloat(),
                inVehicle = m.inVehicle,
                weaponId = m.weaponId,
                speaking = m.speaking,
                hp = m.hp.toInt()
            )
        }
        val wState = currentWeaponState()
        val spec = WeaponCatalog.getWeapon(wState.weaponId)
        val loadout = loadouts[wState.weaponId] ?: WeaponLoadout(weaponId = wState.weaponId)
        val stats = WeaponCatalog.computeEffectiveStats(spec, loadout)
        val spreadFactor = (stats.spreadDeg * (1f - adsProgress * 0.65f) + wState.recoilKick * 2.5f + currentSpeed * 0.35f)

        return GameSnapshot(
            playerX = playerX,
            playerZ = playerZ,
            playerAngle = playerAngle,
            playerPitch = playerPitch,
            playerHp = playerHp,
            armor = armor,
            inVehicle = inVehicle,
            nearVehicle = nearVeh,
            car = car,
            wave = wave,
            waveZombiesRemaining = zombiesToSpawn + zombies.size,
            waveBannerTimer = waveBannerTimer,
            kills = kills,
            headshots = headshots,
            roadkills = roadkills,
            score = score,
            activeSlot = activeSlot,
            weaponState = wState,
            adsProgress = adsProgress,
            walkBobPhase = walkBobPhase,
            moveSpeed = currentSpeed,
            screenShake = screenShake,
            damageVignette = damageVignette,
            hitmarkerTimer = hitmarkerTimer,
            hitmarkerHeadshot = hitmarkerHeadshot,
            crosshairSpread = spreadFactor,
            zombies = zombies.toList(),
            pickups = pickups.toList(),
            particles = particles.toList(),
            shellCasings = shellCasings.toList(),
            floatingHits = floatingHits.toList(),
            squadBots = allyVisuals,
            gameOver = gameOver,
            modeLabel = mode.label
        )
    }

    private fun normalizeAngle(a: Float): Float {
        var r = a
        while (r > PI) r -= (2 * PI).toFloat()
        while (r < -PI) r += (2 * PI).toFloat()
        return r
    }

    private fun angleDiff(from: Float, to: Float): Float = normalizeAngle(to - from)
}
