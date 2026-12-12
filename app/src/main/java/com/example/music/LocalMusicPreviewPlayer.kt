package com.example.music

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import android.media.MediaMetadata
import android.media.session.MediaSession
import android.media.session.PlaybackState
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlin.math.PI
import kotlin.math.sin

data class DemoTrack(
    val id: String,
    val title: String,
    val artist: String,
    val baseFreqHz: Double
)

object LocalMusicPreviewPlayer {
    val sampleTracks = listOf(
        DemoTrack("track_1", "Senja Beri (Lo-Fi)", "BeriChat Studio", 261.63),
        DemoTrack("track_2", "Kopi & Hujan", "Nadia & Raka", 293.66),
        DemoTrack("track_3", "Lampu Jakarta", "Indie Malam", 329.63),
        DemoTrack("track_4", "Nada Bahagia", "Sora Acoustic", 392.00)
    )

    private var playJob: Job? = null
    private var mediaSession: MediaSession? = null
    private var currentTrackId: String? = null

    fun playTrack(context: Context, track: DemoTrack) {
        stop(context, clearBus = false)
        currentTrackId = track.id

        val appCtx = context.applicationContext
        val session = MediaSession(appCtx, "BeriChatLocalPlayer").apply {
            setMetadata(
                MediaMetadata.Builder()
                    .putString(MediaMetadata.METADATA_KEY_TITLE, track.title)
                    .putString(MediaMetadata.METADATA_KEY_ARTIST, track.artist)
                    .putString(MediaMetadata.METADATA_KEY_ALBUM, "BeriChat Musik")
                    .build()
            )
            setPlaybackState(
                PlaybackState.Builder()
                    .setState(PlaybackState.STATE_PLAYING, 0L, 1.0f)
                    .build()
            )
            isActive = true
        }
        mediaSession = session

        MusicMonitorBus.update(
            DeviceMusicState(
                isPlaying = true,
                title = track.title,
                artist = track.artist,
                appName = "BeriChat Music",
                fromExternalPlayer = false,
                updatedAtMillis = System.currentTimeMillis()
            )
        )
        MusicNotificationHelper.showUserListeningNotification(
            context = appCtx,
            title = track.title,
            artist = track.artist,
            appName = "BeriChat Music"
        )

        playJob = CoroutineScope(Dispatchers.IO).launch {
            val sampleRate = 22050
            val bufferSize = AudioTrack.getMinBufferSize(
                sampleRate,
                AudioFormat.CHANNEL_OUT_MONO,
                AudioFormat.ENCODING_PCM_16BIT
            ).coerceAtLeast(2048)

            val audioTrack = try {
                AudioTrack.Builder()
                    .setAudioAttributes(
                        AudioAttributes.Builder()
                            .setUsage(AudioAttributes.USAGE_MEDIA)
                            .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
                            .build()
                    )
                    .setAudioFormat(
                        AudioFormat.Builder()
                            .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                            .setSampleRate(sampleRate)
                            .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                            .build()
                    )
                    .setBufferSizeInBytes(bufferSize)
                    .setTransferMode(AudioTrack.MODE_STREAM)
                    .build()
            } catch (_: Exception) {
                null
            }

            if (audioTrack != null) {
                try {
                    audioTrack.play()
                    val chunkSamples = 1024
                    val pcm = ShortArray(chunkSamples)
                    var sampleIndex = 0L
                    val chordRatios = doubleArrayOf(1.0, 1.25, 1.5, 1.875)
                    while (isActive) {
                        val chordStep = ((sampleIndex / sampleRate) % 4).toInt()
                        val freq = track.baseFreqHz * chordRatios[chordStep]
                        for (i in 0 until chunkSamples) {
                            val t = (sampleIndex + i).toDouble() / sampleRate
                            val envelope = 0.65 + 0.35 * sin(2.0 * PI * 1.5 * t)
                            val wave = (0.55 * sin(2.0 * PI * freq * t) +
                                0.3 * sin(2.0 * PI * (freq * 1.5) * t)) * envelope
                            pcm[i] = (wave * 3200).toInt().toShort()
                        }
                        audioTrack.write(pcm, 0, chunkSamples)
                        sampleIndex += chunkSamples
                    }
                } catch (_: Exception) {
                } finally {
                    try {
                        audioTrack.stop()
                        audioTrack.release()
                    } catch (_: Exception) {
                    }
                }
            }
        }
    }

    fun stop(context: Context, clearBus: Boolean = true) {
        playJob?.cancel()
        playJob = null
        currentTrackId = null
        mediaSession?.apply {
            try {
                isActive = false
                release()
            } catch (_: Exception) {
            }
        }
        mediaSession = null
        if (clearBus) {
            val current = MusicMonitorBus.state.value
            if (!current.fromExternalPlayer) {
                MusicMonitorBus.clear()
                MusicNotificationHelper.cancelUserListeningNotification(context.applicationContext)
            }
        }
    }

    fun isTrackPlaying(trackId: String): Boolean {
        return currentTrackId == trackId && MusicMonitorBus.state.value.isPlaying
    }
}
