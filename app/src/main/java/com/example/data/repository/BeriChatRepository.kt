package com.example.data.repository

import android.content.Context
import com.example.R
import com.example.data.model.ChatMessage
import com.example.data.model.ChatRoom
import com.example.data.model.ChatThemeAccent
import com.example.data.model.FriendEntry
import com.example.data.model.PinDirectoryEntry
import com.example.data.model.PrivateUser
import com.example.data.model.PublicProfile
import com.example.data.model.VideoCallSession
import com.google.firebase.Firebase
import com.google.firebase.Timestamp
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.FirebaseUser
import com.google.firebase.auth.auth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await
import java.security.MessageDigest

class BeriChatRepository(
    private val db: FirebaseFirestore,
    private val auth: FirebaseAuth = Firebase.auth
) {
    constructor(context: Context) : this(
        FirebaseFirestore.getInstance(
            context.applicationContext.getString(R.string.firestore_database_id)
        )
    )

    private fun requireUserId(): String {
        return auth.currentUser?.uid
            ?: throw IllegalStateException("Pengguna harus masuk terlebih dahulu.")
    }

    suspend fun ensureUserInitialized(user: FirebaseUser): Result<Unit> {
        val uid = user.uid
        val displayName = (user.displayName?.takeIf { it.isNotBlank() } ?: "Sobat Beri")
            .take(60)
        val email = (user.email ?: "").take(200)
        return try {
            val privateRef = db.collection("users").document(uid)
            val privateSnap = privateRef.get().await()
            if (!privateSnap.exists()) {
                privateRef.set(
                    mapOf(
                        "userId" to uid,
                        "email" to email,
                        "phoneNumber" to "",
                        "beriPin" to "",
                        "displayName" to displayName,
                        "notifyOnMusic" to true,
                        "shareMusicStatus" to true,
                        "chatTheme" to ChatThemeAccent.BERRY.name,
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            }

            val publicRef = db.collection("public_profiles").document(uid)
            val publicSnap = publicRef.get().await()
            if (!publicSnap.exists()) {
                publicRef.set(
                    mapOf(
                        "userId" to uid,
                        "beriPin" to "",
                        "displayName" to displayName,
                        "bio" to "Aktif di BeriChat ✨",
                        "avatarColor" to "BERRY",
                        "discoverable" to true,
                        "online" to true,
                        "nearbyEnabled" to false,
                        "approxLat" to 0.0,
                        "approxLng" to 0.0,
                        "cityLabel" to "",
                        "musicPlaying" to false,
                        "musicTitle" to "",
                        "musicArtist" to "",
                        "musicApp" to "",
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            } else {
                publicRef.update(
                    mapOf(
                        "online" to true,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            }

            ensureDefaultLounges(uid)
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, "users/$uid")
            Result.failure(e)
        }
    }

    suspend fun registerPhoneAndGeneratePin(
        phoneNumber: String,
        displayNameOverride: String? = null
    ): Result<String> {
        val uid = auth.currentUser?.uid
        var path = "users/${uid ?: "unauthenticated"}"
        return try {
            val activeUid = requireUserId()
            val cleanedPhone = phoneNumber.filter { it.isDigit() || it == '+' }.take(24)
            require(cleanedPhone.count { it.isDigit() } >= 8) {
                "Masukkan nomor handphone yang valid (minimal 8 digit)."
            }

            val privateRef = db.collection("users").document(activeUid)
            val privateSnap = privateRef.get().await()
            val existingUser = privateSnap.toObject(PrivateUser::class.java)
            val finalName = (displayNameOverride?.trim()?.takeIf { it.isNotEmpty() }
                ?: existingUser?.displayName?.takeIf { it.isNotBlank() }
                ?: auth.currentUser?.displayName?.takeIf { it.isNotBlank() }
                ?: "Sobat Beri").take(60)

            var pin = existingUser?.beriPin?.takeIf { it.length in 6..12 } ?: ""
            if (pin.isEmpty()) {
                pin = findAvailablePin(activeUid, cleanedPhone)
            }

            privateRef.update(
                mapOf(
                    "phoneNumber" to cleanedPhone,
                    "beriPin" to pin,
                    "displayName" to finalName,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()

            val publicRef = db.collection("public_profiles").document(activeUid)
            publicRef.update(
                mapOf(
                    "beriPin" to pin,
                    "displayName" to finalName,
                    "online" to true,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()

            path = "pin_directory/$pin"
            val pinRef = db.collection("pin_directory").document(pin)
            val pinSnap = pinRef.get().await()
            val avatarColor = existingUser?.chatTheme ?: "BERRY"
            if (!pinSnap.exists()) {
                pinRef.set(
                    mapOf(
                        "beriPin" to pin,
                        "userId" to activeUid,
                        "displayName" to finalName,
                        "avatarColor" to avatarColor,
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            } else {
                val entry = pinSnap.toObject(PinDirectoryEntry::class.java)
                if (entry?.userId == activeUid) {
                    pinRef.update(
                        mapOf(
                            "displayName" to finalName,
                            "avatarColor" to avatarColor,
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                    ).await()
                }
            }

            Result.success(pin)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    private suspend fun findAvailablePin(uid: String, phone: String): String {
        val alphabet = "ABCDEFGHJKLMNPQRSTUVWXYZ23456789"
        for (attempt in 0..4) {
            val seed = "$uid:$phone:$attempt"
            val digest = MessageDigest.getInstance("SHA-256").digest(seed.toByteArray())
            val suffix = (0 until 6).joinToString("") { idx ->
                val unsigned = digest[idx].toInt() and 0xFF
                alphabet[unsigned % alphabet.length].toString()
            }
            val candidate = "BC$suffix"
            val snap = db.collection("pin_directory").document(candidate).get().await()
            if (!snap.exists() || snap.getString("userId") == uid) {
                return candidate
            }
        }
        return "BC" + uid.filter { it.isLetterOrDigit() }.uppercase().take(6).padEnd(6, '7')
    }

    suspend fun addFriendByPin(
        pinInput: String,
        myDisplayName: String
    ): Result<Pair<PublicProfile, ChatRoom>> {
        val normalizedPin = pinInput.trim().uppercase()
        var path = "pin_directory/$normalizedPin"
        return try {
            val activeUid = requireUserId()
            require(normalizedPin.length in 6..12 && normalizedPin.all { it.isLetterOrDigit() }) {
                "Format PIN tidak valid (6-12 karakter huruf/angka)."
            }

            val pinSnap = db.collection("pin_directory").document(normalizedPin).get().await()
            val entry = pinSnap.toObject(PinDirectoryEntry::class.java)
                ?: return Result.failure(IllegalArgumentException("PIN \"$normalizedPin\" tidak ditemukan."))

            if (entry.userId == activeUid) {
                return Result.failure(IllegalArgumentException("Itu adalah PIN BeriChat milikmu sendiri!"))
            }

            path = "public_profiles/${entry.userId}"
            val profileSnap = db.collection("public_profiles").document(entry.userId).get().await()
            val partner = profileSnap.toObject(PublicProfile::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                ?: PublicProfile(
                    userId = entry.userId,
                    beriPin = entry.beriPin,
                    displayName = entry.displayName,
                    avatarColor = entry.avatarColor
                )

            saveFriendRecord(activeUid, partner, "PIN")
            val room = createOrOpenDirectRoom(partner, myDisplayName).getOrThrow()
            Result.success(partner to room)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    suspend fun addFriendFromNearby(
        partner: PublicProfile,
        myDisplayName: String
    ): Result<ChatRoom> {
        var path = "users/${auth.currentUser?.uid ?: "unauthenticated"}/friends/${partner.userId}"
        return try {
            val activeUid = requireUserId()
            require(partner.userId != activeUid) { "Tidak dapat menambahkan diri sendiri." }
            saveFriendRecord(activeUid, partner, "NEARBY")
            val room = createOrOpenDirectRoom(partner, myDisplayName).getOrThrow()
            Result.success(room)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    private suspend fun saveFriendRecord(uid: String, partner: PublicProfile, addedVia: String) {
        val friendRef = db.collection("users").document(uid)
            .collection("friends").document(partner.userId)
        val snap = friendRef.get().await()
        val safeName = partner.displayName.trim().take(60).ifEmpty { "Sobat Beri" }
        val safeColor = partner.avatarColor.trim().take(20).ifEmpty { "BERRY" }
        if (!snap.exists()) {
            friendRef.set(
                mapOf(
                    "friendUid" to partner.userId,
                    "friendPin" to partner.beriPin.take(12),
                    "friendName" to safeName,
                    "avatarColor" to safeColor,
                    "addedVia" to addedVia,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
        } else {
            friendRef.update(
                mapOf(
                    "friendPin" to partner.beriPin.take(12),
                    "friendName" to safeName,
                    "avatarColor" to safeColor,
                    "addedVia" to addedVia,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
        }
    }

    suspend fun updateNearbyLocation(
        enabled: Boolean,
        approxLat: Double,
        approxLng: Double,
        cityLabel: String
    ): Result<Unit> {
        val uid = auth.currentUser?.uid
        val path = "public_profiles/${uid ?: "unauthenticated"}"
        return try {
            val activeUid = requireUserId()
            db.collection("public_profiles").document(activeUid).update(
                mapOf(
                    "online" to true,
                    "nearbyEnabled" to enabled,
                    "approxLat" to approxLat.coerceIn(-90.0, 90.0),
                    "approxLng" to approxLng.coerceIn(-180.0, 180.0),
                    "cityLabel" to cityLabel.trim().take(80),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    private suspend fun ensureDefaultLounges(uid: String) {
        val defaults = listOf(
            Triple(
                "berichat_lounge",
                "Lounge BeriChat 🍓",
                "Ruang obrolan gratis untuk semua pengguna BeriChat!"
            ),
            Triple(
                "berichat_music_club",
                "Klub Musik & Chill 🎧",
                "Bagikan lagu yang sedang kamu putar di handphone!"
            )
        )
        for ((roomId, name, desc) in defaults) {
            val roomRef = db.collection("rooms").document(roomId)
            val snap = roomRef.get().await()
            if (!snap.exists()) {
                roomRef.set(
                    mapOf(
                        "name" to name,
                        "description" to desc,
                        "roomType" to "LOUNGE",
                        "visibility" to "PUBLIC",
                        "ownerId" to uid,
                        "memberUids" to listOf(uid),
                        "lastMessageText" to "Selamat datang di $name",
                        "lastMessageSender" to "BeriChat",
                        "lastMessageAt" to FieldValue.serverTimestamp(),
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            }
        }
    }

    fun observePrivateUser(uid: String): Flow<PrivateUser?> = flow {
        require(uid.isNotBlank())
        val path = "users/$uid"
        emitAll(
            db.collection("users").document(uid)
                .snapshots()
                .map { it.toObject(PrivateUser::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE) }
                .catch { error -> logFlowError(error, OperationType.GET, path, uid) }
        )
    }

    fun observeMyFriends(uid: String): Flow<List<FriendEntry>> = flow {
        require(uid.isNotBlank())
        val path = "users/$uid/friends"
        emitAll(
            db.collection("users").document(uid).collection("friends")
                .snapshots()
                .map { snap ->
                    snap.toObjects(FriendEntry::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                }
                .catch { error -> logFlowError(error, OperationType.LIST, path, uid) }
        )
    }

    fun observePublicProfiles(): Flow<List<PublicProfile>> = flow {
        val uid = requireUserId()
        val path = "public_profiles"
        emitAll(
            db.collection("public_profiles")
                .whereEqualTo("discoverable", true)
                .snapshots()
                .map { snap ->
                    snap.toObjects(PublicProfile::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                }
                .catch { error -> logFlowError(error, OperationType.LIST, path, uid) }
        )
    }

    fun observeNearbyProfiles(): Flow<List<PublicProfile>> = flow {
        val uid = requireUserId()
        val path = "public_profiles"
        emitAll(
            db.collection("public_profiles")
                .whereEqualTo("nearbyEnabled", true)
                .snapshots()
                .map { snap ->
                    snap.toObjects(PublicProfile::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                }
                .catch { error -> logFlowError(error, OperationType.LIST, path, uid) }
        )
    }

    fun observePrivateRooms(uid: String): Flow<List<ChatRoom>> = flow {
        require(uid.isNotBlank())
        val path = "rooms"
        emitAll(
            db.collection("rooms")
                .whereArrayContains("memberUids", uid)
                .snapshots()
                .map { snap ->
                    snap.toObjects(ChatRoom::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                }
                .catch { error -> logFlowError(error, OperationType.LIST, path, uid) }
        )
    }

    fun observePublicRooms(): Flow<List<ChatRoom>> = flow {
        val uid = requireUserId()
        val path = "rooms"
        emitAll(
            db.collection("rooms")
                .whereEqualTo("visibility", "PUBLIC")
                .snapshots()
                .map { snap ->
                    snap.toObjects(ChatRoom::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                }
                .catch { error -> logFlowError(error, OperationType.LIST, path, uid) }
        )
    }

    fun observeMessages(room: ChatRoom, uid: String): Flow<List<ChatMessage>> = flow {
        require(uid.isNotBlank())
        require(room.id.isNotBlank())
        val path = "rooms/${room.id}/messages"
        val query = if (room.visibility == "PUBLIC") {
            db.collection("rooms").document(room.id).collection("messages")
                .whereEqualTo("roomVisibility", "PUBLIC")
        } else {
            db.collection("rooms").document(room.id).collection("messages")
                .whereArrayContains("memberUids", uid)
        }
        emitAll(
            query.snapshots()
                .map { snap ->
                    snap.toObjects(ChatMessage::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        .sortedBy { it.createdAt ?: Timestamp(0, 0) }
                }
                .catch { error -> logFlowError(error, OperationType.LIST, path, uid) }
        )
    }

    fun observeMyCalls(uid: String): Flow<List<VideoCallSession>> = flow {
        require(uid.isNotBlank())
        val path = "calls"
        emitAll(
            db.collection("calls")
                .whereArrayContains("participantUids", uid)
                .snapshots()
                .map { snap ->
                    snap.toObjects(VideoCallSession::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                }
                .catch { error -> logFlowError(error, OperationType.LIST, path, uid) }
        )
    }

    suspend fun updatePrivateSettings(
        displayName: String? = null,
        notifyOnMusic: Boolean? = null,
        shareMusicStatus: Boolean? = null,
        chatTheme: ChatThemeAccent? = null
    ): Result<Unit> {
        val uid = auth.currentUser?.uid
        val path = "users/${uid ?: "unauthenticated"}"
        return try {
            val activeUid = requireUserId()
            val updates = mutableMapOf<String, Any>("updatedAt" to FieldValue.serverTimestamp())
            displayName?.let {
                val safe = it.trim().take(60)
                require(safe.isNotEmpty()) { "Nama tidak boleh kosong" }
                updates["displayName"] = safe
            }
            notifyOnMusic?.let { updates["notifyOnMusic"] = it }
            shareMusicStatus?.let { updates["shareMusicStatus"] = it }
            chatTheme?.let { updates["chatTheme"] = it.name }
            db.collection("users").document(activeUid).update(updates).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun updatePublicProfileInfo(
        displayName: String,
        bio: String,
        avatarColor: String,
        discoverable: Boolean,
        beriPin: String? = null
    ): Result<Unit> {
        val uid = auth.currentUser?.uid
        val path = "public_profiles/${uid ?: "unauthenticated"}"
        return try {
            val activeUid = requireUserId()
            val safeName = displayName.trim().take(60).ifEmpty { "Sobat Beri" }
            val safeBio = bio.trim().take(160)
            val safeColor = avatarColor.trim().take(20).ifEmpty { "BERRY" }
            val updates = mutableMapOf<String, Any>(
                "displayName" to safeName,
                "bio" to safeBio,
                "avatarColor" to safeColor,
                "discoverable" to discoverable,
                "online" to true,
                "updatedAt" to FieldValue.serverTimestamp()
            )
            beriPin?.takeIf { it.isNotBlank() }?.let { updates["beriPin"] = it }
            db.collection("public_profiles").document(activeUid).update(updates).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun updateMusicStatus(
        isPlaying: Boolean,
        title: String,
        artist: String,
        appName: String
    ): Result<Unit> {
        val uid = auth.currentUser?.uid
        val path = "public_profiles/${uid ?: "unauthenticated"}"
        return try {
            val activeUid = requireUserId()
            db.collection("public_profiles").document(activeUid).update(
                mapOf(
                    "online" to true,
                    "musicPlaying" to isPlaying,
                    "musicTitle" to title.trim().take(120),
                    "musicArtist" to artist.trim().take(120),
                    "musicApp" to appName.trim().take(60),
                    "musicUpdatedAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun createOrOpenDirectRoom(
        partner: PublicProfile,
        myDisplayName: String
    ): Result<ChatRoom> {
        var path = "rooms"
        return try {
            val activeUid = requireUserId()
            val sortedIds = listOf(activeUid, partner.userId).sorted()
            val roomId = "dm_${sortedIds[0].take(20)}_${sortedIds[1].take(20)}"
            path = "rooms/$roomId"
            val roomRef = db.collection("rooms").document(roomId)
            val snap = roomRef.get().await()
            if (snap.exists()) {
                val existing = snap.toObject(ChatRoom::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                    ?: throw IllegalStateException("Gagal membaca ruang obrolan")
                Result.success(existing)
            } else {
                val safeName = partner.displayName.trim().take(80).ifEmpty { "Obrolan BeriChat" }
                val payload = mapOf(
                    "name" to safeName,
                    "description" to "Chat pribadi bersama $myDisplayName & $safeName".take(200),
                    "roomType" to "DM",
                    "visibility" to "PRIVATE",
                    "ownerId" to activeUid,
                    "memberUids" to sortedIds,
                    "lastMessageText" to "Mulai obrolan gratis!",
                    "lastMessageSender" to myDisplayName.take(60).ifEmpty { "Sobat Beri" },
                    "lastMessageAt" to FieldValue.serverTimestamp(),
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
                roomRef.set(payload).await()
                val created = roomRef.get().await()
                    .toObject(ChatRoom::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                    ?: ChatRoom(
                        id = roomId,
                        name = safeName,
                        roomType = "DM",
                        visibility = "PRIVATE",
                        ownerId = activeUid,
                        memberUids = sortedIds
                    )
                Result.success(created)
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    suspend fun createCustomRoom(
        name: String,
        description: String,
        isPublic: Boolean,
        extraMemberUids: List<String>,
        ownerName: String
    ): Result<ChatRoom> {
        var path = "rooms"
        return try {
            val activeUid = requireUserId()
            val docRef = db.collection("rooms").document()
            path = docRef.path
            val safeName = name.trim().take(80)
            require(safeName.isNotEmpty()) { "Nama grup tidak boleh kosong" }
            val members = (listOf(activeUid) + extraMemberUids).distinct().take(20)
            val visibility = if (isPublic) "PUBLIC" else "PRIVATE"
            val roomType = if (isPublic) "LOUNGE" else "GROUP"
            val payload = mapOf(
                "name" to safeName,
                "description" to description.trim().take(200),
                "roomType" to roomType,
                "visibility" to visibility,
                "ownerId" to activeUid,
                "memberUids" to members,
                "lastMessageText" to "Grup dibuat oleh $ownerName".take(300),
                "lastMessageSender" to ownerName.trim().take(60).ifEmpty { "BeriChat" },
                "lastMessageAt" to FieldValue.serverTimestamp(),
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            docRef.set(payload).await()
            val created = docRef.get().await()
                .toObject(ChatRoom::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                ?: ChatRoom(
                    id = docRef.id,
                    name = safeName,
                    description = description.trim().take(200),
                    roomType = roomType,
                    visibility = visibility,
                    ownerId = activeUid,
                    memberUids = members
                )
            Result.success(created)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    suspend fun sendMessage(
        room: ChatRoom,
        senderName: String,
        text: String,
        messageType: String = "TEXT",
        musicTitle: String? = null,
        musicArtist: String? = null,
        stickerCode: String? = null,
        replyTo: ChatMessage? = null
    ): Result<Unit> {
        var path = "rooms/${room.id}/messages"
        return try {
            val activeUid = requireUserId()
            val safeSender = senderName.trim().take(60).ifEmpty { "Sobat Beri" }
            val safeText = text.trim().take(1000)
            val members = (room.memberUids + activeUid).distinct().take(20)
            val msgRef = db.collection("rooms").document(room.id).collection("messages").document()
            path = msgRef.path
            val payload = mapOf(
                "roomId" to room.id,
                "senderId" to activeUid,
                "senderName" to safeSender,
                "text" to safeText,
                "messageType" to messageType,
                "musicTitle" to musicTitle?.trim()?.take(120),
                "musicArtist" to musicArtist?.trim()?.take(120),
                "stickerCode" to stickerCode?.trim()?.take(40),
                "replyToId" to replyTo?.id?.take(128),
                "replyToText" to replyTo?.text?.take(200),
                "replyToSender" to replyTo?.senderName?.take(60),
                "reactionHearts" to 0,
                "reactionLaughs" to 0,
                "reactionMusic" to 0,
                "roomVisibility" to room.visibility,
                "memberUids" to members,
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            ).filterValues { it != null } as Map<String, Any>

            msgRef.set(payload).await()

            val previewText = when (messageType) {
                "MUSIC_SHARE" -> "🎵 Sedang mendengarkan: ${musicTitle ?: safeText}"
                "STICKER" -> "✨ Mengirim stiker ${stickerCode ?: ""}"
                "CALL_LOG" -> "📹 $safeText"
                else -> safeText
            }.take(300)

            db.collection("rooms").document(room.id).update(
                mapOf(
                    "lastMessageText" to previewText,
                    "lastMessageSender" to safeSender,
                    "lastMessageAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    suspend fun reactToMessage(roomId: String, messageId: String, field: String): Result<Unit> {
        val path = "rooms/$roomId/messages/$messageId"
        return try {
            requireUserId()
            require(field in setOf("reactionHearts", "reactionLaughs", "reactionMusic"))
            db.collection("rooms").document(roomId)
                .collection("messages").document(messageId)
                .update(
                    mapOf(
                        field to FieldValue.increment(1),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun startVideoCall(
        room: ChatRoom,
        callerName: String,
        calleeId: String,
        calleeName: String
    ): Result<VideoCallSession> {
        var path = "calls"
        return try {
            val activeUid = requireUserId()
            val callRef = db.collection("calls").document()
            path = callRef.path
            val targetId = calleeId.ifBlank { activeUid }
            val participants = listOf(activeUid, targetId).distinct().take(2)
            val payload = mapOf(
                "callerId" to activeUid,
                "callerName" to callerName.trim().take(60).ifEmpty { "Sobat Beri" },
                "calleeId" to targetId,
                "calleeName" to calleeName.trim().take(60).ifEmpty { room.name.take(60) },
                "roomId" to room.id,
                "status" to "RINGING",
                "callerVideoOn" to true,
                "callerMicOn" to true,
                "calleeVideoOn" to true,
                "calleeMicOn" to true,
                "participantUids" to participants,
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            callRef.set(payload).await()
            val session = callRef.get().await()
                .toObject(VideoCallSession::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                ?: VideoCallSession(
                    id = callRef.id,
                    callerId = activeUid,
                    callerName = callerName,
                    calleeId = targetId,
                    calleeName = calleeName,
                    roomId = room.id,
                    status = "RINGING",
                    participantUids = participants
                )
            Result.success(session)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    suspend fun updateCallStatus(callId: String, status: String): Result<Unit> {
        val path = "calls/$callId"
        return try {
            requireUserId()
            require(status in setOf("RINGING", "ACTIVE", "ENDED"))
            db.collection("calls").document(callId).update(
                mapOf(
                    "status" to status,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun toggleCallMedia(
        callId: String,
        isCaller: Boolean,
        videoOn: Boolean,
        micOn: Boolean
    ): Result<Unit> {
        val path = "calls/$callId"
        return try {
            requireUserId()
            val updates = if (isCaller) {
                mapOf(
                    "callerVideoOn" to videoOn,
                    "callerMicOn" to micOn,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            } else {
                mapOf(
                    "calleeVideoOn" to videoOn,
                    "calleeMicOn" to micOn,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            }
            db.collection("calls").document(callId).update(updates).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    private fun logFlowError(error: Throwable, op: OperationType, path: String, uid: String): Nothing {
        val firestoreError = generateSequence(error) { it.cause }
            .filterIsInstance<FirebaseFirestoreException>()
            .firstOrNull()
        if (firestoreError == null && error is CancellationException) throw error
        val exceptionToLog = firestoreError ?: (error as? Exception)
        if (exceptionToLog != null && auth.currentUser?.uid == uid) {
            handleFirestoreError(exceptionToLog, op, path)
        }
        throw error
    }
}
