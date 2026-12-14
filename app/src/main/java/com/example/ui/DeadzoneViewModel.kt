package com.example.ui

import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.GameRepository
import com.example.model.Lobby
import com.example.model.LobbyMember
import com.example.model.LobbyMessage
import com.example.model.RankingProfile
import com.example.model.UiState
import com.example.model.VoicePacket
import com.example.model.WeaponCatalog
import com.example.model.WeaponLoadout
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

@OptIn(ExperimentalCoroutinesApi::class)
class DeadzoneViewModel(
    private val repository: GameRepository,
    val currentUserId: String,
    defaultDisplayName: String
) : ViewModel() {

    private val _selectedPrimaryId = MutableStateFlow("m4a1")
    val selectedPrimaryId: StateFlow<String> = _selectedPrimaryId.asStateFlow()

    private val _selectedSecondaryId = MutableStateFlow("spas12")
    val selectedSecondaryId: StateFlow<String> = _selectedSecondaryId.asStateFlow()

    private val _activeLobbyId = MutableStateFlow<String?>(null)
    val activeLobbyId: StateFlow<String?> = _activeLobbyId.asStateFlow()

    private val _actionMessage = MutableStateFlow<String?>(null)
    val actionMessage: StateFlow<String?> = _actionMessage.asStateFlow()

    private val _isSavingLoadout = MutableStateFlow(false)
    val isSavingLoadout: StateFlow<Boolean> = _isSavingLoadout.asStateFlow()

    val myRanking: StateFlow<UiState<RankingProfile?>> =
        repository.observeMyRanking(currentUserId)
            .toUiState("Failed to load rank profile")
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), UiState.Loading)

    val leaderboard: StateFlow<UiState<List<RankingProfile>>> =
        repository.observeLeaderboard()
            .toUiState("Failed to load rankings")
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), UiState.Loading)

    val loadoutsMap: StateFlow<Map<String, WeaponLoadout>> =
        repository.observeLoadouts(currentUserId)
            .map { saved ->
                val map = saved.associateBy { it.weaponId }
                WeaponCatalog.weapons.associate { spec ->
                    spec.id to (map[spec.id] ?: WeaponLoadout(userId = currentUserId, weaponId = spec.id))
                }
            }
            .catch { error ->
                val fsErr = unwrapFirestoreError(error)
                if (fsErr == null && error is CancellationException) throw error
                Log.w(TAG, "Error observing loadouts", fsErr ?: error)
                emit(WeaponCatalog.weapons.associate { it.id to WeaponLoadout(userId = currentUserId, weaponId = it.id) })
            }
            .stateIn(
                viewModelScope,
                SharingStarted.WhileSubscribed(5000L),
                WeaponCatalog.weapons.associate { it.id to WeaponLoadout(userId = currentUserId, weaponId = it.id) }
            )

    val publicLobbies: StateFlow<UiState<List<Lobby>>> =
        repository.observePublicLobbies()
            .toUiState("Failed to load lobbies")
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), UiState.Loading)

    val activeLobby: StateFlow<Lobby?> =
        _activeLobbyId.flatMapLatest { id ->
            if (id == null) flowOf(null)
            else repository.observeLobby(id).catch { err ->
                val fsErr = unwrapFirestoreError(err)
                if (fsErr == null && err is CancellationException) throw err
                Log.w(TAG, "Error observing lobby $id", fsErr ?: err)
                emit(null)
            }
        }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), null)

    val lobbyMembers: StateFlow<List<LobbyMember>> =
        _activeLobbyId.flatMapLatest { id ->
            if (id == null) flowOf(emptyList())
            else repository.observeLobbyMembers(id).catch { err ->
                val fsErr = unwrapFirestoreError(err)
                if (fsErr == null && err is CancellationException) throw err
                Log.w(TAG, "Error observing members $id", fsErr ?: err)
                emit(emptyList())
            }
        }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())

    val lobbyMessages: StateFlow<List<LobbyMessage>> =
        _activeLobbyId.flatMapLatest { id ->
            if (id == null) flowOf(emptyList())
            else repository.observeMessages(id).catch { err ->
                val fsErr = unwrapFirestoreError(err)
                if (fsErr == null && err is CancellationException) throw err
                Log.w(TAG, "Error observing messages $id", fsErr ?: err)
                emit(emptyList())
            }
        }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())

    val voicePackets: StateFlow<List<VoicePacket>> =
        _activeLobbyId.flatMapLatest { id ->
            if (id == null) flowOf(emptyList())
            else repository.observeVoicePackets(id).catch { err ->
                val fsErr = unwrapFirestoreError(err)
                if (fsErr == null && err is CancellationException) throw err
                Log.w(TAG, "Error observing voice $id", fsErr ?: err)
                emit(emptyList())
            }
        }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())

    init {
        viewModelScope.launch {
            repository.ensurePlayerProfile(defaultDisplayName)
        }
    }

    fun clearMessage() {
        _actionMessage.value = null
    }

    fun selectPrimaryWeapon(weaponId: String) {
        _selectedPrimaryId.value = weaponId
        if (_selectedSecondaryId.value == weaponId) {
            _selectedSecondaryId.value = if (weaponId == "viper50") "spas12" else "viper50"
        }
        syncLobbyWeaponIfJoined()
    }

    fun selectSecondaryWeapon(weaponId: String) {
        if (weaponId != _selectedPrimaryId.value) {
            _selectedSecondaryId.value = weaponId
        }
    }

    fun saveWeaponLoadout(loadout: WeaponLoadout) {
        viewModelScope.launch {
            _isSavingLoadout.value = true
            val result = repository.saveLoadout(loadout)
            _isSavingLoadout.value = false
            result.onSuccess {
                _actionMessage.value = "${WeaponCatalog.getWeapon(loadout.weaponId).name} configuration saved"
                syncLobbyWeaponIfJoined()
            }.onFailure { err ->
                _actionMessage.value = err.localizedMessage ?: "Failed to save loadout"
            }
        }
    }

    fun updateCallsign(newCallsign: String) {
        viewModelScope.launch {
            repository.updateCallsign(newCallsign)
                .onSuccess { _actionMessage.value = "Callsign updated" }
                .onFailure { _actionMessage.value = it.localizedMessage ?: "Failed to update callsign" }
        }
    }

    fun createLobby(
        name: String,
        mode: String,
        difficulty: String,
        maxPlayers: Int,
        privateRoom: Boolean
    ) {
        val callsign = currentCallsign()
        val weaponId = _selectedPrimaryId.value
        val skinId = loadoutsMap.value[weaponId]?.skinId ?: "factory_gunmetal"
        viewModelScope.launch {
            repository.createLobby(
                name = name,
                hostCallsign = callsign,
                mode = mode,
                difficulty = difficulty,
                maxPlayers = maxPlayers,
                privateRoom = privateRoom,
                equippedWeaponId = weaponId,
                equippedSkinId = skinId
            ).onSuccess { code ->
                _activeLobbyId.value = code
                _actionMessage.value = "Lobby $code created"
            }.onFailure { err ->
                _actionMessage.value = err.localizedMessage ?: "Failed to create lobby"
            }
        }
    }

    fun joinLobby(roomCode: String) {
        val callsign = currentCallsign()
        val weaponId = _selectedPrimaryId.value
        val skinId = loadoutsMap.value[weaponId]?.skinId ?: "factory_gunmetal"
        viewModelScope.launch {
            repository.joinLobby(roomCode, callsign, weaponId, skinId)
                .onSuccess { code ->
                    _activeLobbyId.value = code
                    _actionMessage.value = "Joined squad $code"
                }
                .onFailure { err ->
                    _actionMessage.value = err.localizedMessage ?: "Unable to join lobby"
                }
        }
    }

    fun leaveLobby() {
        val id = _activeLobbyId.value ?: return
        _activeLobbyId.value = null
        viewModelScope.launch {
            repository.leaveLobby(id)
        }
    }

    fun toggleLobbyReady() {
        val lobby = activeLobby.value ?: return
        val me = lobbyMembers.value.firstOrNull { it.userId == currentUserId }
        val weaponId = _selectedPrimaryId.value
        val skinId = loadoutsMap.value[weaponId]?.skinId ?: "factory_gunmetal"
        viewModelScope.launch {
            repository.updateMyMemberState(
                lobbyId = lobby.roomCode,
                callsign = currentCallsign(),
                weaponId = weaponId,
                skinId = skinId,
                ready = !(me?.ready ?: false),
                speaking = me?.speaking ?: false,
                inVehicle = false,
                alive = true,
                posX = 15.5,
                posZ = 15.5,
                angle = 0.0,
                hp = 100L,
                kills = 0L,
                score = 0L,
                squadUids = lobby.memberUids
            )
        }
    }

    fun syncLobbyMemberInMatch(
        speaking: Boolean,
        inVehicle: Boolean,
        alive: Boolean,
        posX: Double,
        posZ: Double,
        angle: Double,
        hp: Long,
        kills: Long,
        score: Long
    ) {
        val lobby = activeLobby.value ?: return
        val weaponId = _selectedPrimaryId.value
        val skinId = loadoutsMap.value[weaponId]?.skinId ?: "factory_gunmetal"
        viewModelScope.launch {
            repository.updateMyMemberState(
                lobbyId = lobby.roomCode,
                callsign = currentCallsign(),
                weaponId = weaponId,
                skinId = skinId,
                ready = true,
                speaking = speaking,
                inVehicle = inVehicle,
                alive = alive,
                posX = posX,
                posZ = posZ,
                angle = angle,
                hp = hp,
                kills = kills,
                score = score,
                squadUids = lobby.memberUids
            )
        }
    }

    private fun syncLobbyWeaponIfJoined() {
        val lobby = activeLobby.value ?: return
        val me = lobbyMembers.value.firstOrNull { it.userId == currentUserId } ?: return
        val weaponId = _selectedPrimaryId.value
        val skinId = loadoutsMap.value[weaponId]?.skinId ?: "factory_gunmetal"
        viewModelScope.launch {
            repository.updateMyMemberState(
                lobbyId = lobby.roomCode,
                callsign = currentCallsign(),
                weaponId = weaponId,
                skinId = skinId,
                ready = me.ready,
                speaking = me.speaking,
                inVehicle = me.inVehicle,
                alive = me.alive,
                posX = me.posX,
                posZ = me.posZ,
                angle = me.angle,
                hp = me.hp,
                kills = me.kills,
                score = me.score,
                squadUids = lobby.memberUids
            )
        }
    }

    fun syncSquadUidsOnMyMember(lobby: Lobby) {
        val me = lobbyMembers.value.firstOrNull { it.userId == currentUserId } ?: return
        if (me.squadUids.toSet() == lobby.memberUids.toSet()) return
        viewModelScope.launch {
            repository.updateMyMemberState(
                lobbyId = lobby.roomCode,
                callsign = currentCallsign(),
                weaponId = me.weaponId,
                skinId = me.skinId,
                ready = me.ready,
                speaking = me.speaking,
                inVehicle = me.inVehicle,
                alive = me.alive,
                posX = me.posX,
                posZ = me.posZ,
                angle = me.angle,
                hp = me.hp,
                kills = me.kills,
                score = me.score,
                squadUids = lobby.memberUids
            )
        }
    }

    fun startLobbyMatch() {
        val lobby = activeLobby.value ?: return
        if (lobby.hostId != currentUserId) return
        viewModelScope.launch {
            repository.updateLobbyStatus(lobby.roomCode, "playing", 1L)
                .onFailure { _actionMessage.value = it.localizedMessage ?: "Could not launch match" }
        }
    }

    fun sendLobbyMessage(text: String) {
        val lobby = activeLobby.value ?: return
        viewModelScope.launch {
            repository.sendMessage(lobby.roomCode, currentCallsign(), text, lobby.memberUids)
                .onFailure { _actionMessage.value = it.localizedMessage ?: "Failed to send message" }
        }
    }

    suspend fun uploadVoicePacket(seq: Long, base64: String) {
        val lobby = activeLobby.value ?: return
        repository.sendVoicePacket(lobby.roomCode, currentCallsign(), seq, base64, lobby.memberUids)
    }

    fun finishMatchAndRecordStats(kills: Int, headshots: Int, wave: Int, won: Boolean, rpEarned: Int) {
        val lobby = activeLobby.value
        viewModelScope.launch {
            repository.recordMatchStats(
                killsDelta = kills.toLong(),
                headshotsDelta = headshots.toLong(),
                waveReached = wave.toLong(),
                wonMatch = won,
                rpDelta = rpEarned.toLong()
            ).onSuccess {
                _actionMessage.value = "+$rpEarned RP uploaded to Global Rankings"
            }
            if (lobby != null && lobby.hostId == currentUserId && lobby.status != "finished") {
                repository.updateLobbyStatus(lobby.roomCode, "finished", wave.toLong())
            }
        }
    }

    fun currentCallsign(): String {
        val state = myRanking.value
        return if (state is UiState.Success && state.data != null) {
            state.data.callsign
        } else {
            "Operator"
        }
    }

    private fun <T> Flow<T>.toUiState(fallbackMsg: String): Flow<UiState<T>> =
        this.map<T, UiState<T>> { UiState.Success(it) }
            .catch { error ->
                val fsErr = unwrapFirestoreError(error)
                if (fsErr == null && error is CancellationException) throw error
                val root = fsErr ?: error
                Log.w(TAG, fallbackMsg, root)
                emit(UiState.Error(root.message ?: fallbackMsg))
            }

    private fun unwrapFirestoreError(error: Throwable): FirebaseFirestoreException? =
        generateSequence(error) { it.cause }
            .filterIsInstance<FirebaseFirestoreException>()
            .firstOrNull()

    private companion object {
        const val TAG = "DeadzoneVM"
    }
}
