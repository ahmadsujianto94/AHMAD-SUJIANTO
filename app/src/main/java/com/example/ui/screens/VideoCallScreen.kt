package com.example.ui.screens

import android.Manifest
import android.content.pm.PackageManager
import android.util.Log
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.camera.core.CameraSelector
import androidx.camera.core.Preview
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CallEnd
import androidx.compose.material.icons.rounded.Cameraswitch
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.MicOff
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.Videocam
import androidx.compose.material.icons.rounded.VideocamOff
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.example.data.model.PublicProfile
import com.example.data.model.VideoCallSession
import com.example.music.DeviceMusicState
import com.example.ui.components.AvatarBadge
import com.example.ui.theme.BerryPrimary
import kotlinx.coroutines.delay

@Composable
fun VideoCallScreen(
    call: VideoCallSession,
    currentUserId: String,
    partnerProfile: PublicProfile?,
    deviceMusic: DeviceMusicState,
    onToggleMedia: (videoOn: Boolean, micOn: Boolean) -> Unit,
    onEndCall: (durationSeconds: Int) -> Unit
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current

    var hasCameraPerm by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) ==
                PackageManager.PERMISSION_GRANTED
        )
    }
    var hasAudioPerm by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) ==
                PackageManager.PERMISSION_GRANTED
        )
    }

    val permissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions()
    ) { result ->
        hasCameraPerm = result[Manifest.permission.CAMERA] == true
        hasAudioPerm = result[Manifest.permission.RECORD_AUDIO] == true
    }

    LaunchedEffect(Unit) {
        if (!hasCameraPerm || !hasAudioPerm) {
            permissionLauncher.launch(
                arrayOf(Manifest.permission.CAMERA, Manifest.permission.RECORD_AUDIO)
            )
        }
    }

    var localVideoOn by remember { mutableStateOf(true) }
    var localMicOn by remember { mutableStateOf(true) }
    var useFrontCamera by remember { mutableStateOf(true) }
    var elapsedSeconds by remember { mutableIntStateOf(0) }
    var cameraBindFailed by remember { mutableStateOf(false) }

    BackHandler {
        onEndCall(elapsedSeconds)
    }

    LaunchedEffect(call.status) {
        while (true) {
            delay(1000L)
            elapsedSeconds++
        }
    }

    val partnerName = if (call.callerId == currentUserId) call.calleeName else call.callerName
    val formattedTimer = remember(elapsedSeconds) {
        String.format("%02d:%02d", elapsedSeconds / 60, elapsedSeconds % 60)
    }

    val pulseTransition = rememberInfiniteTransition(label = "call_pulse")
    val pulseScale by pulseTransition.animateFloat(
        initialValue = 1f,
        targetValue = 1.14f,
        animationSpec = infiniteRepeatable(tween(900), RepeatMode.Reverse),
        label = "pulse"
    )

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    listOf(Color(0xFF1A0D18), Color(0xFF100814), Color(0xFF1F0C1C))
                )
            )
            .windowInsetsPadding(WindowInsets.safeDrawing)
    ) {
        // Remote stage / Main background
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(bottom = 120.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            Box(contentAlignment = Alignment.Center) {
                Box(
                    modifier = Modifier
                        .size(136.dp)
                        .scale(pulseScale)
                        .clip(CircleShape)
                        .background(BerryPrimary.copy(alpha = 0.2f))
                )
                AvatarBadge(
                    name = partnerName,
                    colorKey = partnerProfile?.avatarColor,
                    online = true,
                    musicPlaying = partnerProfile?.musicPlaying ?: false,
                    size = 104.dp
                )
            }
            Spacer(modifier = Modifier.height(18.dp))
            Text(
                text = partnerName,
                style = MaterialTheme.typography.headlineSmall,
                color = Color.White,
                fontWeight = FontWeight.Bold
            )
            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = when (call.status) {
                    "RINGING" -> "Memanggil • $formattedTimer"
                    "ACTIVE" -> "Terhubung • $formattedTimer"
                    else -> "Panggilan Berakhir"
                },
                style = MaterialTheme.typography.bodyMedium,
                color = Color(0xFFFFB4C2)
            )

            if (partnerProfile?.musicPlaying == true && partnerProfile.musicTitle.isNotBlank()) {
                Spacer(modifier = Modifier.height(12.dp))
                Surface(
                    shape = RoundedCornerShape(50),
                    color = Color.White.copy(alpha = 0.14f)
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.MusicNote,
                            contentDescription = null,
                            tint = Color(0xFFFFB4C2),
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = "Mendengarkan: ${partnerProfile.musicTitle}",
                            style = MaterialTheme.typography.labelMedium,
                            color = Color.White
                        )
                    }
                }
            }

            if (!hasCameraPerm || !hasAudioPerm) {
                Spacer(modifier = Modifier.height(18.dp))
                Button(
                    onClick = {
                        permissionLauncher.launch(
                            arrayOf(Manifest.permission.CAMERA, Manifest.permission.RECORD_AUDIO)
                        )
                    }
                ) {
                    Text("Izinkan Kamera & Mikrofon")
                }
            }
        }

        // Local CameraX Self-Preview PiP window
        Surface(
            modifier = Modifier
                .align(Alignment.TopEnd)
                .padding(16.dp)
                .size(width = 122.dp, height = 168.dp),
            shape = RoundedCornerShape(20.dp),
            color = Color(0xFF281826),
            shadowElevation = 8.dp
        ) {
            if (hasCameraPerm && localVideoOn && !cameraBindFailed) {
                val previewView = remember { PreviewView(context) }
                DisposableEffect(useFrontCamera, lifecycleOwner) {
                    val cameraProviderFuture = ProcessCameraProvider.getInstance(context)
                    val executor = ContextCompat.getMainExecutor(context)
                    var cameraProvider: ProcessCameraProvider? = null
                    cameraProviderFuture.addListener({
                        try {
                            cameraProvider = cameraProviderFuture.get()
                            val preview = Preview.Builder().build().also {
                                it.surfaceProvider = previewView.surfaceProvider
                            }
                            val selector = if (useFrontCamera) {
                                CameraSelector.DEFAULT_FRONT_CAMERA
                            } else {
                                CameraSelector.DEFAULT_BACK_CAMERA
                            }
                            cameraProvider?.unbindAll()
                            cameraProvider?.bindToLifecycle(lifecycleOwner, selector, preview)
                            cameraBindFailed = false
                        } catch (e: Exception) {
                            Log.w("VideoCall", "CameraX bind failed", e)
                            cameraBindFailed = true
                        }
                    }, executor)

                    onDispose {
                        try {
                            cameraProvider?.unbindAll()
                        } catch (_: Exception) {
                        }
                    }
                }

                AndroidView(
                    factory = { previewView },
                    modifier = Modifier.fillMaxSize()
                )
            } else {
                Box(
                    modifier = Modifier.fillMaxSize(),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Rounded.VideocamOff,
                        contentDescription = "Kamera mati",
                        tint = Color.White.copy(alpha = 0.6f),
                        modifier = Modifier.size(32.dp)
                    )
                }
            }
        }

        // Own Music Status Pill
        if (deviceMusic.isPlaying && deviceMusic.title.isNotBlank()) {
            Surface(
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .padding(16.dp),
                shape = RoundedCornerShape(16.dp),
                color = Color.Black.copy(alpha = 0.45f)
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = Icons.Rounded.MusicNote,
                        contentDescription = null,
                        tint = Color(0xFFFFB4C2),
                        modifier = Modifier.size(14.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = deviceMusic.title,
                        style = MaterialTheme.typography.labelSmall,
                        color = Color.White
                    )
                }
            }
        }

        // Bottom Floating Control Dock
        Surface(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .padding(horizontal = 24.dp, vertical = 24.dp),
            shape = RoundedCornerShape(32.dp),
            color = Color(0xFF281624).copy(alpha = 0.92f)
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 12.dp),
                horizontalArrangement = Arrangement.SpaceEvenly,
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(
                    onClick = {
                        localMicOn = !localMicOn
                        onToggleMedia(localVideoOn, localMicOn)
                    },
                    modifier = Modifier
                        .size(52.dp)
                        .clip(CircleShape)
                        .background(if (localMicOn) Color.White.copy(alpha = 0.14f) else BerryPrimary)
                ) {
                    Icon(
                        imageVector = if (localMicOn) Icons.Rounded.Mic else Icons.Rounded.MicOff,
                        contentDescription = "Mikrofon",
                        tint = Color.White
                    )
                }

                IconButton(
                    onClick = {
                        localVideoOn = !localVideoOn
                        onToggleMedia(localVideoOn, localMicOn)
                    },
                    modifier = Modifier
                        .size(52.dp)
                        .clip(CircleShape)
                        .background(if (localVideoOn) Color.White.copy(alpha = 0.14f) else BerryPrimary)
                ) {
                    Icon(
                        imageVector = if (localVideoOn) Icons.Rounded.Videocam else Icons.Rounded.VideocamOff,
                        contentDescription = "Kamera",
                        tint = Color.White
                    )
                }

                IconButton(
                    onClick = { useFrontCamera = !useFrontCamera },
                    modifier = Modifier
                        .size(52.dp)
                        .clip(CircleShape)
                        .background(Color.White.copy(alpha = 0.14f))
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Cameraswitch,
                        contentDescription = "Putar Kamera",
                        tint = Color.White
                    )
                }

                IconButton(
                    onClick = { onEndCall(elapsedSeconds) },
                    modifier = Modifier
                        .size(56.dp)
                        .clip(CircleShape)
                        .background(Color(0xFFDC2626))
                        .testTag("end_call_button")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.CallEnd,
                        contentDescription = "Akhiri Video Call",
                        tint = Color.White
                    )
                }
            }
        }
    }
}
