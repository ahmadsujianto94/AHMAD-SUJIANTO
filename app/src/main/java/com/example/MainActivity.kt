package com.example

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.example.data.model.ChatThemeAccent
import com.example.data.model.UiState
import com.example.data.repository.BeriChatRepository
import com.example.music.MusicNotificationHelper
import com.example.ui.components.InAppMusicToastBanner
import com.example.ui.components.IncomingCallBanner
import com.example.ui.screens.AuthScreen
import com.example.ui.screens.ChatRoomScreen
import com.example.ui.screens.HomeScreen
import com.example.ui.screens.PhonePinSetupScreen
import com.example.ui.screens.VideoCallScreen
import com.example.ui.theme.BeriChatTheme
import com.example.viewmodel.BeriChatViewModel
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.firestore.FirebaseFirestore

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        MusicNotificationHelper.ensureChannel(this)
        setContent {
            BeriChatTheme {
                AppContent()
            }
        }
    }
}

@Composable
fun AppContent() {
    var currentUser by remember { mutableStateOf(Firebase.auth.currentUser) }
    DisposableEffect(Unit) {
        val listener = FirebaseAuth.AuthStateListener { auth ->
            currentUser = auth.currentUser
        }
        Firebase.auth.addAuthStateListener(listener)
        onDispose { Firebase.auth.removeAuthStateListener(listener) }
    }

    val user = currentUser
    if (user == null) {
        AuthScreen(
            onAuthSuccess = { currentUser = Firebase.auth.currentUser }
        )
    } else {
        val uid = user.uid
        key(uid) {
            AuthenticatedBeriChatApp(
                currentUserId = uid,
                onSignedOut = { currentUser = null }
            )
        }
    }
}

@Composable
private fun AuthenticatedBeriChatApp(
    currentUserId: String,
    onSignedOut: () -> Unit
) {
    val viewModel: BeriChatViewModel = viewModel(
        key = currentUserId,
        factory = viewModelFactory {
            initializer {
                val app = checkNotNull(this[APPLICATION_KEY]) {
                    "APPLICATION_KEY missing from CreationExtras"
                }
                val databaseId = app.getString(R.string.firestore_database_id)
                val db = FirebaseFirestore.getInstance(databaseId)
                val repo = BeriChatRepository(db)
                BeriChatViewModel(
                    repository = repo,
                    currentUserId = currentUserId,
                    onNotifyUserMusic = { title, artist, appName ->
                        MusicNotificationHelper.showUserListeningNotification(
                            context = app,
                            title = title,
                            artist = artist,
                            appName = appName
                        )
                    },
                    onNotifyFriendMusic = { friendName, title, artist ->
                        MusicNotificationHelper.showFriendListeningNotification(
                            context = app,
                            friendName = friendName,
                            title = title,
                            artist = artist
                        )
                    }
                )
            }
        }
    )

    val privateUserState by viewModel.privateUser.collectAsStateWithLifecycle()
    val profilesState by viewModel.publicProfiles.collectAsStateWithLifecycle()
    val nearbyState by viewModel.nearbyProfiles.collectAsStateWithLifecycle()
    val friendsState by viewModel.myFriends.collectAsStateWithLifecycle()
    val roomsState by viewModel.rooms.collectAsStateWithLifecycle()
    val callsState by viewModel.calls.collectAsStateWithLifecycle()
    val activeRoom by viewModel.activeRoom.collectAsStateWithLifecycle()
    val activeMessagesState by viewModel.activeMessages.collectAsStateWithLifecycle()
    val activeCall by viewModel.activeCall.collectAsStateWithLifecycle()
    val deviceMusic by viewModel.deviceMusic.collectAsStateWithLifecycle()
    val inAppBanner by viewModel.inAppBanner.collectAsStateWithLifecycle()
    val actionError by viewModel.actionError.collectAsStateWithLifecycle()
    val newlyGeneratedPin by viewModel.newlyGeneratedPin.collectAsStateWithLifecycle()
    val isRegisteringPin by viewModel.isRegisteringPin.collectAsStateWithLifecycle()
    val isAddingPin by viewModel.isAddingPin.collectAsStateWithLifecycle()

    val snackbarHostState = remember { SnackbarHostState() }
    LaunchedEffect(actionError) {
        actionError?.let { msg ->
            snackbarHostState.showSnackbar(msg)
            viewModel.clearActionError()
        }
    }

    val profiles = (profilesState as? UiState.Success)?.data.orEmpty()
    val incomingRingingCall = (callsState as? UiState.Success)?.data
        ?.firstOrNull {
            it.status == "RINGING" &&
                it.calleeId == currentUserId &&
                it.callerId != currentUserId &&
                activeCall?.id != it.id
        }

    val currentTheme = ChatThemeAccent.safeValueOf(
        (privateUserState as? UiState.Success)?.data?.chatTheme
    )

    val loadedPrivateUser = (privateUserState as? UiState.Success)?.data
    val needsPhonePinSetup = privateUserState is UiState.Success &&
        (loadedPrivateUser == null || loadedPrivateUser.beriPin.isBlank())

    Box(modifier = Modifier.fillMaxSize()) {
        val call = activeCall
        val room = activeRoom
        when {
            privateUserState is UiState.Loading -> {
                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator()
                }
            }
            needsPhonePinSetup || newlyGeneratedPin != null -> {
                PhonePinSetupScreen(
                    initialDisplayName = viewModel.currentDisplayName(),
                    generatedPin = newlyGeneratedPin,
                    isSubmitting = isRegisteringPin,
                    onSubmitPhone = { phone, name ->
                        viewModel.registerPhoneForPin(phone, name)
                    },
                    onContinueToApp = { viewModel.acknowledgeGeneratedPin() }
                )
            }
            call != null -> {
                val partnerId = if (call.callerId == currentUserId) call.calleeId else call.callerId
                val partner = profiles.firstOrNull { it.userId == partnerId }
                VideoCallScreen(
                    call = call,
                    currentUserId = currentUserId,
                    partnerProfile = partner,
                    deviceMusic = deviceMusic,
                    onToggleMedia = { v, m -> viewModel.toggleCallMedia(call, v, m) },
                    onEndCall = { duration -> viewModel.endActiveCall(duration) }
                )
            }
            room != null -> {
                val partnerId = room.memberUids.firstOrNull { it != currentUserId }
                val partner = partnerId?.let { id -> profiles.firstOrNull { it.userId == id } }
                ChatRoomScreen(
                    room = room,
                    currentUserId = currentUserId,
                    partnerProfile = partner,
                    messagesState = activeMessagesState,
                    deviceMusic = deviceMusic,
                    themeAccent = currentTheme,
                    onBack = { viewModel.closeRoom() },
                    onStartVideoCall = { viewModel.startVideoCallForRoom(room, partner) },
                    onSendMessage = { text, reply -> viewModel.sendTextMessage(text, reply) },
                    onSendSticker = { sticker -> viewModel.sendStickerMessage(sticker) },
                    onShareMusic = { viewModel.shareCurrentMusicToRoom() },
                    onReactMessage = { msgId, field -> viewModel.reactToMessage(msgId, field) }
                )
            }
            else -> {
                HomeScreen(
                    currentUserId = currentUserId,
                    privateUserState = privateUserState,
                    profilesState = profilesState,
                    nearbyState = nearbyState,
                    friendsState = friendsState,
                    roomsState = roomsState,
                    deviceMusic = deviceMusic,
                    isAddingPin = isAddingPin,
                    onOpenRoom = { viewModel.openRoom(it) },
                    onOpenDirectChat = { viewModel.openDirectChat(it) },
                    onStartVideoCall = { viewModel.startVideoCallWithPartner(it) },
                    onAddFriendByPin = { pin, onSuccess ->
                        viewModel.addFriendByPin(pin, onSuccess)
                    },
                    onAddAndChatNearby = { viewModel.addAndChatNearby(it) },
                    onUpdateNearbyLocation = { enabled, lat, lng, city ->
                        viewModel.updateNearbyLocation(enabled, lat, lng, city)
                    },
                    onCreateRoom = { name, desc, isPublic, members ->
                        viewModel.createRoom(name, desc, isPublic, members)
                    },
                    onSaveProfile = { name, bio, notify, share, theme ->
                        viewModel.updateProfileAndPreferences(name, bio, notify, share, theme)
                    },
                    onSignedOut = onSignedOut
                )
            }
        }

        Column(
            modifier = Modifier
                .align(Alignment.TopCenter)
                .windowInsetsPadding(WindowInsets.statusBars)
        ) {
            IncomingCallBanner(
                call = incomingRingingCall,
                onAccept = { viewModel.acceptIncomingCall(it) },
                onDecline = { viewModel.declineIncomingCall(it) }
            )
            InAppMusicToastBanner(
                message = inAppBanner,
                onDismiss = { viewModel.dismissBanner() }
            )
        }

        SnackbarHost(
            hostState = snackbarHostState,
            modifier = Modifier.align(Alignment.BottomCenter)
        )
    }
}
