package com.example.ui.screens

import android.Manifest
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.LocationOn
import androidx.compose.material.icons.rounded.MyLocation
import androidx.compose.material.icons.rounded.PersonAdd
import androidx.compose.material.icons.rounded.Radar
import androidx.compose.material.icons.rounded.Videocam
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.model.PublicProfile
import com.example.data.model.UiState
import com.example.location.NearbyLocationHelper
import com.example.ui.components.AvatarBadge
import com.example.ui.theme.BerryPrimary
import com.example.ui.theme.BerrySecondary
import com.example.ui.theme.BerryTertiary
import kotlinx.coroutines.launch

@Composable
fun NearbyUsersTabContent(
    currentUserId: String,
    myProfile: PublicProfile?,
    nearbyState: UiState<List<PublicProfile>>,
    friendUids: Set<String>,
    onUpdateNearbyLocation: (enabled: Boolean, approxLat: Double, approxLng: Double, cityLabel: String) -> Unit,
    onAddAndChat: (PublicProfile) -> Unit,
    onStartVideoCall: (PublicProfile) -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var hasLocationPerm by remember {
        mutableStateOf(NearbyLocationHelper.hasLocationPermission(context))
    }
    var isScanning by remember { mutableStateOf(false) }
    var scanMessage by remember { mutableStateOf<String?>(null) }

    fun performScan() {
        scope.launch {
            isScanning = true
            scanMessage = null
            val result = NearbyLocationHelper.getCoarseLocation(context)
            if (result != null) {
                onUpdateNearbyLocation(true, result.approxLat, result.approxLng, result.cityLabel)
                scanMessage = "Terdeteksi di ${result.cityLabel}"
            } else {
                scanMessage = "Lokasi perangkat belum tersedia. Pastikan GPS aktif pada handphone/emulator."
            }
            isScanning = false
        }
    }

    val locationLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        hasLocationPerm = granted
        if (granted) {
            performScan()
        } else {
            scanMessage = "Izin lokasi diperlukan untuk menemukan pengguna BeriChat terdekat."
        }
    }

    val rawNearby = (nearbyState as? UiState.Success)?.data.orEmpty()
        .filter { it.userId != currentUserId }

    val sortedNearby = remember(rawNearby, myProfile?.approxLat, myProfile?.approxLng, myProfile?.nearbyEnabled) {
        val myLat = myProfile?.approxLat ?: 0.0
        val myLng = myProfile?.approxLng ?: 0.0
        val hasMyCoords = myProfile?.nearbyEnabled == true && (myLat != 0.0 || myLng != 0.0)
        rawNearby.map { profile ->
            val distanceM = if (hasMyCoords && (profile.approxLat != 0.0 || profile.approxLng != 0.0)) {
                NearbyLocationHelper.haversineDistanceMeters(myLat, myLng, profile.approxLat, profile.approxLng)
            } else {
                null
            }
            profile to distanceM
        }.sortedBy { it.second ?: Double.MAX_VALUE }
    }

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
                text = "Pengguna Terdekat",
                style = MaterialTheme.typography.headlineMedium,
                color = MaterialTheme.colorScheme.primary
            )
            Text(
                text = "Temukan teman BeriChat di sekitarmu menggunakan lokasi perkiraan yang aman, lalu add atau video call gratis.",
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
                            colors = listOf(Color(0xFF065F46), Color(0xFF1E1B4B))
                        )
                    )
                    .padding(18.dp)
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(
                            modifier = Modifier
                                .size(44.dp)
                                .clip(CircleShape)
                                .background(Color.White.copy(alpha = 0.16f)),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Radar,
                                contentDescription = null,
                                tint = Color(0xFF6EE7B7),
                                modifier = Modifier.size(24.dp)
                            )
                        }
                        Spacer(modifier = Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = if (myProfile?.nearbyEnabled == true) {
                                    "RADAR TERDEKAT AKTIF"
                                } else {
                                    "RADAR TERDEKAT NONAKTIF"
                                },
                                style = MaterialTheme.typography.labelSmall,
                                color = Color(0xFFA7F3D0),
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = if (myProfile?.nearbyEnabled == true && myProfile.cityLabel.isNotBlank()) {
                                    "Lokasi: ${myProfile.cityLabel}"
                                } else {
                                    "Bagikan area perkiraan untuk lihat sekitar"
                                },
                                style = MaterialTheme.typography.titleMedium,
                                color = Color.White
                            )
                        }
                    }

                    if (scanMessage != null) {
                        Text(
                            text = scanMessage!!,
                            style = MaterialTheme.typography.bodySmall,
                            color = Color(0xFFD1FAE5)
                        )
                    }

                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        Button(
                            onClick = {
                                if (hasLocationPerm) {
                                    performScan()
                                } else {
                                    locationLauncher.launch(Manifest.permission.ACCESS_COARSE_LOCATION)
                                }
                            },
                            enabled = !isScanning,
                            colors = ButtonDefaults.buttonColors(
                                containerColor = BerryTertiary,
                                contentColor = Color.White
                            ),
                            modifier = Modifier.testTag("scan_nearby_button")
                        ) {
                            if (isScanning) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(16.dp),
                                    color = Color.White,
                                    strokeWidth = 2.dp
                                )
                            } else {
                                Icon(Icons.Rounded.MyLocation, contentDescription = null, modifier = Modifier.size(18.dp))
                            }
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(if (hasLocationPerm) "Pindai Terdekat" else "Izinkan Lokasi")
                        }

                        if (myProfile?.nearbyEnabled == true) {
                            OutlinedButton(
                                onClick = { onUpdateNearbyLocation(false, 0.0, 0.0, "") },
                                colors = ButtonDefaults.outlinedButtonColors(contentColor = Color.White)
                            ) {
                                Text("Sembunyikan")
                            }
                        }
                    }
                }
            }
        }

        item {
            Text(
                text = "Pengguna di Sekitarmu (${sortedNearby.size})",
                style = MaterialTheme.typography.titleMedium
            )
        }

        when (nearbyState) {
            is UiState.Loading -> {
                item {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(24.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        CircularProgressIndicator()
                    }
                }
            }
            is UiState.Error -> {
                item {
                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = MaterialTheme.colorScheme.errorContainer,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = nearbyState.message,
                            color = MaterialTheme.colorScheme.onErrorContainer,
                            modifier = Modifier.padding(14.dp)
                        )
                    }
                }
            }
            is UiState.Success -> {
                if (sortedNearby.isEmpty()) {
                    item {
                        Surface(
                            shape = RoundedCornerShape(20.dp),
                            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(
                                modifier = Modifier.padding(20.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.LocationOn,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(32.dp)
                                )
                                Text(
                                    text = "Belum ada pengguna terdekat lainnya",
                                    style = MaterialTheme.typography.titleSmall
                                )
                                Text(
                                    text = "Saat pengguna lain mengaktifkan Radar Terdekat di BeriChat, mereka akan muncul di sini.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                } else {
                    items(sortedNearby, key = { it.first.userId }) { (user, distanceMeters) ->
                        val isFriend = user.userId in friendUids
                        Card(
                            shape = RoundedCornerShape(20.dp),
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(14.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                AvatarBadge(
                                    name = user.displayName,
                                    colorKey = user.avatarColor,
                                    online = user.online,
                                    musicPlaying = user.musicPlaying,
                                    size = 52.dp
                                )
                                Spacer(modifier = Modifier.width(12.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = user.displayName,
                                        style = MaterialTheme.typography.titleMedium,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    val distLabel = distanceMeters?.let { NearbyLocationHelper.formatDistance(it) } ?: "Sekitar"
                                    val areaText = user.cityLabel.ifBlank { "Area BeriChat" }
                                    Text(
                                        text = "📍 $distLabel • $areaText",
                                        style = MaterialTheme.typography.labelMedium,
                                        color = BerryTertiary
                                    )
                                    if (user.beriPin.isNotBlank()) {
                                        Text(
                                            text = "PIN: ${user.beriPin}",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                    if (user.musicPlaying && user.musicTitle.isNotBlank()) {
                                        Text(
                                            text = "🎧 ${user.musicTitle}",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = BerrySecondary,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                }
                                IconButton(onClick = { onStartVideoCall(user) }) {
                                    Icon(
                                        imageVector = Icons.Rounded.Videocam,
                                        contentDescription = "Video Call",
                                        tint = BerryPrimary
                                    )
                                }
                                Button(
                                    onClick = { onAddAndChat(user) },
                                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                                    modifier = Modifier.testTag("add_nearby_${user.userId}")
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.PersonAdd,
                                        contentDescription = null,
                                        modifier = Modifier.size(16.dp)
                                    )
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Text(if (isFriend) "Chat" else "Add")
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
