package com.example.viewmodel

import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.auth.PendingPhoneAuthStore
import com.example.data.model.ChatMessage
import com.example.data.model.ChatRoom
import com.example.data.model.ChatThemeAccent
import com.example.data.model.FriendEntry
import com.example.data.model.PrivateUser
import com.example.data.model.PublicProfile
import com.example.data.model.UiState
import com.example.data.model.VideoCallSession
import com.example.data.repository.BeriChatRepository
import com.example.music.DeviceMusicState
import com.example.music.MusicMonitorBus
import com.google.firebase.Firebase
import com.google.firebase.auth.auth
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

class BeriChatViewModel(
    private val repository: BeriChatRepository,
    val currentUserId: String,
    private val onNotifyUserMusic: (title: String, artist: String, appName: String) -> Unit,
    private val onNotifyFriendMusic: (friendName: String, title: String, artist: String) -> Unit
) : ViewModel() {

    private val _activeRoom = MutableStateFlow<ChatRoom?>(null)
    val activeRoom: StateFlow<ChatRoom?> = _activeRoom.asStateFlow()

    private val _activeCall = MutableStateFlow<VideoCallSession?>(null)
    val activeCall: StateFlow<VideoCallSession?> = _activeCall.asStateFlow()

    private val _inAppBanner = MutableStateFlow<String?>(null)
    val inAppBanner: StateFlow<String?> = _inAppBanner.asStateFlow()

    private val _actionError = MutableStateFlow<String?>(null)
    val actionError: StateFlow<String?> = _actionError.asStateFlow()

    private val _newlyGeneratedPin = MutableStateFlow<String?>(null)
    val newlyGeneratedPin: StateFlow<String?> = _newlyGeneratedPin.asStateFlow()

    private val _isRegisteringPin = MutableStateFlow(false)
    val isRegisteringPin: StateFlow<Boolean> = _isRegisteringPin.asStateFlow()

    private val _isAddingPin = MutableStateFlow(false)
    val isAddingPin: StateFlow<Boolean> = _isAddingPin.asStateFlow()

    val deviceMusic: StateFlow<DeviceMusicState> = MusicMonitorBus.state

    val privateUser: StateFlow<UiState<PrivateUser?>> =
        repository.observePrivateUser(currentUserId)
            .toUiState("Gagal memuat profil akun")
            .stateIn(
                scope = viewModelScope,
                started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
                initialValue = UiState.Loading
            )

    val myFriends: StateFlow<UiState<List<FriendEntry>>> =
        repository.observeMyFriends(currentUserId)
            .toUiState("Gagal memuat daftar teman")
            .stateIn(
                scope = viewModelScope,
                started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
                initialValue = UiState.Loading
            )

    val publicProfiles: StateFlow<UiState<List<PublicProfile>>> =
        repository.observePublicProfiles()
            .toUiState("Gagal memuat daftar pengguna")
            .stateIn(
                scope = viewModelScope,
                started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
                initialValue = UiState.Loading
            )

    val nearbyProfiles: StateFlow<UiState<List<PublicProfile>>> =
        repository.observeNearbyProfiles()
            .toUiState("Gagal memuat pengguna terdekat")
            .stateIn(
                scope = viewModelScope,
                started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
                initialValue = UiState.Loading
            )

    val rooms: StateFlow<UiState<List<ChatRoom>>> =
        combine(
            repository.observePrivateRooms(currentUserId),
            repository.observePublicRooms()
        ) { privateList, publicList ->
            (privateList + publicList)
                .distinctBy { it.id }
                .sortedByDescending { it.lastMessageAt?.toDate()?.time ?: 0L }
        }
            .toUiState("Gagal memuat daftar obrolan")
            .stateIn(
                scope = viewModelScope,
                started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
                initialValue = UiState.Loading
            )

    val calls: StateFlow<UiState<List<VideoCallSession>>> =
        repository.observeMyCalls(currentUserId)
            .toUiState("Gagal memantau panggilan video")
            .stateIn(
                scope = viewModelScope,
                started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
                initialValue = UiState.Loading
            )

    @OptIn(ExperimentalCoroutinesApi::class)
    val activeMessages: StateFlow<UiState<List<ChatMessage>>> =
        _activeRoom
            .flatMapLatest { room ->
                if (room == null) {
                    flowOf(UiState.Success(emptyList()))
                } else {
                    repository.observeMessages(room, currentUserId)
                        .toUiState("Gagal memuat pesan")
                }
            }
            .stateIn(
                scope = viewModelScope,
                started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
                initialValue = UiState.Loading
            )

    private val seenFriendTracks = mutableMapOf<String, String>()

    init {
        viewModelScope.launch {
            val firebaseUser = Firebase.auth.currentUser
            if (firebaseUser != null && firebaseUser.uid == currentUserId) {
                repository.ensureUserInitialized(firebaseUser)
                    .onSuccess {
                        val pendingPhone = PendingPhoneAuthStore.consume()
                        if (!pendingPhone.isNullOrBlank() && pendingPhone.count { it.isDigit() } >= 8) {
                            repository.registerPhoneAndGeneratePin(pendingPhone)
                                .onSuccess { pin ->
                                    _newlyGeneratedPin.value = pin
                                }
                        }
                    }
                    .onFailure { _actionError.value = it.localizedMessage }
            }
        }

        // Sync device music playback -> Firestore public profile + in-app / system notification
        viewModelScope.launch {
            deviceMusic
                .distinctUntilChanged { old, new ->
                    old.isPlaying == new.isPlaying &&
                        old.title == new.title &&
                        old.artist == new.artist &&
                        old.appName == new.appName
                }
                .collect { state ->
                    val settings = (privateUser.value as? UiState.Success)?.data
                    val shouldShare = settings?.shareMusicStatus ?: true
                    val shouldNotify = settings?.notifyOnMusic ?: true

                    if (shouldShare) {
                        repository.updateMusicStatus(
                            isPlaying = state.isPlaying,
                            title = if (state.isPlaying) state.title else "",
                            artist = if (state.isPlaying) state.artist else "",
                            appName = if (state.isPlaying) state.appName else ""
                        )
                    }

                    if (state.isPlaying && state.title.isNotBlank() && shouldNotify) {
                        onNotifyUserMusic(state.title, state.artist, state.appName)
                        showBanner("🎧 Sedang mendengarkan: ${state.title} • ${state.artist}")
                    }
                }
        }

        // Detect when friends start listening to music and show notification
        viewModelScope.launch {
            publicProfiles.collect { state ->
                val list = (state as? UiState.Success)?.data ?: return@collect
                val settings = (privateUser.value as? UiState.Success)?.data
                val notifyEnabled = settings?.notifyOnMusic ?: true

                for (profile in list) {
                    if (profile.userId == currentUserId) continue
                    val prevTrack = seenFriendTracks[profile.userId]
                    val currentTrack = if (profile.musicPlaying) profile.musicTitle else ""
                    if (currentTrack.isNotBlank() && prevTrack != null && prevTrack != currentTrack) {
                        if (notifyEnabled) {
                            onNotifyFriendMusic(profile.displayName, profile.musicTitle, profile.musicArtist)
                            showBanner("🎵 ${profile.displayName} sedang mendengarkan ${profile.musicTitle}")
                        }
                    }
                    seenFriendTracks[profile.userId] = currentTrack
                }
            }
        }

        // Keep activeCall synchronized with real-time updates from Firestore
        viewModelScope.launch {
            calls.collect { state ->
                val list = (state as? UiState.Success)?.data ?: return@collect
                val current = _activeCall.value ?: return@collect
                val updated = list.firstOrNull { it.id == current.id }
                if (updated != null) {
                    _activeCall.value = updated
                    if (updated.status == "ENDED") {
                        delay(800)
                        if (_activeCall.value?.id == updated.id) {
                            _activeCall.value = null
                        }
                    }
                }
            }
        }
    }

    fun registerPhoneForPin(phoneNumber: String, displayName: String? = null) {
        viewModelScope.launch {
            _isRegisteringPin.value = true
            repository.registerPhoneAndGeneratePin(phoneNumber, displayName)
                .onSuccess { pin ->
                    _newlyGeneratedPin.value = pin
                    showBanner("🔑 PIN BeriChat kamu: $pin")
                }
                .onFailure {
                    _actionError.value = it.localizedMessage ?: "Gagal membuat PIN dari nomor HP"
                }
            _isRegisteringPin.value = false
        }
    }

    fun acknowledgeGeneratedPin() {
        _newlyGeneratedPin.value = null
    }

    fun addFriendByPin(pin: String, onSuccessOpenRoom: () -> Unit = {}) {
        viewModelScope.launch {
            _isAddingPin.value = true
            repository.addFriendByPin(pin, currentDisplayName())
                .onSuccess { (partner, room) ->
                    _activeRoom.value = room
                    showBanner("✅ ${partner.displayName} (${partner.beriPin}) berhasil ditambahkan!")
                    onSuccessOpenRoom()
                }
                .onFailure {
                    _actionError.value = it.localizedMessage ?: "PIN tidak ditemukan"
                }
            _isAddingPin.value = false
        }
    }

    fun addAndChatNearby(partner: PublicProfile) {
        viewModelScope.launch {
            repository.addFriendFromNearby(partner, currentDisplayName())
                .onSuccess { room ->
                    _activeRoom.value = room
                    showBanner("📍 Terhubung dengan ${partner.displayName}")
                }
                .onFailure {
                    _actionError.value = it.localizedMessage ?: "Gagal menambahkan pengguna terdekat"
                }
        }
    }

    fun updateNearbyLocation(enabled: Boolean, approxLat: Double, approxLng: Double, cityLabel: String) {
        viewModelScope.launch {
            repository.updateNearbyLocation(enabled, approxLat, approxLng, cityLabel)
                .onSuccess {
                    if (enabled) {
                        showBanner("📍 Lokasi terdekat aktif di $cityLabel")
                    }
                }
                .onFailure {
                    _actionError.value = it.localizedMessage ?: "Gagal memperbarui lokasi terdekat"
                }
        }
    }

    fun openRoom(room: ChatRoom) {
        _activeRoom.value = room
    }

    fun closeRoom() {
        _activeRoom.value = null
    }

    fun openDirectChat(partner: PublicProfile) {
        val myName = currentDisplayName()
        viewModelScope.launch {
            repository.createOrOpenDirectRoom(partner, myName)
                .onSuccess { room -> _activeRoom.value = room }
                .onFailure { _actionError.value = it.localizedMessage ?: "Gagal membuka obrolan" }
        }
    }

    fun createRoom(name: String, description: String, isPublic: Boolean, memberUids: List<String>) {
        val myName = currentDisplayName()
        viewModelScope.launch {
            repository.createCustomRoom(name, description, isPublic, memberUids, myName)
                .onSuccess { room ->
                    _activeRoom.value = room
                    showBanner("✨ Ruang \"${room.name}\" berhasil dibuat!")
                }
                .onFailure { _actionError.value = it.localizedMessage ?: "Gagal membuat ruang obrolan" }
        }
    }

    fun sendTextMessage(text: String, replyTo: ChatMessage? = null) {
        val room = _activeRoom.value ?: return
        val trimmed = text.trim()
        if (trimmed.isEmpty()) return
        viewModelScope.launch {
            repository.sendMessage(
                room = room,
                senderName = currentDisplayName(),
                text = trimmed,
                messageType = "TEXT",
                replyTo = replyTo
            ).onFailure { _actionError.value = it.localizedMessage ?: "Gagal mengirim pesan" }
        }
    }

    fun sendStickerMessage(stickerCode: String) {
        val room = _activeRoom.value ?: return
        viewModelScope.launch {
            repository.sendMessage(
                room = room,
                senderName = currentDisplayName(),
                text = stickerCode,
                messageType = "STICKER",
                stickerCode = stickerCode
            ).onFailure { _actionError.value = it.localizedMessage ?: "Gagal mengirim stiker" }
        }
    }

    fun shareCurrentMusicToRoom() {
        val room = _activeRoom.value ?: return
        val music = deviceMusic.value
        if (!music.isPlaying || music.title.isBlank()) {
            showBanner("Putar lagu terlebih dahulu untuk dibagikan!")
            return
        }
        viewModelScope.launch {
            repository.sendMessage(
                room = room,
                senderName = currentDisplayName(),
                text = "Sedang mendengarkan ${music.title} oleh ${music.artist}",
                messageType = "MUSIC_SHARE",
                musicTitle = music.title,
                musicArtist = music.artist
            ).onSuccess {
                showBanner("🎵 Lagu dibagikan ke ${room.name}")
            }.onFailure {
                _actionError.value = it.localizedMessage ?: "Gagal membagikan lagu"
            }
        }
    }

    fun reactToMessage(messageId: String, field: String) {
        val room = _activeRoom.value ?: return
        viewModelScope.launch {
            repository.reactToMessage(room.id, messageId, field)
                .onFailure { _actionError.value = it.localizedMessage }
        }
    }

    fun startVideoCallForRoom(room: ChatRoom, targetPartner: PublicProfile? = null) {
        val calleeId = targetPartner?.userId
            ?: room.memberUids.firstOrNull { it != currentUserId }
            ?: currentUserId
        val calleeName = targetPartner?.displayName ?: room.name

        viewModelScope.launch {
            repository.startVideoCall(
                room = room,
                callerName = currentDisplayName(),
                calleeId = calleeId,
                calleeName = calleeName
            ).onSuccess { session ->
                _activeCall.value = session
                repository.sendMessage(
                    room = room,
                    senderName = currentDisplayName(),
                    text = "Memulai Video Call dengan $calleeName",
                    messageType = "CALL_LOG"
                )
            }.onFailure {
                _actionError.value = it.localizedMessage ?: "Gagal memulai video call"
            }
        }
    }

    fun startVideoCallWithPartner(partner: PublicProfile) {
        val myName = currentDisplayName()
        viewModelScope.launch {
            repository.createOrOpenDirectRoom(partner, myName)
                .onSuccess { room ->
                    _activeRoom.value = room
                    startVideoCallForRoom(room, partner)
                }
                .onFailure {
                    _actionError.value = it.localizedMessage ?: "Gagal memulai video call"
                }
        }
    }

    fun acceptIncomingCall(call: VideoCallSession) {
        _activeCall.value = call
        viewModelScope.launch {
            repository.updateCallStatus(call.id, "ACTIVE")
                .onFailure { _actionError.value = it.localizedMessage }
        }
    }

    fun declineIncomingCall(call: VideoCallSession) {
        viewModelScope.launch {
            repository.updateCallStatus(call.id, "ENDED")
                .onFailure { _actionError.value = it.localizedMessage }
        }
    }

    fun toggleCallMedia(call: VideoCallSession, videoOn: Boolean, micOn: Boolean) {
        val isCaller = call.callerId == currentUserId
        viewModelScope.launch {
            repository.toggleCallMedia(call.id, isCaller, videoOn, micOn)
        }
    }

    fun endActiveCall(durationSeconds: Int) {
        val call = _activeCall.value ?: return
        _activeCall.value = null
        viewModelScope.launch {
            repository.updateCallStatus(call.id, "ENDED")
            val room = _activeRoom.value
            if (room != null && room.id == call.roomId) {
                val mins = durationSeconds / 60
                val secs = durationSeconds % 60
                val formatted = String.format("%02d:%02d", mins, secs)
                repository.sendMessage(
                    room = room,
                    senderName = currentDisplayName(),
                    text = "Video Call berakhir ($formatted)",
                    messageType = "CALL_LOG"
                )
            }
        }
    }

    fun updateProfileAndPreferences(
        displayName: String,
        bio: String,
        notifyOnMusic: Boolean,
        shareMusicStatus: Boolean,
        chatTheme: ChatThemeAccent
    ) {
        val pin = (privateUser.value as? UiState.Success)?.data?.beriPin
        viewModelScope.launch {
            repository.updatePrivateSettings(
                displayName = displayName,
                notifyOnMusic = notifyOnMusic,
                shareMusicStatus = shareMusicStatus,
                chatTheme = chatTheme
            )
            repository.updatePublicProfileInfo(
                displayName = displayName,
                bio = bio,
                avatarColor = chatTheme.name,
                discoverable = true,
                beriPin = pin
            ).onSuccess {
                showBanner("✅ Profil & tema BeriChat tersimpan!")
            }.onFailure {
                _actionError.value = it.localizedMessage ?: "Gagal menyimpan profil"
            }
        }
    }

    fun clearActionError() {
        _actionError.value = null
    }

    fun dismissBanner() {
        _inAppBanner.value = null
    }

    private fun showBanner(message: String) {
        viewModelScope.launch {
            _inAppBanner.value = message
            delay(4200)
            if (_inAppBanner.value == message) {
                _inAppBanner.value = null
            }
        }
    }

    fun currentDisplayName(): String {
        val user = (privateUser.value as? UiState.Success)?.data
        return user?.displayName?.takeIf { it.isNotBlank() }
            ?: Firebase.auth.currentUser?.displayName?.takeIf { it.isNotBlank() }
            ?: "Sobat Beri"
    }

    private fun <T> Flow<T>.toUiState(fallbackError: String): Flow<UiState<T>> =
        this.map<T, UiState<T>> { UiState.Success(it) }
            .catch { error ->
                val firestoreError = generateSequence(error) { it.cause }
                    .filterIsInstance<FirebaseFirestoreException>()
                    .firstOrNull()
                if (firestoreError == null && error is CancellationException) throw error
                val rootError = firestoreError ?: error
                Log.w(TAG, fallbackError, rootError)
                emit(UiState.Error(rootError.localizedMessage ?: fallbackError))
            }

    private companion object {
        const val TAG = "BeriChatVM"
        const val STOP_TIMEOUT_MILLIS = 5000L
    }
}
