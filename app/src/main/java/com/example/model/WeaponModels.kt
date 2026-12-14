package com.example.model

import androidx.compose.ui.graphics.Color

enum class WeaponCategory(val label: String) {
    ASSAULT_RIFLE("Assault Rifle"),
    SMG("Submachine Gun"),
    SHOTGUN("Combat Shotgun"),
    SIDEARM("Heavy Sidearm"),
    SNIPER("Precision Rifle")
}

enum class ReloadStyle {
    MAGAZINE,
    SHELL_BY_SHELL
}

data class WeaponSpec(
    val id: String,
    val name: String,
    val category: WeaponCategory,
    val description: String,
    val baseDamage: Int,
    val fireRateRpm: Int,
    val baseMagSize: Int,
    val reserveMax: Int,
    val baseReloadSec: Float,
    val reloadStyle: ReloadStyle,
    val baseSpreadDeg: Float,
    val baseRecoilPitch: Float,
    val baseRecoilKick: Float,
    val baseAdsZoom: Float,
    val baseMoveMult: Float,
    val pellets: Int = 1,
    val headshotMult: Float = 2.0f,
    val isAutomatic: Boolean = true,
    val lengthRatio: Float = 1.0f
)

enum class AttachmentSlot(val label: String) {
    OPTIC("Optic"),
    MUZZLE("Muzzle"),
    MAGAZINE("Magazine"),
    UNDERBARREL("Underbarrel"),
    SKIN("Camo Skin")
}

data class OpticAttachment(
    val id: String,
    val name: String,
    val subtitle: String,
    val adsZoomBonus: Float,
    val accuracyBonus: Float,
    val adsSpeedBonus: Float,
    val reticleType: ReticleType
)

enum class ReticleType {
    IRON,
    RED_DOT,
    HOLO_EOTECH,
    ACOG_CROSSHAIR
}

data class MuzzleAttachment(
    val id: String,
    val name: String,
    val subtitle: String,
    val damageMult: Float,
    val recoilReduction: Float,
    val suppressed: Boolean,
    val flashReduction: Float
)

data class MagazineAttachment(
    val id: String,
    val name: String,
    val subtitle: String,
    val magSizeMult: Float,
    val reloadTimeMult: Float,
    val damageMult: Float
)

data class UnderbarrelAttachment(
    val id: String,
    val name: String,
    val subtitle: String,
    val recoilReduction: Float,
    val hipSpreadMult: Float,
    val moveSpeedBonus: Float,
    val hasLaser: Boolean = false
)

enum class SkinPattern {
    SOLID_MATTE,
    TIGER_STRIPE,
    DIGITAL_CAMO,
    METALLIC_GOLD,
    NEON_CIRCUIT,
    ARCTIC_HEX
}

data class WeaponSkin(
    val id: String,
    val name: String,
    val subtitle: String,
    val primaryColor: Color,
    val secondaryColor: Color,
    val accentColor: Color,
    val pattern: SkinPattern
)

data class EffectiveWeaponStats(
    val damage: Int,
    val fireRateRpm: Int,
    val magSize: Int,
    val reserveMax: Int,
    val reloadSec: Float,
    val spreadDeg: Float,
    val recoilPitch: Float,
    val recoilKick: Float,
    val adsZoom: Float,
    val moveMult: Float,
    val suppressed: Boolean,
    val flashScale: Float,
    val hasLaser: Boolean,
    val reticleType: ReticleType
)

object WeaponCatalog {
    val weapons = listOf(
        WeaponSpec(
            id = "m4a1",
            name = "M4A1 Tactical",
            category = WeaponCategory.ASSAULT_RIFLE,
            description = "Balanced 5.56 carbine with crisp full-auto control and modular rails.",
            baseDamage = 34,
            fireRateRpm = 680,
            baseMagSize = 30,
            reserveMax = 180,
            baseReloadSec = 2.0f,
            reloadStyle = ReloadStyle.MAGAZINE,
            baseSpreadDeg = 2.2f,
            baseRecoilPitch = 0.022f,
            baseRecoilKick = 0.85f,
            baseAdsZoom = 1.25f,
            baseMoveMult = 0.96f,
            pellets = 1,
            headshotMult = 2.1f,
            isAutomatic = true,
            lengthRatio = 1.0f
        ),
        WeaponSpec(
            id = "mp5k",
            name = "MP5K Spec-Ops",
            category = WeaponCategory.SMG,
            description = "Ultra-fast CQB submachine gun built for agile street sweeps.",
            baseDamage = 24,
            fireRateRpm = 900,
            baseMagSize = 35,
            reserveMax = 245,
            baseReloadSec = 1.65f,
            reloadStyle = ReloadStyle.MAGAZINE,
            baseSpreadDeg = 2.8f,
            baseRecoilPitch = 0.015f,
            baseRecoilKick = 0.62f,
            baseAdsZoom = 1.18f,
            baseMoveMult = 1.08f,
            pellets = 1,
            headshotMult = 1.9f,
            isAutomatic = true,
            lengthRatio = 0.82f
        ),
        WeaponSpec(
            id = "spas12",
            name = "SPAS-12 Breacher",
            category = WeaponCategory.SHOTGUN,
            description = "12-gauge combat shotgun firing 8 devastating buckshot pellets per blast.",
            baseDamage = 19,
            fireRateRpm = 95,
            baseMagSize = 8,
            reserveMax = 48,
            baseReloadSec = 0.55f, // per shell!
            reloadStyle = ReloadStyle.SHELL_BY_SHELL,
            baseSpreadDeg = 7.5f,
            baseRecoilPitch = 0.065f,
            baseRecoilKick = 1.45f,
            baseAdsZoom = 1.12f,
            baseMoveMult = 0.92f,
            pellets = 8,
            headshotMult = 1.65f,
            isAutomatic = false,
            lengthRatio = 1.08f
        ),
        WeaponSpec(
            id = "viper50",
            name = "Desert Viper .50",
            category = WeaponCategory.SIDEARM,
            description = "Heavy-caliber semi-auto pistol with brutal armor-piercing stopping power.",
            baseDamage = 62,
            fireRateRpm = 240,
            baseMagSize = 9,
            reserveMax = 72,
            baseReloadSec = 1.5f,
            reloadStyle = ReloadStyle.MAGAZINE,
            baseSpreadDeg = 1.6f,
            baseRecoilPitch = 0.048f,
            baseRecoilKick = 1.15f,
            baseAdsZoom = 1.20f,
            baseMoveMult = 1.12f,
            pellets = 1,
            headshotMult = 2.5f,
            isAutomatic = false,
            lengthRatio = 0.65f
        ),
        WeaponSpec(
            id = "m24",
            name = "M24 Marksman",
            category = WeaponCategory.SNIPER,
            description = "Bolt-action 7.62 precision rifle built to drop Riot Brutes in one headshot.",
            baseDamage = 128,
            fireRateRpm = 58,
            baseMagSize = 5,
            reserveMax = 40,
            baseReloadSec = 2.4f,
            reloadStyle = ReloadStyle.MAGAZINE,
            baseSpreadDeg = 0.6f,
            baseRecoilPitch = 0.080f,
            baseRecoilKick = 1.60f,
            baseAdsZoom = 1.85f,
            baseMoveMult = 0.88f,
            pellets = 1,
            headshotMult = 2.8f,
            isAutomatic = false,
            lengthRatio = 1.22f
        )
    )

    val optics = listOf(
        OpticAttachment("iron_sights", "Iron Sights", "Zero bulk, instant snap aim", 0.0f, 0.0f, 0.05f, ReticleType.IRON),
        OpticAttachment("red_dot", "Reflex Red Dot", "+15% Accuracy, crisp 1.1x dot", 0.10f, 0.15f, 0.02f, ReticleType.RED_DOT),
        OpticAttachment("holo_eotech", "Holo EOTech", "+25% Accuracy, wide tactical ring", 0.18f, 0.25f, 0.0f, ReticleType.HOLO_EOTECH),
        OpticAttachment("acog_3x", "3x Tactical ACOG", "Long-range zoom +35% Accuracy", 0.45f, 0.35f, -0.04f, ReticleType.ACOG_CROSSHAIR)
    )

    val muzzles = listOf(
        MuzzleAttachment("std_flash", "Standard Flash Hider", "Balanced factory muzzle", 1.0f, 0.0f, false, 1.0f),
        MuzzleAttachment("suppressor", "Tactical Suppressor", "Silenced acoustics, -20% recoil, stealth flash", 0.96f, 0.20f, true, 0.25f),
        MuzzleAttachment("compensator", "Heavy Compensator", "+8% Damage, -32% vertical kick", 1.08f, 0.32f, false, 1.15f),
        MuzzleAttachment("breacher_brake", "Breacher Choke Brake", "+14% Impact Damage, louder report", 1.14f, 0.12f, false, 1.30f)
    )

    val magazines = listOf(
        MagazineAttachment("std_mag", "Standard Mag", "Factory balanced capacity", 1.0f, 1.0f, 1.0f),
        MagazineAttachment("ext_mag", "Extended Drum/Mag", "+50% Ammo capacity, +12% reload time", 1.50f, 1.12f, 1.0f),
        MagazineAttachment("fast_mag", "Dual Fast-Pull Mag", "-30% Reload time with speed loop", 1.0f, 0.70f, 1.0f),
        MagazineAttachment("ap_rounds", "AP Hollow-Point", "+18% Flesh & Armor Damage", 0.92f, 1.05f, 1.18f)
    )

    val underbarrels = listOf(
        UnderbarrelAttachment("none_rail", "Clean Rail", "Lightest front profile", 0.0f, 1.0f, 0.03f, false),
        UnderbarrelAttachment("angled_grip", "Angled Foregrip", "-24% Recoil, tighter burst control", 0.24f, 0.85f, 0.0f, false),
        UnderbarrelAttachment("laser_sight", "Tactical Laser Sight", "-38% Hip-fire spread + visible laser", 0.10f, 0.62f, 0.02f, true),
        UnderbarrelAttachment("bipod_stab", "Heavy Stabilizer", "-35% Recoil, -4% movement speed", 0.35f, 0.78f, -0.04f, false)
    )

    val skins = listOf(
        WeaponSkin(
            id = "factory_gunmetal",
            name = "Factory Gunmetal",
            subtitle = "Matte anodized steel",
            primaryColor = Color(0xFF2B313C),
            secondaryColor = Color(0xFF1A1E26),
            accentColor = Color(0xFF64748B),
            pattern = SkinPattern.SOLID_MATTE
        ),
        WeaponSkin(
            id = "crimson_outbreak",
            name = "Crimson Outbreak",
            subtitle = "Bio-hazard bloodline finish",
            primaryColor = Color(0xFF88131B),
            secondaryColor = Color(0xFF181920),
            accentColor = Color(0xFFFF3B30),
            pattern = SkinPattern.TIGER_STRIPE
        ),
        WeaponSkin(
            id = "urban_digital",
            name = "Urban Digital",
            subtitle = "City center tactical camo",
            primaryColor = Color(0xFF475569),
            secondaryColor = Color(0xFF1E293B),
            accentColor = Color(0xFF94A3B8),
            pattern = SkinPattern.DIGITAL_CAMO
        ),
        WeaponSkin(
            id = "hazard_gold",
            name = "Hazard Gold",
            subtitle = "24K brushed cartel plating",
            primaryColor = Color(0xFFB47B17),
            secondaryColor = Color(0xFF231F20),
            accentColor = Color(0xFFFFD166),
            pattern = SkinPattern.METALLIC_GOLD
        ),
        WeaponSkin(
            id = "neon_cyberwave",
            name = "Neon Cyberwave",
            subtitle = "Night-ops cyan tracer trim",
            primaryColor = Color(0xFF132A46),
            secondaryColor = Color(0xFF0A111C),
            accentColor = Color(0xFF38BDF8),
            pattern = SkinPattern.NEON_CIRCUIT
        ),
        WeaponSkin(
            id = "arctic_ops",
            name = "Arctic Spec-Ops",
            subtitle = "Frost titanium hex coat",
            primaryColor = Color(0xFFCBD5E1),
            secondaryColor = Color(0xFF334155),
            accentColor = Color(0xFF10B981),
            pattern = SkinPattern.ARCTIC_HEX
        )
    )

    fun getWeapon(id: String): WeaponSpec = weapons.firstOrNull { it.id == id } ?: weapons.first()
    fun getOptic(id: String): OpticAttachment = optics.firstOrNull { it.id == id } ?: optics.first()
    fun getMuzzle(id: String): MuzzleAttachment = muzzles.firstOrNull { it.id == id } ?: muzzles.first()
    fun getMagazine(id: String): MagazineAttachment = magazines.firstOrNull { it.id == id } ?: magazines.first()
    fun getUnderbarrel(id: String): UnderbarrelAttachment = underbarrels.firstOrNull { it.id == id } ?: underbarrels.first()
    fun getSkin(id: String): WeaponSkin = skins.firstOrNull { it.id == id } ?: skins.first()

    fun computeEffectiveStats(spec: WeaponSpec, loadout: WeaponLoadout): EffectiveWeaponStats {
        val optic = getOptic(loadout.opticId)
        val muzzle = getMuzzle(loadout.muzzleId)
        val mag = getMagazine(loadout.magazineId)
        val grip = getUnderbarrel(loadout.underbarrelId)

        val dmg = (spec.baseDamage * muzzle.damageMult * mag.damageMult).toInt().coerceAtLeast(5)
        val magSize = (spec.baseMagSize * mag.magSizeMult).toInt().coerceAtLeast(3)
        val reload = (spec.baseReloadSec * mag.reloadTimeMult).coerceAtLeast(0.35f)
        val spread = (spec.baseSpreadDeg * (1f - optic.accuracyBonus * 0.65f) * grip.hipSpreadMult).coerceAtLeast(0.25f)
        val recoilFactor = (1f - muzzle.recoilReduction - grip.recoilReduction).coerceIn(0.28f, 1.2f)
        val pitch = spec.baseRecoilPitch * recoilFactor
        val kick = spec.baseRecoilKick * recoilFactor
        val zoom = spec.baseAdsZoom + optic.adsZoomBonus
        val moveMult = (spec.baseMoveMult + optic.adsSpeedBonus + grip.moveSpeedBonus).coerceIn(0.75f, 1.25f)

        return EffectiveWeaponStats(
            damage = dmg,
            fireRateRpm = spec.fireRateRpm,
            magSize = magSize,
            reserveMax = spec.reserveMax,
            reloadSec = reload,
            spreadDeg = spread,
            recoilPitch = pitch,
            recoilKick = kick,
            adsZoom = zoom,
            moveMult = moveMult,
            suppressed = muzzle.suppressed,
            flashScale = muzzle.flashReduction,
            hasLaser = grip.hasLaser,
            reticleType = optic.reticleType
        )
    }
}
