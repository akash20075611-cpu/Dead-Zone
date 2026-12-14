package com.example.model

import androidx.annotation.Keep
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.ServerTimestamp

sealed interface UiState<out T> {
    data object Loading : UiState<Nothing>
    data class Success<T>(val data: T) : UiState<T>
    data class Error(val message: String) : UiState<Nothing>
}

enum class RankTier(val title: String, val minRp: Int, val badgeLabel: String) {
    RECRUIT("Recruit", 0, "I"),
    CORPORAL("Corporal", 400, "II"),
    SERGEANT("Sergeant", 1000, "III"),
    TACTICAL("Tactical Spec", 2000, "IV"),
    BIO_SLAYER("Bio-Slayer", 3500, "V"),
    APEX_PREDATOR("Apex Predator", 5500, "S+")
}

fun rankTierForPoints(rp: Long): RankTier =
    RankTier.entries.lastOrNull { rp >= it.minRp } ?: RankTier.RECRUIT

@Keep
@IgnoreExtraProperties
data class RankingProfile(
    @DocumentId val id: String = "",
    val userId: String = "",
    val callsign: String = "Operator",
    val rankPoints: Long = 0L,
    val kills: Long = 0L,
    val headshots: Long = 0L,
    val bestWave: Long = 0L,
    val matchesPlayed: Long = 0L,
    val wins: Long = 0L,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class WeaponLoadout(
    @DocumentId val id: String = "",
    val userId: String = "",
    val weaponId: String = "m4a1",
    val opticId: String = "red_dot",
    val muzzleId: String = "std_flash",
    val magazineId: String = "std_mag",
    val underbarrelId: String = "angled_grip",
    val skinId: String = "factory_gunmetal",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    fun toCreateMap(uid: String): Map<String, Any> = mapOf(
        "userId" to uid,
        "weaponId" to weaponId,
        "opticId" to opticId,
        "muzzleId" to muzzleId,
        "magazineId" to magazineId,
        "underbarrelId" to underbarrelId,
        "skinId" to skinId,
        "createdAt" to FieldValue.serverTimestamp(),
        "updatedAt" to FieldValue.serverTimestamp()
    )

    fun toUpdateMap(): Map<String, Any> = mapOf(
        "opticId" to opticId,
        "muzzleId" to muzzleId,
        "magazineId" to magazineId,
        "underbarrelId" to underbarrelId,
        "skinId" to skinId,
        "updatedAt" to FieldValue.serverTimestamp()
    )
}

enum class GameMode(val id: String, val label: String, val subtitle: String) {
    SURVIVAL("survival", "City Survival", "Endless city center zombie waves"),
    RAMPAGE("rampage", "Vehicle Rampage", "Armored SUV overdrive & fast hordes"),
    OUTBREAK("outbreak", "Boss Outbreak", "Heavy Riot Brutes & Spitter siege")
}

enum class Difficulty(val id: String, val label: String, val hpMult: Float, val rpMult: Float) {
    RECRUIT("recruit", "Recruit", 0.85f, 1.0f),
    VETERAN("veteran", "Veteran", 1.15f, 1.35f),
    NIGHTMARE("nightmare", "Nightmare", 1.55f, 1.85f)
}

@Keep
@IgnoreExtraProperties
data class Lobby(
    @DocumentId val id: String = "",
    val hostId: String = "",
    val hostCallsign: String = "",
    val name: String = "",
    val roomCode: String = "",
    val mode: String = "survival",
    val difficulty: String = "veteran",
    val maxPlayers: Long = 4L,
    val privateRoom: Boolean = false,
    val status: String = "waiting",
    val memberUids: List<String> = emptyList(),
    val wave: Long = 1L,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class LobbyMember(
    @DocumentId val id: String = "",
    val userId: String = "",
    val callsign: String = "Operator",
    val weaponId: String = "m4a1",
    val skinId: String = "factory_gunmetal",
    val ready: Boolean = false,
    val speaking: Boolean = false,
    val inVehicle: Boolean = false,
    val alive: Boolean = true,
    val posX: Double = 15.5,
    val posZ: Double = 15.5,
    val angle: Double = 0.0,
    val hp: Long = 100L,
    val kills: Long = 0L,
    val score: Long = 0L,
    val squadUids: List<String> = emptyList(),
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class VoicePacket(
    @DocumentId val id: String = "",
    val userId: String = "",
    val callsign: String = "",
    val seq: Long = 0L,
    val audioBase64: String = "",
    val squadUids: List<String> = emptyList(),
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class LobbyMessage(
    @DocumentId val id: String = "",
    val userId: String = "",
    val callsign: String = "",
    val text: String = "",
    val squadUids: List<String> = emptyList(),
    @ServerTimestamp val createdAt: Timestamp? = null
)
