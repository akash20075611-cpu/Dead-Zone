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
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.withTransform
import com.example.model.ReticleType
import com.example.model.SkinPattern
import com.example.model.WeaponCatalog
import com.example.model.WeaponCategory
import com.example.model.WeaponLoadout
import com.example.model.WeaponSkin
import com.example.model.WeaponSpec
import kotlin.math.cos
import kotlin.math.sin

@Composable
fun FirstPersonWeaponOverlay(
    snapshot: GameSnapshot,
    loadout: WeaponLoadout,
    modifier: Modifier = Modifier
) {
    val spec = WeaponCatalog.getWeapon(loadout.weaponId)
    val stats = WeaponCatalog.computeEffectiveStats(spec, loadout)
    val skin = WeaponCatalog.getSkin(loadout.skinId)
    val wState = snapshot.weaponState

    Canvas(modifier = modifier.fillMaxSize()) {
        val w = size.width
        val h = size.height
        if (w <= 0f || h <= 0f) return@Canvas

        // 1. Tactical Laser Beam (when laser sight is equipped)
        if (stats.hasLaser && wState.reloadStage == ReloadStage.NONE) {
            val startX = lerpF(w * 0.71f, w * 0.51f, snapshot.adsProgress)
            val startY = lerpF(h * 0.76f, h * 0.54f, snapshot.adsProgress)
            drawLine(
                brush = Brush.linearGradient(
                    colors = listOf(Color(0xBB10B981), Color(0x4410B981)),
                    start = Offset(startX, startY),
                    end = Offset(w * 0.5f, h * 0.5f)
                ),
                start = Offset(startX, startY),
                end = Offset(w * 0.5f, h * 0.5f),
                strokeWidth = 2.5f
            )
            drawCircle(
                color = Color(0xFF10B981),
                radius = 4f,
                center = Offset(w * 0.5f, h * 0.5f)
            )
        }

        // 2. Ejected Brass Shell Casings
        for (shell in snapshot.shellCasings) {
            rotate(degrees = shell.angle * 57.3f, pivot = Offset(shell.x * w, shell.y * h)) {
                drawRoundRect(
                    color = Color(0xFFEAB308).copy(alpha = (shell.life / 0.55f).coerceIn(0f, 1f)),
                    topLeft = Offset(shell.x * w - 7f, shell.y * h - 3f),
                    size = Size(14f, 6f),
                    cornerRadius = CornerRadius(2f, 2f)
                )
            }
        }

        // 3. Multi-stage Reload Offsets & Receiver Tilt
        val reloadFrac = if (wState.reloadDuration > 0f) {
            (wState.reloadTimer / wState.reloadDuration).coerceIn(0f, 1f)
        } else 0f

        var tiltDeg = 0f
        var magDropY = 0f
        var boltPullPx = wState.boltCycleProgress * 22f
        var shellSlide = 0f
        var reloadBobY = 0f

        when (wState.reloadStage) {
            ReloadStage.MAG_OUT -> {
                val p = (reloadFrac / 0.34f).coerceIn(0f, 1f)
                tiltDeg = -22f * p
                magDropY = p * h * 0.28f
                reloadBobY = p * 26f
            }
            ReloadStage.MAG_IN -> {
                val p = ((reloadFrac - 0.34f) / 0.38f).coerceIn(0f, 1f)
                tiltDeg = -22f + 12f * p
                magDropY = (1f - p) * h * 0.28f
                reloadBobY = 26f - 10f * sin(p * 3.14f)
            }
            ReloadStage.BOLT_RACK -> {
                val p = ((reloadFrac - 0.72f) / 0.28f).coerceIn(0f, 1f)
                tiltDeg = -10f * (1f - p)
                boltPullPx = sin(p * 3.14f) * 34f
                reloadBobY = 12f * (1f - p)
            }
            ReloadStage.SHELL_INSERT -> {
                tiltDeg = -26f
                shellSlide = reloadFrac
                reloadBobY = 18f
            }
            ReloadStage.NONE -> {}
        }

        // 4. First-Person Weapon Position (Hip vs ADS + Recoil + Walk Bob)
        val walkX = cos(snapshot.walkBobPhase) * (snapshot.moveSpeed * 3.2f) * (1f - snapshot.adsProgress * 0.7f)
        val walkY = sin(snapshot.walkBobPhase * 2f) * (snapshot.moveSpeed * 2.6f) * (1f - snapshot.adsProgress * 0.7f)
        val recoilY = wState.recoilKick * 28f
        val recoilX = wState.recoilKick * 12f * (1f - snapshot.adsProgress * 0.75f)

        val anchorX = lerpF(w * 0.67f, w * 0.50f, snapshot.adsProgress) + walkX + recoilX
        val anchorY = lerpF(h * 0.76f, h * 0.63f, snapshot.adsProgress) + walkY + recoilY + reloadBobY

        // 5. Muzzle Flash Starburst
        if (wState.muzzleFlashAlpha > 0.05f) {
            val flashCenter = Offset(
                lerpF(anchorX - w * 0.14f, w * 0.50f, snapshot.adsProgress),
                lerpF(anchorY - h * 0.13f, h * 0.49f, snapshot.adsProgress)
            )
            val flashR = (58f * wState.muzzleFlashAlpha).coerceAtLeast(18f)
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(
                        Color(0xFFFFF7D6).copy(alpha = wState.muzzleFlashAlpha),
                        Color(0xFFFF9800).copy(alpha = wState.muzzleFlashAlpha * 0.65f),
                        Color.Transparent
                    ),
                    center = flashCenter,
                    radius = flashR * 1.4f
                ),
                radius = flashR * 1.4f,
                center = flashCenter
            )
        }

        // 6. Draw First-Person Weapon Body + Attachments + Skin + Hands
        withTransform({
            translate(left = anchorX, top = anchorY)
            rotate(degrees = tiltDeg + wState.recoilRoll * 45f, pivot = Offset.Zero)
            val scale = lerpF(1.0f, 1.12f, snapshot.adsProgress) * (w / 420f).coerceIn(0.85f, 1.45f)
            scale(scaleX = scale, scaleY = scale, pivot = Offset.Zero)
        }) {
            drawFirstPersonGunModel(
                spec = spec,
                loadout = loadout,
                skin = skin,
                magDropY = magDropY,
                boltPullPx = boltPullPx,
                shellSlide = shellSlide,
                adsProgress = snapshot.adsProgress
            )
        }

        // 7. ADS Scope / Holographic Sight Overlay (when aiming down sights)
        if (snapshot.adsProgress > 0.65f && wState.reloadStage == ReloadStage.NONE) {
            drawAdsOpticSight(
                reticleType = stats.reticleType,
                alpha = ((snapshot.adsProgress - 0.65f) / 0.35f).coerceIn(0f, 1f),
                w = w,
                h = h
            )
        }
    }
}

private fun DrawScope.drawFirstPersonGunModel(
    spec: WeaponSpec,
    loadout: WeaponLoadout,
    skin: WeaponSkin,
    magDropY: Float,
    boltPullPx: Float,
    shellSlide: Float,
    adsProgress: Float
) {
    val barrelLen = 170f * spec.lengthRatio
    val bodyColor = skin.primaryColor
    val darkSteel = skin.secondaryColor
    val accent = skin.accentColor

    // Perspective receiver angle shifts toward center as ADS increases
    val skewX = lerpF(-32f, 0f, adsProgress)

    // Back Glove / Grip Hand
    drawRoundRect(
        color = Color(0xFF1F242D),
        topLeft = Offset(18f, 20f),
        size = Size(54f, 92f),
        cornerRadius = CornerRadius(14f, 14f)
    )

    // Magazine (animated drop/insert during reload!)
    if (spec.category != WeaponCategory.SHOTGUN) {
        val magW = if (loadout.magazineId == "ext_mag") 34f else 26f
        val magH = if (loadout.magazineId == "ext_mag") 95f else 68f
        val magCol = when (loadout.magazineId) {
            "fast_mag" -> Color(0xFF38BDF8)
            "ap_rounds" -> Color(0xFFFFB020)
            else -> darkSteel
        }
        drawRoundRect(
            color = magCol,
            topLeft = Offset(-22f + skewX * 0.4f, 18f + magDropY),
            size = Size(magW, magH),
            cornerRadius = CornerRadius(6f, 6f)
        )
        if (loadout.magazineId == "fast_mag") {
            drawCircle(
                color = Color(0xFF64748B),
                radius = 10f,
                center = Offset(-22f + skewX * 0.4f + magW * 0.5f, 18f + magDropY + magH),
                style = Stroke(width = 4f)
            )
        }
    } else if (shellSlide > 0f) {
        // 12-Gauge Red Shell sliding up into SPAS-12 port
        val sy = (1f - shellSlide) * 70f
        drawRoundRect(
            color = Color(0xFFFF3B30),
            topLeft = Offset(-18f, 12f + sy),
            size = Size(14f, 34f),
            cornerRadius = CornerRadius(4f, 4f)
        )
        drawRect(
            color = Color(0xFFFFD166),
            topLeft = Offset(-18f, 36f + sy),
            size = Size(14f, 10f)
        )
    }

    // Main Receiver Body
    drawRoundRect(
        color = bodyColor,
        topLeft = Offset(-65f + skewX * 0.3f, -26f),
        size = Size(130f, 52f),
        cornerRadius = CornerRadius(10f, 10f)
    )

    // Camo Skin Accent Stripe / Pattern
    when (skin.pattern) {
        SkinPattern.TIGER_STRIPE, SkinPattern.DIGITAL_CAMO -> {
            drawRect(
                color = accent.copy(alpha = 0.72f),
                topLeft = Offset(-50f + skewX * 0.3f, -14f),
                size = Size(92f, 10f)
            )
        }
        SkinPattern.NEON_CIRCUIT, SkinPattern.ARCTIC_HEX -> {
            drawLine(
                color = accent,
                start = Offset(-60f + skewX * 0.3f, 8f),
                end = Offset(55f + skewX * 0.3f, 8f),
                strokeWidth = 4f
            )
        }
        SkinPattern.METALLIC_GOLD -> {
            drawRoundRect(
                color = accent.copy(alpha = 0.35f),
                topLeft = Offset(-65f + skewX * 0.3f, -26f),
                size = Size(130f, 18f),
                cornerRadius = CornerRadius(8f, 8f)
            )
        }
        SkinPattern.SOLID_MATTE -> {}
    }

    // Barrel + Handguard extending forward-left toward crosshair
    val barrelEndX = -65f - barrelLen * 0.55f + skewX
    val barrelEndY = -68f - spec.lengthRatio * 14f
    drawLine(
        color = darkSteel,
        start = Offset(-45f + skewX * 0.3f, -12f),
        end = Offset(barrelEndX, barrelEndY),
        strokeWidth = if (spec.category == WeaponCategory.SHOTGUN) 22f else 17f,
        cap = StrokeCap.Round
    )

    // Muzzle Attachment
    when (loadout.muzzleId) {
        "suppressor" -> {
            drawLine(
                color = Color(0xFF151922),
                start = Offset(barrelEndX, barrelEndY),
                end = Offset(barrelEndX - 38f, barrelEndY - 14f),
                strokeWidth = 24f,
                cap = StrokeCap.Round
            )
        }
        "compensator", "breacher_brake" -> {
            drawLine(
                color = accent,
                start = Offset(barrelEndX, barrelEndY),
                end = Offset(barrelEndX - 20f, barrelEndY - 7f),
                strokeWidth = 22f,
                cap = StrokeCap.Butt
            )
        }
    }

    // Underbarrel Attachment
    when (loadout.underbarrelId) {
        "angled_grip" -> {
            drawLine(
                color = darkSteel,
                start = Offset(-72f + skewX * 0.5f, -22f),
                end = Offset(-86f + skewX * 0.5f, 18f),
                strokeWidth = 14f,
                cap = StrokeCap.Round
            )
        }
        "laser_sight" -> {
            drawCircle(
                color = Color(0xFF10B981),
                radius = 7f,
                center = Offset(barrelEndX + 16f, barrelEndY + 8f)
            )
        }
        "bipod_stab" -> {
            drawLine(
                color = Color(0xFF475569),
                start = Offset(barrelEndX + 14f, barrelEndY + 6f),
                end = Offset(barrelEndX + 8f, barrelEndY + 34f),
                strokeWidth = 8f,
                cap = StrokeCap.Round
            )
        }
    }

    // Moving Charging Handle / Bolt Carrier (kicks back on fire & reload!)
    drawRoundRect(
        color = Color(0xFF94A3B8),
        topLeft = Offset(-22f + boltPullPx + skewX * 0.3f, -20f),
        size = Size(34f, 10f),
        cornerRadius = CornerRadius(4f, 4f)
    )

    // Top Optic Mount
    when (loadout.opticId) {
        "red_dot" -> {
            drawRoundRect(
                color = darkSteel,
                topLeft = Offset(-28f + skewX * 0.25f, -48f),
                size = Size(44f, 22f),
                cornerRadius = CornerRadius(6f, 6f)
            )
            drawCircle(Color(0xFFFF3B30), 3.5f, Offset(-6f + skewX * 0.25f, -38f))
        }
        "holo_eotech" -> {
            drawRoundRect(
                color = darkSteel,
                topLeft = Offset(-32f + skewX * 0.25f, -54f),
                size = Size(54f, 28f),
                cornerRadius = CornerRadius(6f, 6f)
            )
            drawCircle(Color(0xFFFF3B30), 6f, Offset(-5f + skewX * 0.25f, -40f), style = Stroke(width = 2f))
        }
        "acog_3x" -> {
            drawRoundRect(
                color = Color(0xFF1E293B),
                topLeft = Offset(-46f + skewX * 0.25f, -58f),
                size = Size(78f, 30f),
                cornerRadius = CornerRadius(12f, 12f)
            )
            drawCircle(Color(0xFF38BDF8), 9f, Offset(-42f + skewX * 0.25f, -43f))
        }
    }

    // Front Supporting Glove
    drawRoundRect(
        color = Color(0xFF252B36),
        topLeft = Offset(-98f + skewX * 0.5f, -8f),
        size = Size(46f, 52f),
        cornerRadius = CornerRadius(14f, 14f)
    )
}

private fun DrawScope.drawAdsOpticSight(
    reticleType: ReticleType,
    alpha: Float,
    w: Float,
    h: Float
) {
    val cx = w * 0.5f
    val cy = h * 0.5f
    when (reticleType) {
        ReticleType.IRON -> {
            drawLine(
                color = Color(0xFFFFB020).copy(alpha = alpha),
                start = Offset(cx, cy - 10f),
                end = Offset(cx, cy + 4f),
                strokeWidth = 4f
            )
        }
        ReticleType.RED_DOT -> {
            drawCircle(
                color = Color(0xFF0A0D14).copy(alpha = alpha * 0.85f),
                radius = 58f,
                center = Offset(cx, cy),
                style = Stroke(width = 6f)
            )
            drawCircle(
                color = Color(0xFFFF3B30).copy(alpha = alpha),
                radius = 4.5f,
                center = Offset(cx, cy)
            )
        }
        ReticleType.HOLO_EOTECH -> {
            drawRoundRect(
                color = Color(0xFF0A0D14).copy(alpha = alpha * 0.88f),
                topLeft = Offset(cx - 72f, cy - 62f),
                size = Size(144f, 124f),
                cornerRadius = CornerRadius(18f, 18f),
                style = Stroke(width = 8f)
            )
            drawCircle(
                color = Color(0xFFFF3B30).copy(alpha = alpha),
                radius = 22f,
                center = Offset(cx, cy),
                style = Stroke(width = 2.5f)
            )
            drawCircle(
                color = Color(0xFFFF3B30).copy(alpha = alpha),
                radius = 3f,
                center = Offset(cx, cy)
            )
        }
        ReticleType.ACOG_CROSSHAIR -> {
            val scopeR = (h * 0.34f).coerceIn(110f, 220f)
            // Scope outer vignette ring
            drawCircle(
                color = Color(0xCC05070B).copy(alpha = alpha),
                radius = scopeR + 140f,
                center = Offset(cx, cy),
                style = Stroke(width = 280f)
            )
            drawCircle(
                color = Color(0xFF1F2937).copy(alpha = alpha),
                radius = scopeR,
                center = Offset(cx, cy),
                style = Stroke(width = 8f)
            )
            drawLine(
                color = Color(0xFF38BDF8).copy(alpha = alpha * 0.85f),
                start = Offset(cx - scopeR, cy),
                end = Offset(cx + scopeR, cy),
                strokeWidth = 2f
            )
            drawLine(
                color = Color(0xFF38BDF8).copy(alpha = alpha * 0.85f),
                start = Offset(cx, cy - scopeR),
                end = Offset(cx, cy + scopeR),
                strokeWidth = 2f
            )
            drawCircle(
                color = Color(0xFFFF3B30).copy(alpha = alpha),
                radius = 4f,
                center = Offset(cx, cy)
            )
        }
    }
}

/**
 * High-detail side-profile Gunsmith Blueprint Canvas used in the Armory Customization screen.
 */
@Composable
fun ArmoryWeaponPreviewCanvas(
    spec: WeaponSpec,
    loadout: WeaponLoadout,
    recoilPulse: Float,
    muzzleFlash: Float,
    reloadFrac: Float,
    isReloading: Boolean,
    modifier: Modifier = Modifier
) {
    val skin = WeaponCatalog.getSkin(loadout.skinId)
    Canvas(modifier = modifier) {
        val w = size.width
        val h = size.height
        if (w <= 0f || h <= 0f) return@Canvas

        // Subtle tactical workbench blueprint grid
        val step = 28f
        var gx = 0f
        while (gx < w) {
            drawLine(Color(0x1438BDF8), Offset(gx, 0f), Offset(gx, h), strokeWidth = 1f)
            gx += step
        }
        var gy = 0f
        while (gy < h) {
            drawLine(Color(0x1438BDF8), Offset(0f, gy), Offset(w, gy), strokeWidth = 1f)
            gy += step
        }

        val cx = w * 0.5f + recoilPulse * 18f
        val cy = h * 0.52f
        val scale = (w / 360f).coerceIn(0.8f, 1.55f)
        val tilt = if (isReloading) -10f * sin(reloadFrac * 3.14f) else -recoilPulse * 6f
        val magDrop = if (isReloading) sin(reloadFrac * 3.14f) * 48f else 0f

        withTransform({
            translate(left = cx, top = cy)
            rotate(degrees = tilt, pivot = Offset.Zero)
            scale(scaleX = scale, scaleY = scale, pivot = Offset.Zero)
        }) {
            val len = 118f * spec.lengthRatio
            val bodyCol = skin.primaryColor
            val darkSteel = skin.secondaryColor
            val accent = skin.accentColor

            // Stock (except sidearm)
            if (spec.category != WeaponCategory.SIDEARM) {
                drawRoundRect(
                    color = darkSteel,
                    topLeft = Offset(-len * 0.92f, -14f),
                    size = Size(58f, 34f),
                    cornerRadius = CornerRadius(6f, 6f)
                )
            }

            // Pistol Grip
            drawRoundRect(
                color = darkSteel,
                topLeft = Offset(-46f, 12f),
                size = Size(24f, 44f),
                cornerRadius = CornerRadius(6f, 6f)
            )

            // Magazine
            if (spec.category != WeaponCategory.SHOTGUN) {
                val magW = if (loadout.magazineId == "ext_mag") 30f else 22f
                val magH = if (loadout.magazineId == "ext_mag") 68f else 48f
                val magCol = when (loadout.magazineId) {
                    "fast_mag" -> Color(0xFF38BDF8)
                    "ap_rounds" -> Color(0xFFFFB020)
                    else -> darkSteel
                }
                drawRoundRect(
                    color = magCol,
                    topLeft = Offset(-8f, 16f + magDrop),
                    size = Size(magW, magH),
                    cornerRadius = CornerRadius(5f, 5f)
                )
            }

            // Upper & Lower Receiver
            drawRoundRect(
                color = bodyCol,
                topLeft = Offset(-52f, -20f),
                size = Size(105f, 38f),
                cornerRadius = CornerRadius(8f, 8f)
            )

            // Skin finish overlay
            drawRect(
                color = accent.copy(alpha = if (skin.pattern == SkinPattern.SOLID_MATTE) 0.18f else 0.72f),
                topLeft = Offset(-42f, -8f),
                size = Size(85f, 7f)
            )

            // Handguard & Barrel
            drawRoundRect(
                color = bodyCol,
                topLeft = Offset(48f, -16f),
                size = Size(len * 0.56f, 24f),
                cornerRadius = CornerRadius(5f, 5f)
            )
            val barrelTipX = 48f + len * 0.78f
            drawRect(
                color = darkSteel,
                topLeft = Offset(48f + len * 0.52f, -10f),
                size = Size(len * 0.28f, 10f)
            )

            // Muzzle Attachment
            when (loadout.muzzleId) {
                "suppressor" -> {
                    drawRoundRect(
                        color = Color(0xFF151A24),
                        topLeft = Offset(barrelTipX, -14f),
                        size = Size(44f, 18f),
                        cornerRadius = CornerRadius(5f, 5f)
                    )
                }
                "compensator", "breacher_brake" -> {
                    drawRoundRect(
                        color = accent,
                        topLeft = Offset(barrelTipX, -13f),
                        size = Size(24f, 16f),
                        cornerRadius = CornerRadius(3f, 3f)
                    )
                }
            }

            // Underbarrel Attachment
            when (loadout.underbarrelId) {
                "angled_grip" -> {
                    drawRoundRect(
                        color = darkSteel,
                        topLeft = Offset(66f, 8f),
                        size = Size(24f, 28f),
                        cornerRadius = CornerRadius(6f, 6f)
                    )
                }
                "laser_sight" -> {
                    drawRoundRect(
                        color = Color(0xFF10B981),
                        topLeft = Offset(74f, 8f),
                        size = Size(28f, 12f),
                        cornerRadius = CornerRadius(4f, 4f)
                    )
                    drawLine(
                        color = Color(0x8810B981),
                        start = Offset(102f, 14f),
                        end = Offset(barrelTipX + 80f, 14f),
                        strokeWidth = 2.5f
                    )
                }
                "bipod_stab" -> {
                    drawLine(
                        color = Color(0xFF64748B),
                        start = Offset(barrelTipX - 18f, 8f),
                        end = Offset(barrelTipX - 4f, 38f),
                        strokeWidth = 6f,
                        cap = StrokeCap.Round
                    )
                }
            }

            // Optic Attachment
            when (loadout.opticId) {
                "iron_sights" -> {
                    drawRect(darkSteel, Offset(-30f, -30f), Size(12f, 10f))
                    drawRect(darkSteel, Offset(54f, -26f), Size(10f, 10f))
                }
                "red_dot" -> {
                    drawRoundRect(darkSteel, Offset(-16f, -38f), Size(38f, 18f), CornerRadius(4f, 4f))
                    drawCircle(Color(0xFFFF3B30), 3f, Offset(3f, -29f))
                }
                "holo_eotech" -> {
                    drawRoundRect(darkSteel, Offset(-22f, -44f), Size(48f, 24f), CornerRadius(5f, 5f))
                    drawCircle(Color(0xFFFF3B30), 5f, Offset(2f, -32f), style = Stroke(width = 2f))
                }
                "acog_3x" -> {
                    drawRoundRect(Color(0xFF1E293B), Offset(-34f, -46f), Size(74f, 24f), CornerRadius(10f, 10f))
                    drawCircle(Color(0xFF38BDF8), 7f, Offset(36f, -34f))
                }
            }

            // Muzzle flash during Armory Test Fire
            if (muzzleFlash > 0.05f) {
                val fx = barrelTipX + if (loadout.muzzleId == "suppressor") 46f else 18f
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(
                            Color(0xFFFFF7D6).copy(alpha = muzzleFlash),
                            Color(0xFFFF9800).copy(alpha = muzzleFlash * 0.6f),
                            Color.Transparent
                        ),
                        center = Offset(fx, -5f),
                        radius = 44f
                    ),
                    radius = 44f,
                    center = Offset(fx, -5f)
                )
            }
        }
    }
}

private fun lerpF(a: Float, b: Float, t: Float): Float = a + (b - a) * t
