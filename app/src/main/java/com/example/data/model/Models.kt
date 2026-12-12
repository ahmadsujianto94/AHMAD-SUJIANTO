package com.example.data.model

import androidx.annotation.Keep
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.ServerTimestamp

sealed interface UiState<out T> {
    data object Loading : UiState<Nothing>
    data class Success<T>(val data: T) : UiState<T>
    data class Error(val message: String) : UiState<Nothing>
}

enum class ChatThemeAccent(val label: String) {
    BERRY("Berry Crimson"),
    VIOLET("Electric Violet"),
    EMERALD("Mint Emerald"),
    CORAL("Sunset Coral");

    companion object {
        fun safeValueOf(raw: String?): ChatThemeAccent =
            entries.firstOrNull { it.name == raw } ?: BERRY
    }
}

@Keep
@IgnoreExtraProperties
data class PrivateUser(
    @DocumentId val id: String = "",
    val userId: String = "",
    val email: String = "",
    val phoneNumber: String = "",
    val beriPin: String = "",
    val displayName: String = "",
    val notifyOnMusic: Boolean = true,
    val shareMusicStatus: Boolean = true,
    val chatTheme: String = ChatThemeAccent.BERRY.name,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class PublicProfile(
    @DocumentId val id: String = "",
    val userId: String = "",
    val beriPin: String = "",
    val displayName: String = "",
    val bio: String = "",
    val avatarColor: String = "BERRY",
    val discoverable: Boolean = true,
    val online: Boolean = false,
    val nearbyEnabled: Boolean = false,
    val approxLat: Double = 0.0,
    val approxLng: Double = 0.0,
    val cityLabel: String = "",
    val musicPlaying: Boolean = false,
    val musicTitle: String = "",
    val musicArtist: String = "",
    val musicApp: String = "",
    @ServerTimestamp val musicUpdatedAt: Timestamp? = null,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class PinDirectoryEntry(
    @DocumentId val id: String = "",
    val beriPin: String = "",
    val userId: String = "",
    val displayName: String = "",
    val avatarColor: String = "BERRY",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class FriendEntry(
    @DocumentId val id: String = "",
    val friendUid: String = "",
    val friendPin: String = "",
    val friendName: String = "",
    val avatarColor: String = "BERRY",
    val addedVia: String = "PIN",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class ChatRoom(
    @DocumentId val id: String = "",
    val name: String = "",
    val description: String = "",
    val roomType: String = "LOUNGE", // DM, GROUP, LOUNGE
    val visibility: String = "PUBLIC", // PUBLIC, PRIVATE
    val ownerId: String = "",
    val memberUids: List<String> = emptyList(),
    val lastMessageText: String = "",
    val lastMessageSender: String = "",
    @ServerTimestamp val lastMessageAt: Timestamp? = null,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class ChatMessage(
    @DocumentId val id: String = "",
    val roomId: String = "",
    val senderId: String = "",
    val senderName: String = "",
    val text: String = "",
    val messageType: String = "TEXT", // TEXT, MUSIC_SHARE, STICKER, CALL_LOG
    val musicTitle: String? = null,
    val musicArtist: String? = null,
    val stickerCode: String? = null,
    val replyToId: String? = null,
    val replyToText: String? = null,
    val replyToSender: String? = null,
    val reactionHearts: Int = 0,
    val reactionLaughs: Int = 0,
    val reactionMusic: Int = 0,
    val roomVisibility: String = "PUBLIC",
    val memberUids: List<String> = emptyList(),
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class VideoCallSession(
    @DocumentId val id: String = "",
    val callerId: String = "",
    val callerName: String = "",
    val calleeId: String = "",
    val calleeName: String = "",
    val roomId: String = "",
    val status: String = "RINGING", // RINGING, ACTIVE, ENDED
    val callerVideoOn: Boolean = true,
    val callerMicOn: Boolean = true,
    val calleeVideoOn: Boolean = true,
    val calleeMicOn: Boolean = true,
    val participantUids: List<String> = emptyList(),
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)
