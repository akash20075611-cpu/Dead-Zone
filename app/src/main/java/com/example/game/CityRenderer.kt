package com.example.game

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.lerp
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.hypot
import kotlin.math.sin
import kotlin.math.tan

private data class BillboardItem(
    val dist: Float,
    val screenX: Float,
    val scaleHeight: Float,
    val kind: Int, // 0 = zombie, 1 = pickup, 2 = car, 3 = ally, 4 = particle
    val zombie: ZombieEntity? = null,
    val pickup: DroppedPickup? = null,
    val ally: SquadAllyVisual? = null,
    val particle: Particle3D? = null
)

@Composable
fun City3DCanvas(
    snapshot: GameSnapshot,
    adsZoom: Float,
    modifier: Modifier = Modifier
) {
    Canvas(modifier = modifier.fillMaxSize()) {
        val w = size.width
        val h = size.height
        if (w <= 0f || h <= 0f) return@Canvas

        val shakeX = if (snapshot.screenShake > 0f) {
            sin(snapshot.walkBobPhase * 9f + snapshot.car.sirenPhase * 5f) * snapshot.screenShake * 18f
        } else 0f
        val shakeY = if (snapshot.screenShake > 0f) {
            cos(snapshot.walkBobPhase * 11f + snapshot.car.sirenPhase * 7f) * snapshot.screenShake * 14f
        } else 0f
        val bobY = if (!snapshot.inVehicle) {
            sin(snapshot.walkBobPhase * 2f) * (snapshot.moveSpeed * 1.8f) * (1f - snapshot.adsProgress * 0.6f)
        } else {
            sin(snapshot.car.sirenPhase * 4f) * (abs(snapshot.car.speed) * 0.35f)
        }

        val effectiveZoom = 1f + (adsZoom - 1f) * snapshot.adsProgress
        val baseFov = (66.0 * PI / 180.0).toFloat() / effectiveZoom
        val pitchOffsetPx = (snapshot.playerPitch + snapshot.weaponState.recoilPitchOffset) * h * 0.55f
        val horizonY = (h * 0.5f) + pitchOffsetPx + bobY + shakeY

        // 1. Dusk Apocalyptic Skybox + Distant City Skyline
        drawRect(
            brush = Brush.verticalGradient(
                colors = listOf(
                    Color(0xFF070A12),
                    Color(0xFF15192B),
                    Color(0xFF331B26),
                    Color(0xFF542525)
                ),
                startY = 0f,
                endY = horizonY.coerceAtLeast(h * 0.15f)
            ),
            topLeft = Offset.Zero,
            size = Size(w, horizonY.coerceIn(0f, h))
        )

        drawSkylineSilhouettes(w, horizonY, snapshot.playerAngle)

        // 2. Wet City Asphalt Road Floor
        if (horizonY < h) {
            drawRect(
                brush = Brush.verticalGradient(
                    colors = listOf(
                        Color(0xFF10131A),
                        Color(0xFF181D27),
                        Color(0xFF212836)
                    ),
                    startY = horizonY.coerceAtLeast(0f),
                    endY = h
                ),
                topLeft = Offset(0f, horizonY.coerceAtLeast(0f)),
                size = Size(w, (h - horizonY.coerceAtLeast(0f)).coerceAtLeast(0f))
            )

            // Vehicle headlight road cone
            if (snapshot.inVehicle && snapshot.car.headlightsOn) {
                drawPath(
                    path = Path().apply {
                        moveTo(w * 0.35f, h)
                        lineTo(w * 0.46f, horizonY + 10f)
                        lineTo(w * 0.54f, horizonY + 10f)
                        lineTo(w * 0.65f, h)
                        close()
                    },
                    brush = Brush.verticalGradient(
                        colors = listOf(Color(0x35FFF4C4), Color(0x08FFF4C4)),
                        startY = h,
                        endY = horizonY
                    )
                )
            }
        }

        // 3. Raycasted City Buildings & Barricades
        val numRays = 128
        val stripWidth = (w / numRays.toFloat()) + 1.2f
        val zBuffer = FloatArray(numRays) { 40f }
        val flashLight = snapshot.weaponState.muzzleFlashAlpha * 0.45f

        for (i in 0 until numRays) {
            val cameraX = (2f * i / numRays.toFloat()) - 1f
            val rayAngle = snapshot.playerAngle + atan2(cameraX * tan(baseFov * 0.5f), 1f)
            val cosA = cos(rayAngle)
            val sinA = sin(rayAngle)

            var mapX = floor(snapshot.playerX.toDouble()).toInt()
            var mapZ = floor(snapshot.playerZ.toDouble()).toInt()

            val deltaDistX = if (abs(cosA) < 1e-6f) 1e6f else abs(1f / cosA)
            val deltaDistZ = if (abs(sinA) < 1e-6f) 1e6f else abs(1f / sinA)

            var stepX: Int
            var sideDistX: Float
            if (cosA < 0f) {
                stepX = -1
                sideDistX = (snapshot.playerX - mapX) * deltaDistX
            } else {
                stepX = 1
                sideDistX = (mapX + 1f - snapshot.playerX) * deltaDistX
            }

            var stepZ: Int
            var sideDistZ: Float
            if (sinA < 0f) {
                stepZ = -1
                sideDistZ = (snapshot.playerZ - mapZ) * deltaDistZ
            } else {
                stepZ = 1
                sideDistZ = (mapZ + 1f - snapshot.playerZ) * deltaDistZ
            }

            var hit = false
            var side = 0
            var cellType = CellType.ROAD
            var steps = 0

            while (!hit && steps < 38) {
                steps++
                if (sideDistX < sideDistZ) {
                    sideDistX += deltaDistX
                    mapX += stepX
                    side = 0
                } else {
                    sideDistZ += deltaDistZ
                    mapZ += stepZ
                    side = 1
                }
                val c = CityMap.cellAt(mapX, mapZ)
                if (c.solid) {
                    hit = true
                    cellType = c
                }
            }

            if (!hit) continue

            val rawDist = if (side == 0) (sideDistX - deltaDistX) else (sideDistZ - deltaDistZ)
            val perpDist = (rawDist * cos(rayAngle - snapshot.playerAngle)).coerceAtLeast(0.18f)
            zBuffer[i] = perpDist

            val hitX = if (side == 0) snapshot.playerZ + rawDist * sinA else snapshot.playerX + rawDist * cosA
            val texU = hitX - floor(hitX.toDouble()).toFloat()

            val baseLineHeight = (h / perpDist) * effectiveZoom * 0.92f
            val wallHeight = when (cellType) {
                CellType.SKYSCRAPER -> baseLineHeight * 1.85f
                CellType.BARRICADE, CellType.FLARE_POST -> baseLineHeight * 0.42f
                else -> baseLineHeight * 1.25f
            }
            val bottomY = horizonY + baseLineHeight * 0.5f
            val topY = bottomY - wallHeight

            val fogFactor = (perpDist / 22f).coerceIn(0f, 0.92f)
            val headlightAdd = if (snapshot.inVehicle && abs(cameraX) < 0.35f) (1f - fogFactor) * 0.35f else 0f
            val sideShade = if (side == 1) 0.78f else 1.0f
            val light = (sideShade * (1f - fogFactor * 0.8f) + flashLight * (1f - fogFactor) + headlightAdd).coerceIn(0.08f, 1.15f)

            val baseColor = when (cellType) {
                CellType.SKYSCRAPER -> Color(0xFF283344)
                CellType.NEON_STORE -> Color(0xFF3A2937)
                CellType.METRO_BANK -> Color(0xFF35404E)
                CellType.BARRICADE -> Color(0xFF565D68)
                CellType.FLARE_POST -> Color(0xFF4A2518)
                else -> Color(0xFF252A34)
            }

            val shaded = lerp(Color(0xFF0A0D14), baseColor, light.coerceAtMost(1f))
            val xPos = i * (w / numRays.toFloat()) + shakeX

            drawRect(
                color = shaded,
                topLeft = Offset(xPos, topY),
                size = Size(stripWidth, wallHeight)
            )

            // Architectural details: glowing storefront neon / skyscraper windows / hazard stripes
            if (perpDist < 18f) {
                when (cellType) {
                    CellType.SKYSCRAPER -> {
                        val winCol = ((texU * 6f).toInt() % 2 == 0)
                        if (winCol) {
                            val lit = ((mapX * 13 + mapZ * 7 + (texU * 10).toInt()) % 5) == 0
                            val winColor = if (lit) Color(0xFFFFC857).copy(alpha = (1f - fogFactor) * 0.72f)
                            else Color(0xFF0F172A).copy(alpha = 0.65f)
                            val winH = wallHeight * 0.14f
                            for (row in 1..4) {
                                drawRect(
                                    color = winColor,
                                    topLeft = Offset(xPos, topY + wallHeight * (row * 0.19f)),
                                    size = Size(stripWidth * 0.85f, winH)
                                )
                            }
                        }
                    }
                    CellType.NEON_STORE -> {
                        val neonColor = if ((mapX + mapZ) % 2 == 0) Color(0xFFFF3B30) else Color(0xFF38BDF8)
                        drawRect(
                            color = neonColor.copy(alpha = (1f - fogFactor) * 0.88f),
                            topLeft = Offset(xPos, topY + wallHeight * 0.24f),
                            size = Size(stripWidth, wallHeight * 0.08f)
                        )
                    }
                    CellType.METRO_BANK -> {
                        drawRect(
                            color = Color(0xFF3B82F6).copy(alpha = (1f - fogFactor) * 0.65f),
                            topLeft = Offset(xPos, topY + wallHeight * 0.15f),
                            size = Size(stripWidth, wallHeight * 0.05f)
                        )
                    }
                    CellType.BARRICADE -> {
                        val stripe = ((texU * 8f).toInt() % 2 == 0)
                        if (stripe) {
                            drawRect(
                                color = Color(0xFFFFB020).copy(alpha = (1f - fogFactor) * 0.75f),
                                topLeft = Offset(xPos, topY + wallHeight * 0.18f),
                                size = Size(stripWidth, wallHeight * 0.20f)
                            )
                        }
                    }
                    CellType.FLARE_POST -> {
                        val flicker = 0.65f + 0.35f * sin(snapshot.car.sirenPhase * 3f + mapX)
                        drawCircle(
                            color = Color(0xFFFF6B1A).copy(alpha = (1f - fogFactor) * flicker * 0.7f),
                            radius = (stripWidth * 2.2f).coerceAtMost(36f),
                            center = Offset(xPos + stripWidth * 0.5f, topY)
                        )
                    }
                    else -> {}
                }
            }
        }

        // 4. Depth-Sorted 3D Billboards (Zombies, Armored SUV, Squadmates, Pickups, Particles)
        val items = mutableListOf<BillboardItem>()
        val halfFovTan = tan(baseFov * 0.5f)

        fun project(wx: Float, wz: Float): Pair<Float, Float>? {
            val dx = wx - snapshot.playerX
            val dz = wz - snapshot.playerZ
            val dist = hypot(dx.toDouble(), dz.toDouble()).toFloat()
            if (dist < 0.35f || dist > 26f) return null
            val relAngle = normalizeAngle(atan2(dz, dx) - snapshot.playerAngle)
            if (abs(relAngle) > baseFov * 0.72f) return null
            val sx = w * 0.5f * (1f + tan(relAngle) / halfFovTan) + shakeX
            val perpDist = dist * cos(relAngle).coerceAtLeast(0.2f)
            return sx to perpDist
        }

        // Parked Armored SUV (only when on foot!)
        if (!snapshot.inVehicle && snapshot.car.hp > 0) {
            project(snapshot.car.x, snapshot.car.z)?.let { (sx, pDist) ->
                items.add(BillboardItem(pDist, sx, (h / pDist) * effectiveZoom, kind = 2))
            }
        }

        // Zombies
        for (z in snapshot.zombies) {
            project(z.x, z.z)?.let { (sx, pDist) ->
                items.add(BillboardItem(pDist, sx, (h / pDist) * effectiveZoom * z.type.scale, kind = 0, zombie = z))
            }
        }

        // Pickups
        for (p in snapshot.pickups) {
            project(p.x, p.z)?.let { (sx, pDist) ->
                items.add(BillboardItem(pDist, sx, (h / pDist) * effectiveZoom, kind = 1, pickup = p))
            }
        }

        // Remote Squadmates
        for (ally in snapshot.squadBots) {
            project(ally.x, ally.z)?.let { (sx, pDist) ->
                items.add(BillboardItem(pDist, sx, (h / pDist) * effectiveZoom, kind = 3, ally = ally))
            }
        }

        // 3D Particles
        for (pt in snapshot.particles) {
            project(pt.x, pt.z)?.let { (sx, pDist) ->
                items.add(BillboardItem(pDist, sx, (h / pDist) * effectiveZoom, kind = 4, particle = pt))
            }
        }

        items.sortByDescending { it.dist }

        for (item in items) {
            val rayIdx = ((item.screenX / w) * numRays).toInt().coerceIn(0, numRays - 1)
            // Check zBuffer with small tolerance for tall zombies over half-barricades
            if (item.dist > zBuffer[rayIdx] + 0.35f) continue

            val fog = (item.dist / 22f).coerceIn(0f, 0.85f)
            when (item.kind) {
                0 -> item.zombie?.let { drawZombieSprite(it, item.screenX, horizonY, item.scaleHeight, fog) }
                1 -> item.pickup?.let { drawPickupSprite(it, item.screenX, horizonY, item.scaleHeight) }
                2 -> drawArmoredSuvSprite(snapshot.car, item.screenX, horizonY, item.scaleHeight, fog)
                3 -> item.ally?.let { drawSquadAllySprite(it, item.screenX, horizonY, item.scaleHeight, fog) }
                4 -> item.particle?.let { drawParticle3D(it, item.screenX, horizonY, item.scaleHeight) }
            }
        }

        // 5. Armored SUV Cockpit View when Driving
        if (snapshot.inVehicle) {
            drawCarCockpitOverlay(snapshot.car, w, h, shakeX, shakeY)
        }
    }
}

private fun DrawScope.drawSkylineSilhouettes(w: Float, horizonY: Float, angle: Float) {
    if (horizonY <= 0f) return
    val offsetPx = ((angle / (2f * PI.toFloat())) * w * 1.5f) % w
    val heights = floatArrayOf(0.28f, 0.42f, 0.22f, 0.50f, 0.31f, 0.45f, 0.26f, 0.39f, 0.48f, 0.30f)
    val count = heights.size
    val blockW = w / 7f
    for (i in -3..count + 3) {
        val idx = ((i % count) + count) % count
        val bh = horizonY * heights[idx]
        val bx = i * blockW - offsetPx
        drawRect(
            color = Color(0xFF0E121D),
            topLeft = Offset(bx, horizonY - bh),
            size = Size(blockW * 0.92f, bh)
        )
    }
}

private fun DrawScope.drawZombieSprite(
    z: ZombieEntity,
    cx: Float,
    horizonY: Float,
    spriteH: Float,
    fog: Float
) {
    val bodyW = spriteH * 0.44f
    val bottomY = horizonY + spriteH * 0.50f
    val topY = bottomY - spriteH * 0.92f
    val sway = sin(z.animPhase) * bodyW * 0.14f

    val bodyTint = if (z.hitFlash > 0f) Color.White else lerp(z.type.bodyColor, Color(0xFF0B0E14), fog)
    val limbTint = if (z.hitFlash > 0f) Color.White else lerp(z.type.bodyColor.copy(alpha = 0.85f), Color(0xFF0B0E14), fog)

    // Ground shadow
    drawOval(
        color = Color(0x66000000),
        topLeft = Offset(cx - bodyW * 0.55f, bottomY - spriteH * 0.06f),
        size = Size(bodyW * 1.1f, spriteH * 0.12f)
    )

    // Legs (animated walk cycle)
    val legH = spriteH * 0.36f
    val legW = bodyW * 0.26f
    drawRoundRect(
        color = limbTint,
        topLeft = Offset(cx - bodyW * 0.30f + sway * 0.4f, bottomY - legH),
        size = Size(legW, legH),
        cornerRadius = CornerRadius(4f, 4f)
    )
    drawRoundRect(
        color = limbTint,
        topLeft = Offset(cx + bodyW * 0.04f - sway * 0.4f, bottomY - legH),
        size = Size(legW, legH),
        cornerRadius = CornerRadius(4f, 4f)
    )

    // Torso
    val torsoTop = topY + spriteH * 0.22f
    val torsoH = spriteH * 0.38f
    drawRoundRect(
        color = bodyTint,
        topLeft = Offset(cx - bodyW * 0.42f + sway * 0.3f, torsoTop),
        size = Size(bodyW * 0.84f, torsoH),
        cornerRadius = CornerRadius(8f, 8f)
    )

    // Outstretched Zombie Arms
    val armW = bodyW * 0.22f
    val armH = spriteH * 0.28f
    drawRoundRect(
        color = limbTint,
        topLeft = Offset(cx - bodyW * 0.62f + sway, torsoTop + spriteH * 0.04f),
        size = Size(armW, armH),
        cornerRadius = CornerRadius(6f, 6f)
    )
    drawRoundRect(
        color = limbTint,
        topLeft = Offset(cx + bodyW * 0.40f - sway, torsoTop + spriteH * 0.04f),
        size = Size(armW, armH),
        cornerRadius = CornerRadius(6f, 6f)
    )

    // Head + Glowing Eyes
    val headSize = spriteH * 0.23f
    val headX = cx - headSize * 0.5f + sway * 0.4f
    drawCircle(
        color = bodyTint,
        radius = headSize * 0.55f,
        center = Offset(headX + headSize * 0.5f, topY + headSize * 0.5f)
    )

    if (z.type == ZombieType.RIOT_BRUTE) {
        // Armored Helmet Visor
        drawRect(
            color = Color(0xFFFFB020),
            topLeft = Offset(headX + headSize * 0.15f, topY + headSize * 0.34f),
            size = Size(headSize * 0.70f, headSize * 0.18f)
        )
    } else {
        val eyeR = (headSize * 0.11f).coerceAtLeast(1.8f)
        drawCircle(
            color = z.type.accentColor,
            radius = eyeR,
            center = Offset(headX + headSize * 0.32f, topY + headSize * 0.45f)
        )
        drawCircle(
            color = z.type.accentColor,
            radius = eyeR,
            center = Offset(headX + headSize * 0.68f, topY + headSize * 0.45f)
        )
    }

    // Overhead Health Bar when damaged
    if (z.hp < z.maxHp) {
        val barW = bodyW * 1.05f
        val barH = (spriteH * 0.045f).coerceIn(3f, 8f)
        val pct = (z.hp.toFloat() / z.maxHp.toFloat()).coerceIn(0f, 1f)
        drawRect(
            color = Color(0xAA000000),
            topLeft = Offset(cx - barW * 0.5f, topY - barH - 6f),
            size = Size(barW, barH)
        )
        drawRect(
            color = if (z.type == ZombieType.RIOT_BRUTE) Color(0xFFFFB020) else Color(0xFFFF3B30),
            topLeft = Offset(cx - barW * 0.5f, topY - barH - 6f),
            size = Size(barW * pct, barH)
        )
    }
}

private fun DrawScope.drawArmoredSuvSprite(
    car: CarState,
    cx: Float,
    horizonY: Float,
    scaleH: Float,
    fog: Float
) {
    val carW = scaleH * 1.45f
    val carH = scaleH * 0.88f
    val bottomY = horizonY + scaleH * 0.50f
    val topY = bottomY - carH

    val hull = lerp(Color(0xFF283242), Color(0xFF0A0E14), fog)
    val glass = lerp(Color(0xFF0E1726), Color(0xFF0A0E14), fog)

    // Shadow
    drawOval(
        color = Color(0x88000000),
        topLeft = Offset(cx - carW * 0.54f, bottomY - carH * 0.12f),
        size = Size(carW * 1.08f, carH * 0.22f)
    )

    // Tires
    val tireW = carW * 0.18f
    val tireH = carH * 0.26f
    drawRoundRect(
        color = Color(0xFF0D0F14),
        topLeft = Offset(cx - carW * 0.45f, bottomY - tireH),
        size = Size(tireW, tireH),
        cornerRadius = CornerRadius(6f, 6f)
    )
    drawRoundRect(
        color = Color(0xFF0D0F14),
        topLeft = Offset(cx + carW * 0.27f, bottomY - tireH),
        size = Size(tireW, tireH),
        cornerRadius = CornerRadius(6f, 6f)
    )

    // Armored SUV Chassis
    drawRoundRect(
        color = hull,
        topLeft = Offset(cx - carW * 0.48f, topY + carH * 0.32f),
        size = Size(carW * 0.96f, carH * 0.54f),
        cornerRadius = CornerRadius(10f, 10f)
    )

    // Cabin / Windshield
    drawRoundRect(
        color = hull,
        topLeft = Offset(cx - carW * 0.36f, topY + carH * 0.08f),
        size = Size(carW * 0.72f, carH * 0.32f),
        cornerRadius = CornerRadius(10f, 10f)
    )
    drawRoundRect(
        color = glass,
        topLeft = Offset(cx - carW * 0.30f, topY + carH * 0.13f),
        size = Size(carW * 0.60f, carH * 0.20f),
        cornerRadius = CornerRadius(6f, 6f)
    )

    // Police Tactical Door Stripe
    drawRect(
        color = Color(0xFF38BDF8).copy(alpha = 0.7f * (1f - fog)),
        topLeft = Offset(cx - carW * 0.44f, topY + carH * 0.54f),
        size = Size(carW * 0.88f, carH * 0.08f)
    )

    // Headlights
    val hlR = (carW * 0.055f).coerceAtLeast(3f)
    drawCircle(Color(0xFFFFF3C4), hlR, Offset(cx - carW * 0.32f, topY + carH * 0.68f))
    drawCircle(Color(0xFFFFF3C4), hlR, Offset(cx + carW * 0.32f, topY + carH * 0.68f))

    // Flashing Roof Lightbar
    val redOn = sin(car.sirenPhase) > 0f
    drawRect(
        color = if (redOn) Color(0xFFFF3B30) else Color(0xFF3B82F6),
        topLeft = Offset(cx - carW * 0.16f, topY + carH * 0.02f),
        size = Size(carW * 0.16f, carH * 0.07f)
    )
    drawRect(
        color = if (!redOn) Color(0xFFFF3B30) else Color(0xFF3B82F6),
        topLeft = Offset(cx, topY + carH * 0.02f),
        size = Size(carW * 0.16f, carH * 0.07f)
    )
}

private fun DrawScope.drawSquadAllySprite(
    ally: SquadAllyVisual,
    cx: Float,
    horizonY: Float,
    scaleH: Float,
    fog: Float
) {
    val w = scaleH * 0.42f
    val bottomY = horizonY + scaleH * 0.50f
    val topY = bottomY - scaleH * 0.90f
    val gearColor = lerp(Color(0xFF2563EB), Color(0xFF0A0E14), fog)
    drawRoundRect(
        color = gearColor,
        topLeft = Offset(cx - w * 0.38f, topY + scaleH * 0.20f),
        size = Size(w * 0.76f, scaleH * 0.52f),
        cornerRadius = CornerRadius(8f, 8f)
    )
    drawCircle(
        color = Color(0xFF38BDF8),
        radius = scaleH * 0.11f,
        center = Offset(cx, topY + scaleH * 0.10f)
    )
    if (ally.speaking) {
        drawCircle(
            color = Color(0xFF10B981),
            radius = scaleH * 0.16f,
            center = Offset(cx, topY - scaleH * 0.06f),
            style = Stroke(width = 3f)
        )
    }
}

private fun DrawScope.drawPickupSprite(
    p: DroppedPickup,
    cx: Float,
    horizonY: Float,
    scaleH: Float
) {
    val crateSize = (scaleH * 0.28f).coerceAtLeast(8f)
    val bob = sin(p.bobPhase) * crateSize * 0.2f
    val py = horizonY + scaleH * 0.34f - crateSize * 0.5f + bob
    val col = when (p.type) {
        PickupType.AMMO -> Color(0xFFFFB020)
        PickupType.MEDKIT -> Color(0xFF10B981)
        PickupType.ARMOR -> Color(0xFF38BDF8)
    }
    drawCircle(
        color = col.copy(alpha = 0.25f),
        radius = crateSize * 0.95f,
        center = Offset(cx, py + crateSize * 0.5f)
    )
    drawRoundRect(
        color = col,
        topLeft = Offset(cx - crateSize * 0.5f, py),
        size = Size(crateSize, crateSize),
        cornerRadius = CornerRadius(6f, 6f)
    )
}

private fun DrawScope.drawParticle3D(
    pt: Particle3D,
    cx: Float,
    horizonY: Float,
    scaleH: Float
) {
    val alpha = (pt.life / pt.maxLife).coerceIn(0f, 1f)
    val py = horizonY + (0.5f - pt.y) * scaleH
    val r = (pt.size * scaleH * 0.65f).coerceIn(2f, 14f)
    drawCircle(
        color = pt.color.copy(alpha = alpha),
        radius = r,
        center = Offset(cx, py)
    )
}

private fun DrawScope.drawCarCockpitOverlay(
    car: CarState,
    w: Float,
    h: Float,
    shakeX: Float,
    shakeY: Float
) {
    // Hood visible through windshield
    drawPath(
        path = Path().apply {
            moveTo(w * 0.15f + shakeX, h * 0.85f + shakeY)
            lineTo(w * 0.26f + shakeX, h * 0.67f + shakeY)
            lineTo(w * 0.74f + shakeX, h * 0.67f + shakeY)
            lineTo(w * 0.85f + shakeX, h * 0.85f + shakeY)
            close()
        },
        brush = Brush.verticalGradient(
            colors = listOf(Color(0xFF28313E), Color(0xFF161C24)),
            startY = h * 0.67f,
            endY = h * 0.85f
        )
    )
    // Hood tactical rib
    drawLine(
        color = Color(0xFF3E4B5E),
        start = Offset(w * 0.5f + shakeX, h * 0.68f + shakeY),
        end = Offset(w * 0.5f + shakeX, h * 0.85f + shakeY),
        strokeWidth = 4f
    )

    // Armored windshield pillars
    drawPath(
        path = Path().apply {
            moveTo(0f, 0f)
            lineTo(w * 0.14f, 0f)
            lineTo(w * 0.06f, h * 0.76f)
            lineTo(0f, h * 0.76f)
            close()
        },
        color = Color(0xFF0D1118)
    )
    drawPath(
        path = Path().apply {
            moveTo(w, 0f)
            lineTo(w * 0.86f, 0f)
            lineTo(w * 0.94f, h * 0.76f)
            lineTo(w, h * 0.76f)
            close()
        },
        color = Color(0xFF0D1118)
    )

    // Dashboard frame
    drawRect(
        color = Color(0xFF0B0E14),
        topLeft = Offset(0f, h * 0.76f + shakeY * 0.4f),
        size = Size(w, h * 0.26f)
    )
    drawLine(
        color = Color(0xFF2E3848),
        start = Offset(0f, h * 0.76f + shakeY * 0.4f),
        end = Offset(w, h * 0.76f + shakeY * 0.4f),
        strokeWidth = 4f
    )

    // Steering wheel rotating with car.steerAngle
    val wheelCenter = Offset(w * 0.30f + shakeX * 0.5f, h * 0.89f + shakeY * 0.4f)
    val wheelR = (h * 0.14f).coerceIn(55f, 115f)
    rotate(degrees = (car.steerAngle * 95f), pivot = wheelCenter) {
        drawCircle(
            color = Color(0xFF1F2633),
            radius = wheelR,
            center = wheelCenter,
            style = Stroke(width = wheelR * 0.16f)
        )
        drawCircle(
            color = Color(0xFFFF3B30),
            radius = wheelR * 0.08f,
            center = Offset(wheelCenter.x, wheelCenter.y - wheelR)
        )
        drawLine(
            color = Color(0xFF293242),
            start = Offset(wheelCenter.x - wheelR * 0.9f, wheelCenter.y),
            end = Offset(wheelCenter.x + wheelR * 0.9f, wheelCenter.y),
            strokeWidth = wheelR * 0.15f
        )
        drawLine(
            color = Color(0xFF293242),
            start = wheelCenter,
            end = Offset(wheelCenter.x, wheelCenter.y + wheelR * 0.9f),
            strokeWidth = wheelR * 0.15f
        )
    }
}

private fun normalizeAngle(a: Float): Float {
    var r = a
    while (r > PI) r -= (2 * PI).toFloat()
    while (r < -PI) r += (2 * PI).toFloat()
    return r
}
