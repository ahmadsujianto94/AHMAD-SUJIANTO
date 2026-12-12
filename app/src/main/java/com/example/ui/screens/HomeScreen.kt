package com.example.ui.screens

import android.Manifest
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Logout
import androidx.compose.material.icons.rounded.AddComment
import androidx.compose.material.icons.rounded.ChatBubble
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.Forum
import androidx.compose.material.icons.rounded.Groups
import androidx.compose.material.icons.rounded.Headphones
import androidx.compose.material.icons.rounded.LocationOn
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.PersonAdd
import androidx.compose.material.icons.rounded.Pin
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Public
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material.icons.rounded.Videocam
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.credentials.CredentialManager
import com.example.R
import com.example.auth.signOut
import com.example.data.model.ChatRoom
import com.example.data.model.ChatThemeAccent
import com.example.data.model.FriendEntry
import com.example.data.model.PrivateUser
import com.example.data.model.PublicProfile
import com.example.data.model.UiState
import com.example.music.BeriChatMediaListenerService
import com.example.music.DeviceMusicState
import com.example.music.LocalMusicPreviewPlayer
import com.example.music.MusicNotificationHelper
import com.example.ui.components.AnimatedEqualizerBars
import com.example.ui.components.AvatarBadge
import com.example.ui.components.LiveMusicStatusPill
import com.example.ui.components.accentColorFor
import com.example.ui.theme.BerryPrimary
import com.example.ui.theme.BerrySecondary
import com.example.ui.theme.BerryTertiary
import java.text.SimpleDateFormat
import java.util.Locale

private enum class HomeTab(val labelRes: Int) {
    CHATS(R.string.tab_chats),
    NEARBY(R.string.tab_nearby),
    MUSIC(R.string.tab_music),
    PROFILE(R.string.tab_profile)
}

@Composable
fun HomeScreen(
    currentUserId: String,
    privateUserState: UiState<PrivateUser?>,
    profilesState: UiState<List<PublicProfile>>,
    nearbyState: UiState<List<PublicProfile>>,
    friendsState: UiState<List<FriendEntry>>,
    roomsState: UiState<List<ChatRoom>>,
    deviceMusic: DeviceMusicState,
    isAddingPin: Boolean,
    onOpenRoom: (ChatRoom) -> Unit,
    onOpenDirectChat: (PublicProfile) -> Unit,
    onStartVideoCall: (PublicProfile) -> Unit,
    onAddFriendByPin: (pin: String, onSuccess: () -> Unit) -> Unit,
    onAddAndChatNearby: (PublicProfile) -> Unit,
    onUpdateNearbyLocation: (enabled: Boolean, approxLat: Double, approxLng: Double, cityLabel: String) -> Unit,
    onCreateRoom: (name: String, desc: String, isPublic: Boolean, members: List<String>) -> Unit,
    onSaveProfile: (name: String, bio: String, notifyMusic: Boolean, shareMusic: Boolean, theme: ChatThemeAccent) -> Unit,
    onSignedOut: () -> Unit
) {
    var selectedTab by remember { mutableIntStateOf(0) }
    var showCreateRoomDialog by remember { mutableStateOf(false) }
    var showAddPinDialog by remember { mutableStateOf(false) }

    val profiles = (profilesState as? UiState.Success)?.data.orEmpty()
    val friends = (friendsState as? UiState.Success)?.data.orEmpty()
    val myPublicProfile = profiles.firstOrNull { it.userId == currentUserId }
    val privateUser = (privateUserState as? UiState.Success)?.data
    val friendUids = remember(friends) { friends.map { it.friendUid }.toSet() }

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val useRail = maxWidth >= 640.dp

        Scaffold(
            contentWindowInsets = WindowInsets(0),
            floatingActionButton = {
                if (selectedTab == 0) {
                    FloatingActionButton(
                        onClick = { showCreateRoomDialog = true },
                        containerColor = MaterialTheme.colorScheme.primary,
                        contentColor = MaterialTheme.colorScheme.onPrimary,
                        modifier = Modifier
                            .windowInsetsPadding(WindowInsets.navigationBars)
                            .testTag("create_room_fab")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.AddComment,
                            contentDescription = "Buat obrolan baru"
                        )
                    }
                }
            },
            bottomBar = {
                if (!useRail) {
                    NavigationBar(
                        containerColor = MaterialTheme.colorScheme.surface,
                        windowInsets = WindowInsets.navigationBars
                    ) {
                        HomeTab.entries.forEachIndexed { idx, tab ->
                            val icon = when (tab) {
                                HomeTab.CHATS -> Icons.Rounded.ChatBubble
                                HomeTab.NEARBY -> Icons.Rounded.LocationOn
                                HomeTab.MUSIC -> Icons.Rounded.Headphones
                                HomeTab.PROFILE -> Icons.Rounded.Person
                            }
                            NavigationBarItem(
                                selected = selectedTab == idx,
                                onClick = { selectedTab = idx },
                                icon = { Icon(icon, contentDescription = null) },
                                label = { Text(stringResource(tab.labelRes)) },
                                modifier = Modifier.testTag("nav_tab_${tab.name.lowercase()}")
                            )
                        }
                    }
                }
            }
        ) { innerPadding ->
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
            ) {
                if (useRail) {
                    NavigationRail(
                        containerColor = MaterialTheme.colorScheme.surface,
                        modifier = Modifier.fillMaxHeight()
                    ) {
                        Spacer(modifier = Modifier.height(16.dp))
                        HomeTab.entries.forEachIndexed { idx, tab ->
                            val icon = when (tab) {
                                HomeTab.CHATS -> Icons.Rounded.ChatBubble
                                HomeTab.NEARBY -> Icons.Rounded.LocationOn
                                HomeTab.MUSIC -> Icons.Rounded.Headphones
                                HomeTab.PROFILE -> Icons.Rounded.Person
                            }
                            NavigationRailItem(
                                selected = selectedTab == idx,
                                onClick = { selectedTab = idx },
                                icon = { Icon(icon, contentDescription = null) },
                                label = { Text(stringResource(tab.labelRes)) }
                            )
                        }
                    }
                }

                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight()
                        .windowInsetsPadding(WindowInsets.statusBars)
                ) {
                    when (selectedTab) {
                        0 -> ChatsTabContent(
                            currentUserId = currentUserId,
                            myPin = privateUser?.beriPin.orEmpty(),
                            profiles = profiles,
                            friends = friends,
                            roomsState = roomsState,
                            deviceMusic = deviceMusic,
                            onMusicPillClick = { selectedTab = 2 },
                            onOpenAddPinDialog = { showAddPinDialog = true },
                            onOpenRoom = onOpenRoom,
                            onOpenDirectChat = onOpenDirectChat
                        )
                        1 -> NearbyUsersTabContent(
                            currentUserId = currentUserId,
                            myProfile = myPublicProfile,
                            nearbyState = nearbyState,
                            friendUids = friendUids,
                            onUpdateNearbyLocation = onUpdateNearbyLocation,
                            onAddAndChat = onAddAndChatNearby,
                            onStartVideoCall = onStartVideoCall
                        )
                        2 -> MusicRadarTabContent(
                            currentUserId = currentUserId,
                            profiles = profiles,
                            deviceMusic = deviceMusic,
                            onOpenDirectChat = onOpenDirectChat,
                            onStartVideoCall = onStartVideoCall
                        )
                        else -> ProfileTabContent(
                            privateUser = privateUser,
                            myPublicProfile = myPublicProfile,
                            onSaveProfile = onSaveProfile,
                            onSignedOut = onSignedOut
                        )
                    }
                }
            }
        }
    }

    if (showCreateRoomDialog) {
        CreateRoomDialog(
            otherProfiles = profiles.filter { it.userId != currentUserId },
            onDismiss = { showCreateRoomDialog = false },
            onCreate = { name, desc, isPublic, selectedIds ->
                showCreateRoomDialog = false
                onCreateRoom(name, desc, isPublic, selectedIds)
            }
        )
    }

    if (showAddPinDialog) {
        AddByPinDialog(
            isSubmitting = isAddingPin,
            onDismiss = { showAddPinDialog = false },
            onConfirmPin = { pin ->
                onAddFriendByPin(pin) {
                    showAddPinDialog = false
                }
            }
        )
    }
}

@Composable
private fun ChatsTabContent(
    currentUserId: String,
    myPin: String,
    profiles: List<PublicProfile>,
    friends: List<FriendEntry>,
    roomsState: UiState<List<ChatRoom>>,
    deviceMusic: DeviceMusicState,
    onMusicPillClick: () -> Unit,
    onOpenAddPinDialog: () -> Unit,
    onOpenRoom: (ChatRoom) -> Unit,
    onOpenDirectChat: (PublicProfile) -> Unit
) {
    val context = LocalContext.current
    var filterMode by remember { mutableIntStateOf(0) } // 0=Semua, 1=Pribadi, 2=Publik
    var copiedPin by remember { mutableStateOf(false) }

    val friendUidSet = remember(friends) { friends.map { it.friendUid }.toSet() }
    val profileByUid = remember(profiles) { profiles.associateBy { it.userId } }
    val displayFriends = remember(profiles, friends, currentUserId) {
        val fromFriends = friends.map { f ->
            profileByUid[f.friendUid] ?: PublicProfile(
                userId = f.friendUid,
                beriPin = f.friendPin,
                displayName = f.friendName,
                avatarColor = f.avatarColor
            )
        }
        val others = profiles.filter { it.userId != currentUserId && it.userId !in friendUidSet }
        (fromFriends + others).distinctBy { it.userId }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .widthIn(max = 720.dp)
            .padding(horizontal = 16.dp)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 12.dp, bottom = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column {
                Text(
                    text = "BeriChat",
                    style = MaterialTheme.typography.headlineMedium,
                    color = MaterialTheme.colorScheme.primary
                )
                Text(
                    text = "Obrolan gratis, PIN teman & video call",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Surface(
                shape = RoundedCornerShape(50),
                color = MaterialTheme.colorScheme.tertiaryContainer
            ) {
                Text(
                    text = "GRATIS",
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onTertiaryContainer,
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                )
            }
        }

        // My PIN + Add via PIN Bar
        Surface(
            shape = RoundedCornerShape(18.dp),
            color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f),
            modifier = Modifier.fillMaxWidth()
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                    imageVector = Icons.Rounded.Pin,
                    contentDescription = null,
                    tint = BerryPrimary,
                    modifier = Modifier.size(20.dp)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "PIN BeriChat Kamu",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onPrimaryContainer
                    )
                    Text(
                        text = myPin.ifBlank { "Menyiapkan..." },
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        color = BerryPrimary,
                        modifier = Modifier.testTag("my_pin_badge")
                    )
                }
                if (myPin.isNotBlank()) {
                    IconButton(
                        onClick = {
                            val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                            cm.setPrimaryClip(ClipData.newPlainText("PIN BeriChat", myPin))
                            copiedPin = true
                        },
                        modifier = Modifier.size(36.dp)
                    ) {
                        Icon(
                            imageVector = if (copiedPin) Icons.Rounded.CheckCircle else Icons.Rounded.ContentCopy,
                            contentDescription = "Salin PIN",
                            tint = BerryPrimary,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
                Spacer(modifier = Modifier.width(4.dp))
                Button(
                    onClick = onOpenAddPinDialog,
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                    modifier = Modifier.testTag("open_add_pin_button")
                ) {
                    Icon(Icons.Rounded.PersonAdd, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Add PIN")
                }
            }
        }

        Spacer(modifier = Modifier.height(10.dp))

        LiveMusicStatusPill(
            musicState = deviceMusic,
            onClick = onMusicPillClick
        )

        Spacer(modifier = Modifier.height(12.dp))

        if (displayFriends.isNotEmpty()) {
            Text(
                text = "Teman & Status Musik",
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.onSurface
            )
            Spacer(modifier = Modifier.height(8.dp))
            LazyRow(
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                items(displayFriends, key = { it.userId }) { friend ->
                    Column(
                        modifier = Modifier
                            .width(86.dp)
                            .clip(RoundedCornerShape(16.dp))
                            .clickable { onOpenDirectChat(friend) }
                            .padding(vertical = 4.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        AvatarBadge(
                            name = friend.displayName,
                            colorKey = friend.avatarColor,
                            online = friend.online,
                            musicPlaying = friend.musicPlaying,
                            size = 54.dp
                        )
                        Spacer(modifier = Modifier.height(6.dp))
                        Text(
                            text = friend.displayName,
                            style = MaterialTheme.typography.labelMedium,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        if (friend.musicPlaying && friend.musicTitle.isNotBlank()) {
                            Text(
                                text = "🎵 ${friend.musicTitle}",
                                style = MaterialTheme.typography.labelSmall,
                                color = BerrySecondary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        } else if (friend.userId in friendUidSet && friend.beriPin.isNotBlank()) {
                            Text(
                                text = friend.beriPin,
                                style = MaterialTheme.typography.labelSmall,
                                color = BerryPrimary,
                                maxLines = 1
                            )
                        } else {
                            Text(
                                text = if (friend.online) "Online" else "Offline",
                                style = MaterialTheme.typography.labelSmall,
                                color = if (friend.online) BerryTertiary else MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }
            Spacer(modifier = Modifier.height(10.dp))
        }

        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            listOf("Semua", "Pribadi & Grup", "Ruang Publik").forEachIndexed { index, label ->
                FilterChip(
                    selected = filterMode == index,
                    onClick = { filterMode = index },
                    label = { Text(label) }
                )
            }
        }

        Spacer(modifier = Modifier.height(8.dp))

        when (roomsState) {
            is UiState.Loading -> {
                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator()
                }
            }
            is UiState.Error -> {
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(16.dp),
                    color = MaterialTheme.colorScheme.errorContainer
                ) {
                    Text(
                        text = roomsState.message,
                        color = MaterialTheme.colorScheme.onErrorContainer,
                        modifier = Modifier.padding(16.dp)
                    )
                }
            }
            is UiState.Success -> {
                val filtered = when (filterMode) {
                    1 -> roomsState.data.filter { it.visibility == "PRIVATE" }
                    2 -> roomsState.data.filter { it.visibility == "PUBLIC" }
                    else -> roomsState.data
                }
                if (filtered.isEmpty()) {
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(24.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center
                    ) {
                        Image(
                            painter = painterResource(id = R.drawable.img_empty_chats),
                            contentDescription = "Belum ada obrolan",
                            modifier = Modifier
                                .size(150.dp)
                                .clip(RoundedCornerShape(24.dp))
                        )
                        Spacer(modifier = Modifier.height(14.dp))
                        Text(
                            text = "Belum ada obrolan di kategori ini",
                            style = MaterialTheme.typography.titleMedium
                        )
                        Text(
                            text = "Tekan Add PIN atau tombol + untuk mulai mengobrol!",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                } else {
                    LazyColumn(
                        contentPadding = PaddingValues(bottom = 96.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        items(filtered, key = { it.id }) { room ->
                            ChatRoomRow(room = room, onClick = { onOpenRoom(room) })
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ChatRoomRow(
    room: ChatRoom,
    onClick: () -> Unit
) {
    val timeText = remember(room.lastMessageAt) {
        room.lastMessageAt?.toDate()?.let {
            SimpleDateFormat("HH:mm", Locale.getDefault()).format(it)
        } ?: ""
    }
    val icon = when (room.roomType) {
        "LOUNGE" -> Icons.Rounded.Public
        "GROUP" -> Icons.Rounded.Groups
        else -> Icons.Rounded.Forum
    }

    Card(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(20.dp))
            .clickable(onClick = onClick)
            .testTag("room_card_${room.id}"),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        elevation = CardDefaults.cardElevation(defaultElevation = 1.dp)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(50.dp)
                    .clip(CircleShape)
                    .background(
                        if (room.visibility == "PUBLIC") {
                            BerrySecondary.copy(alpha = 0.14f)
                        } else {
                            BerryPrimary.copy(alpha = 0.14f)
                        }
                    ),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = if (room.visibility == "PUBLIC") BerrySecondary else BerryPrimary,
                    modifier = Modifier.size(24.dp)
                )
            }
            Spacer(modifier = Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = room.name,
                        style = MaterialTheme.typography.titleMedium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                    if (timeText.isNotEmpty()) {
                        Text(
                            text = timeText,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
                Spacer(modifier = Modifier.height(3.dp))
                Text(
                    text = room.lastMessageText.ifBlank { room.description },
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

@Composable
private fun MusicRadarTabContent(
    currentUserId: String,
    profiles: List<PublicProfile>,
    deviceMusic: DeviceMusicState,
    onOpenDirectChat: (PublicProfile) -> Unit,
    onStartVideoCall: (PublicProfile) -> Unit
) {
    val context = LocalContext.current
    var hasNotifPermission by remember {
        mutableStateOf(MusicNotificationHelper.hasNotificationPermission(context))
    }
    var hasListenerAccess by remember {
        mutableStateOf(BeriChatMediaListenerService.isNotificationAccessEnabled(context))
    }

    val notifPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        hasNotifPermission = granted
        if (granted && deviceMusic.isPlaying) {
            MusicNotificationHelper.showUserListeningNotification(
                context = context,
                title = deviceMusic.title,
                artist = deviceMusic.artist,
                appName = deviceMusic.appName
            )
        }
    }

    val friendsListening = profiles.filter { it.userId != currentUserId && it.musicPlaying && it.musicTitle.isNotBlank() }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .widthIn(max = 720.dp)
            .padding(horizontal = 16.dp),
        contentPadding = PaddingValues(top = 12.dp, bottom = 32.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item {
            Text(
                text = "Musik & Notifikasi Live",
                style = MaterialTheme.typography.headlineMedium,
                color = MaterialTheme.colorScheme.primary
            )
            Text(
                text = "Saat lagu diputar di HP, notifikasi otomatis muncul dan status musikmu terlihat di BeriChat.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }

        item {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(24.dp))
                    .background(
                        Brush.linearGradient(
                            colors = listOf(Color(0xFF881337), Color(0xFF4C1D95))
                        )
                    )
                    .padding(18.dp)
            ) {
                Column {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        AnimatedEqualizerBars(
                            isPlaying = deviceMusic.isPlaying,
                            color = Color(0xFFFFB4C2)
                        )
                        Spacer(modifier = Modifier.width(10.dp))
                        Text(
                            text = if (deviceMusic.isPlaying) {
                                "SEDANG MENDENGARKAN (${deviceMusic.appName.ifBlank { "HP" }})"
                            } else {
                                "PEMUTAR MUSIK DIAM"
                            },
                            style = MaterialTheme.typography.labelMedium,
                            color = Color(0xFFFFD9DF),
                            fontWeight = FontWeight.Bold
                        )
                    }
                    Spacer(modifier = Modifier.height(10.dp))
                    Text(
                        text = if (deviceMusic.isPlaying) deviceMusic.title else "Belum ada lagu terdeteksi",
                        style = MaterialTheme.typography.headlineSmall,
                        color = Color.White
                    )
                    Text(
                        text = if (deviceMusic.isPlaying) {
                            deviceMusic.artist
                        } else {
                            "Putar musik di Spotify/YouTube Music atau coba pemutar di bawah."
                        },
                        style = MaterialTheme.typography.bodyMedium,
                        color = Color.White.copy(alpha = 0.8f)
                    )
                    if (deviceMusic.isPlaying && !deviceMusic.fromExternalPlayer) {
                        Spacer(modifier = Modifier.height(12.dp))
                        OutlinedButton(
                            onClick = { LocalMusicPreviewPlayer.stop(context) },
                            colors = ButtonDefaults.outlinedButtonColors(contentColor = Color.White)
                        ) {
                            Icon(Icons.Rounded.Stop, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Hentikan Musik")
                        }
                    }
                }
            }
        }

        item {
            Card(
                shape = RoundedCornerShape(20.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text(
                        text = "Izin Deteksi Musik & Notifikasi",
                        style = MaterialTheme.typography.titleMedium
                    )

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Notifikasi Status Musik", style = MaterialTheme.typography.titleSmall)
                            Text(
                                text = if (hasNotifPermission) "Aktif" else "Diperlukan agar notif muncul saat lagu diputar",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        if (hasNotifPermission) {
                            Icon(Icons.Rounded.CheckCircle, contentDescription = "Aktif", tint = BerryTertiary)
                        } else {
                            Button(
                                onClick = {
                                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                                        notifPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                                    }
                                },
                                modifier = Modifier.testTag("grant_notif_permission_button")
                            ) {
                                Text("Izinkan")
                            }
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Deteksi Pemutar Musik Luar", style = MaterialTheme.typography.titleSmall)
                            Text(
                                text = if (hasListenerAccess) "Terhubung ke Spotify/YouTube Music" else "Deteksi lagu dari aplikasi pemutar musik lain",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        if (hasListenerAccess) {
                            Icon(Icons.Rounded.CheckCircle, contentDescription = "Aktif", tint = BerryTertiary)
                        } else {
                            OutlinedButton(
                                onClick = {
                                    BeriChatMediaListenerService.openNotificationAccessSettings(context)
                                    hasListenerAccess = BeriChatMediaListenerService.isNotificationAccessEnabled(context)
                                },
                                modifier = Modifier.testTag("grant_listener_access_button")
                            ) {
                                Icon(Icons.Rounded.Settings, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("Buka")
                            }
                        }
                    }
                }
            }
        }

        item {
            Text(
                text = "Putar Lagu di Handphone (Pemutar BeriChat)",
                style = MaterialTheme.typography.titleMedium
            )
            Text(
                text = "Putar salah satu lagu di bawah untuk memicu notifikasi & status musik live secara instan.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }

        items(LocalMusicPreviewPlayer.sampleTracks, key = { it.id }) { track ->
            val playingThis = deviceMusic.isPlaying && deviceMusic.title == track.title
            Card(
                shape = RoundedCornerShape(18.dp),
                colors = CardDefaults.cardColors(
                    containerColor = if (playingThis) {
                        MaterialTheme.colorScheme.secondaryContainer
                    } else {
                        MaterialTheme.colorScheme.surface
                    }
                )
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(
                        modifier = Modifier
                            .size(42.dp)
                            .clip(CircleShape)
                            .background(BerryPrimary.copy(alpha = 0.14f)),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.MusicNote,
                            contentDescription = null,
                            tint = BerryPrimary
                        )
                    }
                    Spacer(modifier = Modifier.width(12.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(track.title, style = MaterialTheme.typography.titleSmall)
                        Text(
                            text = track.artist,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    IconButton(
                        onClick = {
                            if (playingThis) {
                                LocalMusicPreviewPlayer.stop(context)
                            } else {
                                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && !hasNotifPermission) {
                                    notifPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                                }
                                LocalMusicPreviewPlayer.playTrack(context, track)
                            }
                        },
                        modifier = Modifier.testTag("play_demo_track_${track.id}")
                    ) {
                        Icon(
                            imageVector = if (playingThis) Icons.Rounded.Stop else Icons.Rounded.PlayArrow,
                            contentDescription = if (playingThis) "Hentikan" else "Putar",
                            tint = BerryPrimary
                        )
                    }
                }
            }
        }

        item {
            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = "Teman yang Sedang Mendengarkan",
                style = MaterialTheme.typography.titleMedium
            )
        }

        if (friendsListening.isEmpty()) {
            item {
                Surface(
                    shape = RoundedCornerShape(18.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(16.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.NotificationsActive,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Spacer(modifier = Modifier.width(12.dp))
                        Text(
                            text = "Belum ada teman yang sedang memutar lagu saat ini. Status musikmu tetap dibagikan secara otomatis!",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        } else {
            items(friendsListening, key = { it.userId }) { friend ->
                Card(
                    shape = RoundedCornerShape(18.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(14.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        AvatarBadge(
                            name = friend.displayName,
                            colorKey = friend.avatarColor,
                            online = friend.online,
                            musicPlaying = true
                        )
                        Spacer(modifier = Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(friend.displayName, style = MaterialTheme.typography.titleSmall)
                            Text(
                                text = "🎧 ${friend.musicTitle} • ${friend.musicArtist}",
                                style = MaterialTheme.typography.bodySmall,
                                color = BerrySecondary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        IconButton(onClick = { onOpenDirectChat(friend) }) {
                            Icon(Icons.Rounded.ChatBubble, contentDescription = "Chat", tint = BerryPrimary)
                        }
                        IconButton(onClick = { onStartVideoCall(friend) }) {
                            Icon(Icons.Rounded.Videocam, contentDescription = "Video Call", tint = BerryTertiary)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ProfileTabContent(
    privateUser: PrivateUser?,
    myPublicProfile: PublicProfile?,
    onSaveProfile: (name: String, bio: String, notifyMusic: Boolean, shareMusic: Boolean, theme: ChatThemeAccent) -> Unit,
    onSignedOut: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val credentialManager = remember(context) { CredentialManager.create(context) }

    var nameInput by remember(privateUser?.displayName) {
        mutableStateOf(privateUser?.displayName ?: myPublicProfile?.displayName ?: "")
    }
    var bioInput by remember(myPublicProfile?.bio) {
        mutableStateOf(myPublicProfile?.bio ?: "Aktif di BeriChat ✨")
    }
    var notifyMusic by remember(privateUser?.notifyOnMusic) {
        mutableStateOf(privateUser?.notifyOnMusic ?: true)
    }
    var shareMusic by remember(privateUser?.shareMusicStatus) {
        mutableStateOf(privateUser?.shareMusicStatus ?: true)
    }
    var selectedTheme by remember(privateUser?.chatTheme) {
        mutableStateOf(ChatThemeAccent.safeValueOf(privateUser?.chatTheme))
    }
    var copiedPin by remember { mutableStateOf(false) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .widthIn(max = 640.dp)
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        Text(
            text = "Profil & PIN BeriChat",
            style = MaterialTheme.typography.headlineMedium,
            color = MaterialTheme.colorScheme.primary
        )

        Card(
            shape = RoundedCornerShape(22.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(16.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                AvatarBadge(
                    name = nameInput.ifBlank { "B" },
                    colorKey = selectedTheme.name,
                    online = true,
                    musicPlaying = myPublicProfile?.musicPlaying ?: false,
                    size = 60.dp
                )
                Spacer(modifier = Modifier.width(14.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = nameInput.ifBlank { "Sobat Beri" },
                        style = MaterialTheme.typography.titleLarge
                    )
                    if (!privateUser?.phoneNumber.isNullOrBlank()) {
                        Text(
                            text = "HP: ${privateUser?.phoneNumber}",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    if (!privateUser?.beriPin.isNullOrBlank()) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                text = "PIN: ${privateUser?.beriPin}",
                                style = MaterialTheme.typography.labelLarge,
                                color = BerryPrimary,
                                fontWeight = FontWeight.Bold
                            )
                            IconButton(
                                onClick = {
                                    val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                                    cm.setPrimaryClip(ClipData.newPlainText("PIN BeriChat", privateUser?.beriPin))
                                    copiedPin = true
                                },
                                modifier = Modifier.size(28.dp)
                            ) {
                                Icon(
                                    imageVector = if (copiedPin) Icons.Rounded.CheckCircle else Icons.Rounded.ContentCopy,
                                    contentDescription = "Salin PIN",
                                    tint = BerryPrimary,
                                    modifier = Modifier.size(16.dp)
                                )
                            }
                        }
                    }
                }
            }
        }

        OutlinedTextField(
            value = nameInput,
            onValueChange = { if (it.length <= 60) nameInput = it },
            label = { Text("Nama Tampilan") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth()
        )

        OutlinedTextField(
            value = bioInput,
            onValueChange = { if (it.length <= 160) bioInput = it },
            label = { Text("Bio / Status Singkat") },
            maxLines = 2,
            modifier = Modifier.fillMaxWidth()
        )

        Text(
            text = "Tema Balon Chat Gratis",
            style = MaterialTheme.typography.titleSmall
        )
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            ChatThemeAccent.entries.forEach { accent ->
                val color = accentColorFor(accent.name)
                val isSelected = selectedTheme == accent
                Box(
                    modifier = Modifier
                        .size(44.dp)
                        .clip(CircleShape)
                        .background(color)
                        .then(
                            if (isSelected) {
                                Modifier.border(3.dp, MaterialTheme.colorScheme.onBackground, CircleShape)
                            } else {
                                Modifier
                            }
                        )
                        .clickable { selectedTheme = accent },
                    contentAlignment = Alignment.Center
                ) {
                    if (isSelected) {
                        Icon(
                            imageVector = Icons.Rounded.CheckCircle,
                            contentDescription = accent.label,
                            tint = Color.White,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }
            }
        }

        Card(
            shape = RoundedCornerShape(18.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
        ) {
            Column(modifier = Modifier.padding(14.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Notif Saat Mendengarkan Musik", style = MaterialTheme.typography.titleSmall)
                        Text(
                            "Munculkan notifikasi otomatis saat lagu diputar",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Switch(checked = notifyMusic, onCheckedChange = { notifyMusic = it })
                }
                Spacer(modifier = Modifier.height(10.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Bagikan Status Musik Live", style = MaterialTheme.typography.titleSmall)
                        Text(
                            "Tampilkan lagu yang diputar di profil BeriChat",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Switch(checked = shareMusic, onCheckedChange = { shareMusic = it })
                }
            }
        }

        Button(
            onClick = {
                onSaveProfile(nameInput, bioInput, notifyMusic, shareMusic, selectedTheme)
            },
            modifier = Modifier
                .fillMaxWidth()
                .height(50.dp)
                .testTag("save_profile_button")
        ) {
            Text("Simpan Perubahan")
        }

        OutlinedButton(
            onClick = {
                signOut(credentialManager, scope, onSignedOut)
            },
            modifier = Modifier
                .fillMaxWidth()
                .height(50.dp)
                .testTag("sign_out_button"),
            colors = ButtonDefaults.outlinedButtonColors(contentColor = MaterialTheme.colorScheme.error)
        ) {
            Icon(Icons.AutoMirrored.Rounded.Logout, contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(modifier = Modifier.width(8.dp))
            Text(stringResource(R.string.sign_out))
        }
        Spacer(modifier = Modifier.height(24.dp))
    }
}

@Composable
private fun AddByPinDialog(
    isSubmitting: Boolean,
    onDismiss: () -> Unit,
    onConfirmPin: (String) -> Unit
) {
    var pinInput by remember { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Add Teman via PIN") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = "Masukkan PIN BeriChat temanmu (contoh: BC8A4K9P) untuk saling menambahkan dan langsung mengobrol.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                OutlinedTextField(
                    value = pinInput,
                    onValueChange = { raw ->
                        if (raw.length <= 12) {
                            pinInput = raw.filter { it.isLetterOrDigit() }.uppercase()
                        }
                    },
                    label = { Text("PIN Teman") },
                    placeholder = { Text("BCXXXXXX") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Characters),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("add_pin_input")
                )
            }
        },
        confirmButton = {
            Button(
                onClick = { onConfirmPin(pinInput) },
                enabled = !isSubmitting && pinInput.length >= 6,
                modifier = Modifier.testTag("confirm_add_pin_button")
            ) {
                if (isSubmitting) {
                    CircularProgressIndicator(modifier = Modifier.size(16.dp), color = Color.White, strokeWidth = 2.dp)
                } else {
                    Text("Add & Chat")
                }
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Batal")
            }
        }
    )
}

@Composable
private fun CreateRoomDialog(
    otherProfiles: List<PublicProfile>,
    onDismiss: () -> Unit,
    onCreate: (name: String, desc: String, isPublic: Boolean, members: List<String>) -> Unit
) {
    var roomName by remember { mutableStateOf("") }
    var description by remember { mutableStateOf("") }
    var isPublic by remember { mutableStateOf(false) }
    var selectedUids by remember { mutableStateOf(setOf<String>()) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Buat Ruang Obrolan Baru") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = roomName,
                    onValueChange = { if (it.length <= 80) roomName = it },
                    label = { Text("Nama Grup / Obrolan") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = description,
                    onValueChange = { if (it.length <= 200) description = it },
                    label = { Text("Deskripsi Singkat") },
                    maxLines = 2,
                    modifier = Modifier.fillMaxWidth()
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text("Jadikan Ruang Publik", style = MaterialTheme.typography.bodyMedium)
                    Switch(checked = isPublic, onCheckedChange = { isPublic = it })
                }
                if (!isPublic && otherProfiles.isNotEmpty()) {
                    Text("Undang Teman:", style = MaterialTheme.typography.labelMedium)
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        items(otherProfiles, key = { it.userId }) { friend ->
                            val selected = friend.userId in selectedUids
                            FilterChip(
                                selected = selected,
                                onClick = {
                                    selectedUids = if (selected) {
                                        selectedUids - friend.userId
                                    } else {
                                        selectedUids + friend.userId
                                    }
                                },
                                label = { Text(friend.displayName) }
                            )
                        }
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    if (roomName.isNotBlank()) {
                        onCreate(roomName, description, isPublic, selectedUids.toList())
                    }
                },
                enabled = roomName.isNotBlank()
            ) {
                Text("Buat")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Batal")
            }
        }
    )
}
