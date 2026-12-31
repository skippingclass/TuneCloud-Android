package com.tunecloud.app.player

import android.app.PendingIntent
import android.content.Intent
import android.os.Bundle
import androidx.annotation.OptIn
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.exoplayer.upstream.DefaultLoadErrorHandlingPolicy
import androidx.media3.extractor.DefaultExtractorsFactory
import androidx.media3.session.CommandButton
import androidx.media3.session.DefaultMediaNotificationProvider
import androidx.media3.session.MediaSession
import androidx.media3.session.MediaSessionService
import androidx.media3.session.SessionCommand
import androidx.media3.session.SessionResult
import com.google.common.util.concurrent.Futures
import com.google.common.util.concurrent.ListenableFuture
import com.tunecloud.app.MainActivity
import com.tunecloud.app.R
import dagger.hilt.android.AndroidEntryPoint
import javax.inject.Inject

@OptIn(UnstableApi::class)
@AndroidEntryPoint
class TuneCloudPlaybackService : MediaSessionService() {

    @Inject
    lateinit var audioCacheManager: AudioCacheManager

    private var mediaSession: MediaSession? = null

    override fun onCreate() {
        super.onCreate()

        // Authentic monochrome TuneCloud 3-bar icon for Pixel AOD, lockscreen & system media player
        val notificationProvider = DefaultMediaNotificationProvider.Builder(this)
            .build()
            .apply {
                setSmallIcon(R.drawable.ic_tunecloud_notification)
            }
        setMediaNotificationProvider(notificationProvider)

        val audioAttributes = AudioAttributes.Builder()
            .setUsage(C.USAGE_MEDIA)
            .setContentType(C.AUDIO_CONTENT_TYPE_MUSIC)
            .build()

        val dataSourceFactory = audioCacheManager.createCacheDataSourceFactory()
        val extractorsFactory = DefaultExtractorsFactory()
            .setConstantBitrateSeekingEnabled(true)
            .setConstantBitrateSeekingAlwaysEnabled(true)
        val mediaSourceFactory = DefaultMediaSourceFactory(dataSourceFactory, extractorsFactory)
            .setLoadErrorHandlingPolicy(DefaultLoadErrorHandlingPolicy(/* minimumLoadableRetryCount = */ 6))
        val player = ExoPlayer.Builder(this)
            .setMediaSourceFactory(mediaSourceFactory)
            .setAudioAttributes(audioAttributes, true)
            .setHandleAudioBecomingNoisy(true)
            .setWakeMode(C.WAKE_MODE_NETWORK)
            .build()

        val launchIntent = Intent(this, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
            putExtra(EXTRA_OPEN_NOW_PLAYING, true)
        }
        val sessionActivityIntent = PendingIntent.getActivity(
            this,
            0,
            launchIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )

        val callback = object : MediaSession.Callback {
            override fun onConnect(
                session: MediaSession,
                controller: MediaSession.ControllerInfo,
            ): MediaSession.ConnectionResult {
                val sessionCommands = MediaSession.ConnectionResult.DEFAULT_SESSION_COMMANDS
                    .buildUpon()
                    .add(SessionCommand(CMD_TOGGLE_SHUFFLE, Bundle.EMPTY))
                    .add(SessionCommand(CMD_CYCLE_REPEAT, Bundle.EMPTY))
                    .build()
                return MediaSession.ConnectionResult.accept(
                    sessionCommands,
                    MediaSession.ConnectionResult.DEFAULT_PLAYER_COMMANDS,
                )
            }

            override fun onCustomCommand(
                session: MediaSession,
                controller: MediaSession.ControllerInfo,
                customCommand: SessionCommand,
                args: Bundle,
            ): ListenableFuture<SessionResult> {
                val p = session.player
                when (customCommand.customAction) {
                    CMD_TOGGLE_SHUFFLE -> {
                        p.shuffleModeEnabled = !p.shuffleModeEnabled
                        updateNotificationButtons(session)
                    }
                    CMD_CYCLE_REPEAT -> {
                        p.repeatMode = when (p.repeatMode) {
                            Player.REPEAT_MODE_OFF -> Player.REPEAT_MODE_ALL
                            Player.REPEAT_MODE_ALL -> Player.REPEAT_MODE_ONE
                            else -> Player.REPEAT_MODE_OFF
                        }
                        updateNotificationButtons(session)
                    }
                }
                return Futures.immediateFuture(SessionResult(SessionResult.RESULT_SUCCESS))
            }
        }

        val session = MediaSession.Builder(this, player)
            .setSessionActivity(sessionActivityIntent)
            .setCallback(callback)
            .build()

        mediaSession = session
        updateNotificationButtons(session)

        player.addListener(object : Player.Listener {
            override fun onShuffleModeEnabledChanged(shuffleModeEnabled: Boolean) {
                mediaSession?.let(::updateNotificationButtons)
            }

            override fun onRepeatModeChanged(repeatMode: Int) {
                mediaSession?.let(::updateNotificationButtons)
            }
        })
    }

    private fun updateNotificationButtons(session: MediaSession) {
        val player = session.player
        val shuffleIcon = if (player.shuffleModeEnabled) {
            CommandButton.ICON_SHUFFLE_ON
        } else {
            CommandButton.ICON_SHUFFLE_OFF
        }
        val shuffleDrawable = if (player.shuffleModeEnabled) {
            R.drawable.ic_media_shuffle_on
        } else {
            R.drawable.ic_media_shuffle_off
        }
        val shuffleButton = CommandButton.Builder(shuffleIcon)
            .setCustomIconResId(shuffleDrawable)
            .setDisplayName(getString(R.string.common_shuffle))
            .setSessionCommand(SessionCommand(CMD_TOGGLE_SHUFFLE, Bundle.EMPTY))
            .build()

        val (repeatIcon, repeatDrawable) = when (player.repeatMode) {
            Player.REPEAT_MODE_ONE -> CommandButton.ICON_REPEAT_ONE to R.drawable.ic_media_repeat_one
            Player.REPEAT_MODE_ALL -> CommandButton.ICON_REPEAT_ALL to R.drawable.ic_media_repeat_all
            else -> CommandButton.ICON_REPEAT_OFF to R.drawable.ic_media_repeat_off
        }
        val repeatButton = CommandButton.Builder(repeatIcon)
            .setCustomIconResId(repeatDrawable)
            .setDisplayName(getString(R.string.common_repeat))
            .setSessionCommand(SessionCommand(CMD_CYCLE_REPEAT, Bundle.EMPTY))
            .build()

        session.setMediaButtonPreferences(listOf(shuffleButton, repeatButton))
    }

    override fun onGetSession(controllerInfo: MediaSession.ControllerInfo): MediaSession? =
        mediaSession

    override fun onTaskRemoved(rootIntent: Intent?) {
        // Stop playback and dismiss the notification when the user explicitly swipes the app away from Recents.
        // Normal background playback (minimizing / screen off) does not trigger onTaskRemoved.
        mediaSession?.player?.let { player ->
            player.playWhenReady = false
            player.pause()
            player.stop()
        }
        stopForeground(STOP_FOREGROUND_REMOVE)
        stopSelf()
        super.onTaskRemoved(rootIntent)
    }

    override fun onDestroy() {
        mediaSession?.run {
            player.release()
            release()
        }
        mediaSession = null
        super.onDestroy()
    }

    companion object {
        const val EXTRA_OPEN_NOW_PLAYING = "open_now_playing"
        private const val CMD_TOGGLE_SHUFFLE = "com.tunecloud.app.CMD_TOGGLE_SHUFFLE"
        private const val CMD_CYCLE_REPEAT = "com.tunecloud.app.CMD_CYCLE_REPEAT"
    }
}
