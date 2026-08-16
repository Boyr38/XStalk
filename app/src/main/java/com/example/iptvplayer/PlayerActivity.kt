package com.example.iptvplayer

import android.os.Bundle
import android.view.View
import android.widget.ProgressBar
import android.widget.TextView
import androidx.appcompat.app.AppCompatActivity
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.ui.PlayerView

class PlayerActivity : AppCompatActivity() {

    private var player: ExoPlayer? = null
    private lateinit var playerView: PlayerView
    private lateinit var bufferingSpinner: ProgressBar
    private lateinit var errorText: TextView

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_player)

        playerView = findViewById(R.id.playerView)
        bufferingSpinner = findViewById(R.id.bufferingSpinner)
        errorText = findViewById(R.id.playerErrorText)
    }

    override fun onStart() {
        super.onStart()
        initializePlayer()
    }

    override fun onStop() {
        super.onStop()
        releasePlayer()
    }

    private fun initializePlayer() {
        val streamUrl = intent.getStringExtra("stream_url") ?: return

        val exoPlayer = ExoPlayer.Builder(this).build()
        playerView.player = exoPlayer
        player = exoPlayer

        val mediaItem = MediaItem.fromUri(streamUrl)
        exoPlayer.setMediaItem(mediaItem)

        exoPlayer.addListener(object : Player.Listener {
            override fun onPlaybackStateChanged(state: Int) {
                when (state) {
                    Player.STATE_BUFFERING -> bufferingSpinner.visibility = View.VISIBLE
                    Player.STATE_READY -> bufferingSpinner.visibility = View.GONE
                    else -> {}
                }
            }

            override fun onPlayerError(error: PlaybackException) {
                bufferingSpinner.visibility = View.GONE
                errorText.visibility = View.VISIBLE
                errorText.text = "Playback error: ${error.message}\n\nThis channel may be offline, or the stream format isn't supported."
            }
        })

        exoPlayer.prepare()
        exoPlayer.playWhenReady = true
    }

    private fun releasePlayer() {
        player?.release()
        player = null
    }
}
