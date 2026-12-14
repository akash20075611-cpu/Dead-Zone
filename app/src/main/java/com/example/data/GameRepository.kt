package com.example.data

import android.content.Context
import com.example.R
import com.example.model.Lobby
import com.example.model.LobbyMember
import com.example.model.LobbyMessage
import com.example.model.RankingProfile
import com.example.model.VoicePacket
import com.example.model.WeaponLoadout
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.Query
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await
import java.util.UUID

class GameRepository(
    private val db: FirebaseFirestore,
    private val auth: FirebaseAuth = Firebase.auth
) {
    constructor(context: Context) : this(
        FirebaseFirestore.getInstance(
            context.applicationContext.getString(R.string.firestore_database_id)
        )
    )

    private fun requireUserId(): String =
        auth.currentUser?.uid
            ?: throw IllegalStateException("User must be signed in with Google before accessing Firestore.")

    private fun Throwable.unwrapFirestoreException(): FirebaseFirestoreException? =
        generateSequence(this) { it.cause }
            .filterIsInstance<FirebaseFirestoreException>()
            .firstOrNull()

    // --- RANKINGS ---

    fun observeLeaderboard(): Flow<List<RankingProfile>> = flow {
        val uid = requireUserId()
        val path = "rankings"
        emitAll(
            db.collection(path)
                .whereGreaterThanOrEqualTo("rankPoints", 0)
                .orderBy("rankPoints", Query.Direction.DESCENDING)
                .limit(50)
                .snapshots()
                .map { snap ->
                    snap.toObjects(
                        RankingProfile::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    )
                }
                .catch { error ->
                    val fsErr = error.unwrapFirestoreException()
                    if (fsErr == null && error is CancellationException) throw error
                    val ex = fsErr ?: (error as? Exception)
                    if (ex != null && auth.currentUser?.uid == uid) {
                        handleFirestoreError(ex, OperationType.LIST, path)
                    }
                    throw error
                }
        )
    }

    fun observeMyRanking(userId: String): Flow<RankingProfile?> = flow {
        val uid = requireUserId()
        check(uid == userId) { "Signed-in user mismatch" }
        val path = "rankings/$uid"
        emitAll(
            db.collection("rankings").document(uid)
                .snapshots()
                .map { snap ->
                    if (snap.exists()) {
                        snap.toObject(
                            RankingProfile::class.java,
                            DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                        )
                    } else null
                }
                .catch { error ->
                    val fsErr = error.unwrapFirestoreException()
                    if (fsErr == null && error is CancellationException) throw error
                    val ex = fsErr ?: (error as? Exception)
                    if (ex != null && auth.currentUser?.uid == uid) {
                        handleFirestoreError(ex, OperationType.GET, path)
                    }
                    throw error
                }
        )
    }

    suspend fun ensurePlayerProfile(defaultCallsign: String): Result<RankingProfile> {
        var docPath = "rankings/unknown"
        return try {
            val uid = requireUserId()
            docPath = "rankings/$uid"
            val docRef = db.collection("rankings").document(uid)
            val existing = docRef.get().await()
            if (existing.exists()) {
                val parsed = existing.toObject(
                    RankingProfile::class.java,
                    DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                )
                if (parsed != null) return Result.success(parsed)
            }
            val cleanCallsign = defaultCallsign.trim().take(24).let {
                if (it.length < 2) "Operator_${uid.take(4)}" else it
            }
            val payload = mapOf(
                "userId" to uid,
                "callsign" to cleanCallsign,
                "rankPoints" to 100L,
                "kills" to 0L,
                "headshots" to 0L,
                "bestWave" to 0L,
                "matchesPlayed" to 0L,
                "wins" to 0L,
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            docRef.set(payload).await()
            val created = docRef.get().await().toObject(
                RankingProfile::class.java,
                DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
            ) ?: RankingProfile(id = uid, userId = uid, callsign = cleanCallsign, rankPoints = 100L)
            Result.success(created)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun updateCallsign(newCallsign: String): Result<Unit> {
        var docPath = "rankings/unknown"
        return try {
            val uid = requireUserId()
            val sanitized = newCallsign.trim()
            require(sanitized.length in 2..24) { "Callsign must be 2 to 24 characters." }
            docPath = "rankings/$uid"
            db.collection("rankings").document(uid)
                .update(
                    mapOf(
                        "callsign" to sanitized,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
                .await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun recordMatchStats(
        killsDelta: Long,
        headshotsDelta: Long,
        waveReached: Long,
        wonMatch: Boolean,
        rpDelta: Long
    ): Result<Unit> {
        var docPath = "rankings/unknown"
        return try {
            val uid = requireUserId()
            docPath = "rankings/$uid"
            val docRef = db.collection("rankings").document(uid)
            val snap = docRef.get().await()
            if (!snap.exists()) {
                ensurePlayerProfile(auth.currentUser?.displayName ?: "Operator")
            }
            val current = docRef.get().await()
            val curRp = (current.getLong("rankPoints") ?: 0L)
            val curKills = (current.getLong("kills") ?: 0L)
            val curHeadshots = (current.getLong("headshots") ?: 0L)
            val curBestWave = (current.getLong("bestWave") ?: 0L)
            val curMatches = (current.getLong("matchesPlayed") ?: 0L)
            val curWins = (current.getLong("wins") ?: 0L)

            docRef.update(
                mapOf(
                    "rankPoints" to (curRp + rpDelta).coerceIn(0L, 1_000_000L),
                    "kills" to (curKills + killsDelta.coerceAtLeast(0L)),
                    "headshots" to (curHeadshots + headshotsDelta.coerceAtLeast(0L)),
                    "bestWave" to maxOf(curBestWave, waveReached),
                    "matchesPlayed" to (curMatches + 1L),
                    "wins" to (curWins + if (wonMatch) 1L else 0L),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, docPath)
            Result.failure(e)
        }
    }

    // --- WEAPON LOADOUTS ---

    fun observeLoadouts(userId: String): Flow<List<WeaponLoadout>> = flow {
        val uid = requireUserId()
        check(uid == userId) { "Signed-in user mismatch" }
        val path = "users/$uid/loadouts"
        emitAll(
            db.collection("users").document(uid).collection("loadouts")
                .snapshots()
                .map { snap ->
                    snap.toObjects(
                        WeaponLoadout::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    )
                }
                .catch { error ->
                    val fsErr = error.unwrapFirestoreException()
                    if (fsErr == null && error is CancellationException) throw error
                    val ex = fsErr ?: (error as? Exception)
                    if (ex != null && auth.currentUser?.uid == uid) {
                        handleFirestoreError(ex, OperationType.LIST, path)
                    }
                    throw error
                }
        )
    }

    suspend fun saveLoadout(loadout: WeaponLoadout): Result<Unit> {
        var docPath = "users/unknown/loadouts/${loadout.weaponId}"
        return try {
            val uid = requireUserId()
            require(loadout.weaponId.length in 2..32) { "Invalid weaponId" }
            docPath = "users/$uid/loadouts/${loadout.weaponId}"
            val docRef = db.collection("users").document(uid)
                .collection("loadouts").document(loadout.weaponId)
            val snap = docRef.get().await()
            if (snap.exists()) {
                docRef.update(loadout.toUpdateMap()).await()
            } else {
                docRef.set(loadout.toCreateMap(uid)).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, docPath)
            Result.failure(e)
        }
    }

    // --- CUSTOM MULTIPLAYER LOBBIES ---

    fun observePublicLobbies(): Flow<List<Lobby>> = flow {
        val uid = requireUserId()
        val path = "lobbies"
        emitAll(
            db.collection(path)
                .whereEqualTo("privateRoom", false)
                .snapshots()
                .map { snap ->
                    snap.toObjects(
                        Lobby::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    ).filter { it.status != "finished" }
                        .sortedByDescending { it.createdAt?.seconds ?: 0L }
                }
                .catch { error ->
                    val fsErr = error.unwrapFirestoreException()
                    if (fsErr == null && error is CancellationException) throw error
                    val ex = fsErr ?: (error as? Exception)
                    if (ex != null && auth.currentUser?.uid == uid) {
                        handleFirestoreError(ex, OperationType.LIST, path)
                    }
                    throw error
                }
        )
    }

    fun observeLobby(lobbyId: String): Flow<Lobby?> = flow {
        val uid = requireUserId()
        val path = "lobbies/$lobbyId"
        emitAll(
            db.collection("lobbies").document(lobbyId)
                .snapshots()
                .map { snap ->
                    if (snap.exists()) {
                        snap.toObject(
                            Lobby::class.java,
                            DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                        )
                    } else null
                }
                .catch { error ->
                    val fsErr = error.unwrapFirestoreException()
                    if (fsErr == null && error is CancellationException) throw error
                    val ex = fsErr ?: (error as? Exception)
                    if (ex != null && auth.currentUser?.uid == uid) {
                        handleFirestoreError(ex, OperationType.GET, path)
                    }
                    throw error
                }
        )
    }

    suspend fun createLobby(
        name: String,
        hostCallsign: String,
        mode: String,
        difficulty: String,
        maxPlayers: Int,
        privateRoom: Boolean,
        equippedWeaponId: String,
        equippedSkinId: String
    ): Result<String> {
        var docPath = "lobbies"
        return try {
            val uid = requireUserId()
            val cleanName = name.trim().take(40).let { if (it.length < 2) "City Center Squad" else it }
            val cleanCallsign = hostCallsign.trim().take(24).let { if (it.length < 2) "Host" else it }
            val roomCode = "DZ" + (1000..9999).random().toString()
            docPath = "lobbies/$roomCode"
            val lobbyRef = db.collection("lobbies").document(roomCode)
            val payload = mapOf(
                "hostId" to uid,
                "hostCallsign" to cleanCallsign,
                "name" to cleanName,
                "roomCode" to roomCode,
                "mode" to mode,
                "difficulty" to difficulty,
                "maxPlayers" to maxPlayers.coerceIn(2, 4).toLong(),
                "privateRoom" to privateRoom,
                "status" to "waiting",
                "memberUids" to listOf(uid),
                "wave" to 1L,
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            lobbyRef.set(payload).await()

            val memberRef = lobbyRef.collection("members").document(uid)
            val memberPayload = mapOf(
                "userId" to uid,
                "callsign" to cleanCallsign,
                "weaponId" to equippedWeaponId,
                "skinId" to equippedSkinId,
                "ready" to true,
                "speaking" to false,
                "inVehicle" to false,
                "alive" to true,
                "posX" to 15.5,
                "posZ" to 15.5,
                "angle" to 0.0,
                "hp" to 100L,
                "kills" to 0L,
                "score" to 0L,
                "squadUids" to listOf(uid),
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            memberRef.set(memberPayload).await()
            Result.success(roomCode)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun joinLobby(
        roomCodeInput: String,
        callsign: String,
        weaponId: String,
        skinId: String
    ): Result<String> {
        val code = roomCodeInput.trim().uppercase()
        var docPath = "lobbies/$code"
        return try {
            val uid = requireUserId()
            require(code.matches(Regex("^[A-Z0-9_\\-]{4,12}$"))) { "Enter a valid room code (e.g. DZ4829)." }
            val lobbyRef = db.collection("lobbies").document(code)
            val snap = lobbyRef.get().await()
            if (!snap.exists()) {
                return Result.failure(IllegalArgumentException("Lobby '$code' not found."))
            }
            val lobby = snap.toObject(
                Lobby::class.java,
                DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
            ) ?: return Result.failure(IllegalStateException("Invalid lobby data."))

            if (lobby.status == "finished") {
                return Result.failure(IllegalStateException("This match has already ended."))
            }
            val updatedUids = if (uid in lobby.memberUids) {
                lobby.memberUids
            } else {
                if (lobby.status != "waiting") {
                    return Result.failure(IllegalStateException("Match already in progress."))
                }
                if (lobby.memberUids.size >= lobby.maxPlayers) {
                    return Result.failure(IllegalStateException("Lobby is full (${lobby.maxPlayers}/${lobby.maxPlayers})."))
                }
                val nextUids = lobby.memberUids + uid
                lobbyRef.update(
                    mapOf(
                        "memberUids" to nextUids,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
                nextUids
            }

            val memberRef = lobbyRef.collection("members").document(uid)
            val existingMember = memberRef.get().await()
            val cleanCallsign = callsign.trim().take(24).let { if (it.length < 2) "Operator" else it }
            if (existingMember.exists()) {
                memberRef.update(
                    mapOf(
                        "callsign" to cleanCallsign,
                        "weaponId" to weaponId,
                        "skinId" to skinId,
                        "squadUids" to updatedUids,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            } else {
                memberRef.set(
                    mapOf(
                        "userId" to uid,
                        "callsign" to cleanCallsign,
                        "weaponId" to weaponId,
                        "skinId" to skinId,
                        "ready" to false,
                        "speaking" to false,
                        "inVehicle" to false,
                        "alive" to true,
                        "posX" to 16.5,
                        "posZ" to 16.5,
                        "angle" to 0.0,
                        "hp" to 100L,
                        "kills" to 0L,
                        "score" to 0L,
                        "squadUids" to updatedUids,
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            }
            Result.success(code)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun leaveLobby(lobbyId: String): Result<Unit> {
        val docPath = "lobbies/$lobbyId"
        return try {
            val uid = requireUserId()
            val lobbyRef = db.collection("lobbies").document(lobbyId)
            val snap = lobbyRef.get().await()
            if (snap.exists()) {
                val lobby = snap.toObject(Lobby::class.java)
                if (lobby != null && uid in lobby.memberUids && lobby.status != "finished") {
                    val remaining = lobby.memberUids.filter { it != uid }
                    lobbyRef.update(
                        mapOf(
                            "memberUids" to remaining,
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                    ).await()
                }
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun updateLobbyStatus(lobbyId: String, status: String, wave: Long): Result<Unit> {
        val docPath = "lobbies/$lobbyId"
        return try {
            requireUserId()
            db.collection("lobbies").document(lobbyId)
                .update(
                    mapOf(
                        "status" to status,
                        "wave" to wave.coerceIn(1L, 999L),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
                .await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, docPath)
            Result.failure(e)
        }
    }

    // --- SQUAD MEMBERS, VOICE & CHAT ---

    fun observeLobbyMembers(lobbyId: String): Flow<List<LobbyMember>> = flow {
        val uid = requireUserId()
        val path = "lobbies/$lobbyId/members"
        emitAll(
            db.collection("lobbies").document(lobbyId).collection("members")
                .whereArrayContains("squadUids", uid)
                .snapshots()
                .map { snap ->
                    snap.toObjects(
                        LobbyMember::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    )
                }
                .catch { error ->
                    val fsErr = error.unwrapFirestoreException()
                    if (fsErr == null && error is CancellationException) throw error
                    val ex = fsErr ?: (error as? Exception)
                    if (ex != null && auth.currentUser?.uid == uid) {
                        handleFirestoreError(ex, OperationType.LIST, path)
                    }
                    throw error
                }
        )
    }

    suspend fun updateMyMemberState(
        lobbyId: String,
        callsign: String,
        weaponId: String,
        skinId: String,
        ready: Boolean,
        speaking: Boolean,
        inVehicle: Boolean,
        alive: Boolean,
        posX: Double,
        posZ: Double,
        angle: Double,
        hp: Long,
        kills: Long,
        score: Long,
        squadUids: List<String>
    ): Result<Unit> {
        var docPath = "lobbies/$lobbyId/members/unknown"
        return try {
            val uid = requireUserId()
            docPath = "lobbies/$lobbyId/members/$uid"
            val effectiveSquad = if (uid in squadUids) squadUids.take(4) else (squadUids + uid).take(4)
            val cleanCallsign = callsign.trim().take(24).let { if (it.length < 2) "Operator" else it }
            val docRef = db.collection("lobbies").document(lobbyId).collection("members").document(uid)
            val snap = docRef.get().await()
            if (snap.exists()) {
                docRef.update(
                    mapOf(
                        "callsign" to cleanCallsign,
                        "weaponId" to weaponId,
                        "skinId" to skinId,
                        "ready" to ready,
                        "speaking" to speaking,
                        "inVehicle" to inVehicle,
                        "alive" to alive,
                        "posX" to posX,
                        "posZ" to posZ,
                        "angle" to angle,
                        "hp" to hp.coerceIn(0L, 200L),
                        "kills" to kills.coerceAtLeast(0L),
                        "score" to score.coerceAtLeast(0L),
                        "squadUids" to effectiveSquad,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            } else {
                docRef.set(
                    mapOf(
                        "userId" to uid,
                        "callsign" to cleanCallsign,
                        "weaponId" to weaponId,
                        "skinId" to skinId,
                        "ready" to ready,
                        "speaking" to speaking,
                        "inVehicle" to inVehicle,
                        "alive" to alive,
                        "posX" to posX,
                        "posZ" to posZ,
                        "angle" to angle,
                        "hp" to hp.coerceIn(0L, 200L),
                        "kills" to kills.coerceAtLeast(0L),
                        "score" to score.coerceAtLeast(0L),
                        "squadUids" to effectiveSquad,
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, docPath)
            Result.failure(e)
        }
    }

    fun observeVoicePackets(lobbyId: String): Flow<List<VoicePacket>> = flow {
        val uid = requireUserId()
        val path = "lobbies/$lobbyId/voice"
        emitAll(
            db.collection("lobbies").document(lobbyId).collection("voice")
                .whereArrayContains("squadUids", uid)
                .snapshots()
                .map { snap ->
                    snap.toObjects(
                        VoicePacket::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    )
                }
                .catch { error ->
                    val fsErr = error.unwrapFirestoreException()
                    if (fsErr == null && error is CancellationException) throw error
                    val ex = fsErr ?: (error as? Exception)
                    if (ex != null && auth.currentUser?.uid == uid) {
                        handleFirestoreError(ex, OperationType.LIST, path)
                    }
                    throw error
                }
        )
    }

    suspend fun sendVoicePacket(
        lobbyId: String,
        callsign: String,
        seq: Long,
        audioBase64: String,
        squadUids: List<String>
    ): Result<Unit> {
        var docPath = "lobbies/$lobbyId/voice/unknown"
        return try {
            val uid = requireUserId()
            docPath = "lobbies/$lobbyId/voice/$uid"
            val effectiveSquad = if (uid in squadUids) squadUids.take(4) else (squadUids + uid).take(4)
            val cleanCallsign = callsign.trim().take(24).let { if (it.length < 2) "Operator" else it }
            val docRef = db.collection("lobbies").document(lobbyId).collection("voice").document(uid)
            val snap = docRef.get().await()
            if (snap.exists()) {
                docRef.update(
                    mapOf(
                        "callsign" to cleanCallsign,
                        "seq" to seq,
                        "audioBase64" to audioBase64.take(32768),
                        "squadUids" to effectiveSquad,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            } else {
                docRef.set(
                    mapOf(
                        "userId" to uid,
                        "callsign" to cleanCallsign,
                        "seq" to seq,
                        "audioBase64" to audioBase64.take(32768),
                        "squadUids" to effectiveSquad,
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, docPath)
            Result.failure(e)
        }
    }

    fun observeMessages(lobbyId: String): Flow<List<LobbyMessage>> = flow {
        val uid = requireUserId()
        val path = "lobbies/$lobbyId/messages"
        emitAll(
            db.collection("lobbies").document(lobbyId).collection("messages")
                .whereArrayContains("squadUids", uid)
                .snapshots()
                .map { snap ->
                    snap.toObjects(
                        LobbyMessage::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    ).sortedBy { it.createdAt?.seconds ?: Long.MAX_VALUE }
                }
                .catch { error ->
                    val fsErr = error.unwrapFirestoreException()
                    if (fsErr == null && error is CancellationException) throw error
                    val ex = fsErr ?: (error as? Exception)
                    if (ex != null && auth.currentUser?.uid == uid) {
                        handleFirestoreError(ex, OperationType.LIST, path)
                    }
                    throw error
                }
        )
    }

    suspend fun sendMessage(
        lobbyId: String,
        callsign: String,
        text: String,
        squadUids: List<String>
    ): Result<Unit> {
        val msgId = "msg_" + UUID.randomUUID().toString().replace("-", "").take(12)
        val docPath = "lobbies/$lobbyId/messages/$msgId"
        return try {
            val uid = requireUserId()
            val cleanText = text.trim()
            require(cleanText.isNotEmpty() && cleanText.length <= 200) { "Message must be 1-200 chars" }
            val effectiveSquad = if (uid in squadUids) squadUids.take(4) else (squadUids + uid).take(4)
            val cleanCallsign = callsign.trim().take(24).let { if (it.length < 2) "Operator" else it }
            db.collection("lobbies").document(lobbyId).collection("messages").document(msgId)
                .set(
                    mapOf(
                        "userId" to uid,
                        "callsign" to cleanCallsign,
                        "text" to cleanText,
                        "squadUids" to effectiveSquad,
                        "createdAt" to FieldValue.serverTimestamp()
                    )
                )
                .await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, docPath)
            Result.failure(e)
        }
    }
}
