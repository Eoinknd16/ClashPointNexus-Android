package com.eoinknd16.nexus.web

import android.content.Intent
import android.graphics.Color
import android.os.Bundle
import android.view.Gravity
import android.view.KeyEvent
import android.view.View
import android.view.WindowManager
import android.widget.FrameLayout
import android.widget.TextView
import androidx.activity.ComponentActivity
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.ui.PlayerView

/**
 * Fire TV's player for the Nexus TV web app: plays one stream with ExoPlayer and hands back where it
 * stopped. Left/right seek, OK/play-pause pause, Back returns. On live TV, up/down change channel.
 */
@androidx.annotation.OptIn(androidx.media3.common.util.UnstableApi::class)
class NativePlayerActivity : ComponentActivity() {
    private lateinit var exo: ExoPlayer
    private lateinit var view: PlayerView
    private lateinit var msg: TextView
    private var live = false
    private var done = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        @Suppress("DEPRECATION")
        window.decorView.systemUiVisibility = View.SYSTEM_UI_FLAG_FULLSCREEN or View.SYSTEM_UI_FLAG_HIDE_NAVIGATION or View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY
        live = intent.getBooleanExtra("live", false)
        val title = intent.getStringExtra("title").orEmpty()

        exo = ExoPlayer.Builder(this)
            .setSeekBackIncrementMs(10_000).setSeekForwardIncrementMs(10_000)
            .build()
        view = PlayerView(this).apply {
            player = exo
            setBackgroundColor(Color.BLACK)
            controllerShowTimeoutMs = 4000
            setShowNextButton(false); setShowPreviousButton(false)
            keepScreenOn = true
        }
        msg = TextView(this).apply {
            setTextColor(Color.WHITE); textSize = 22f; gravity = Gravity.CENTER; visibility = View.GONE
            setBackgroundColor(0xCC000000.toInt()); setPadding(60, 40, 60, 40)
        }
        val head = TextView(this).apply {
            text = title; setTextColor(Color.WHITE); textSize = 20f; setPadding(48, 32, 48, 0)
            setShadowLayer(8f, 0f, 2f, Color.BLACK)
        }
        val root = FrameLayout(this)
        root.addView(view, FrameLayout.LayoutParams(-1, -1))
        root.addView(head, FrameLayout.LayoutParams(-1, -2, Gravity.TOP))
        root.addView(msg, FrameLayout.LayoutParams(-2, -2, Gravity.CENTER))
        view.setControllerVisibilityListener(PlayerView.ControllerVisibilityListener { v -> head.visibility = v })
        setContentView(root)

        exo.addListener(object : Player.Listener {
            override fun onPlaybackStateChanged(state: Int) {
                if (state == Player.STATE_ENDED && !live) finishWith(ended = true)
            }
            override fun onPlayerError(error: PlaybackException) {
                msg.text = if (live) "This channel isn't working right now.\n▲ ▼ to change channel · BACK for the guide"
                else "This source won't play (${error.errorCodeName}).\nPress BACK and try another source."
                msg.visibility = View.VISIBLE
            }
        })
        exo.setMediaItem(MediaItem.fromUri(intent.getStringExtra("url").orEmpty()), intent.getLongExtra("start", 0L).coerceAtLeast(0L))
        exo.prepare()
        exo.playWhenReady = true
        view.requestFocus()
    }

    private fun finishWith(ended: Boolean = false, step: Int = 0) {
        if (done) return
        done = true
        val dur = exo.duration.takeIf { it != C.TIME_UNSET && it > 0 } ?: 0L
        setResult(RESULT_OK, Intent().putExtra("pos", exo.currentPosition).putExtra("dur", if (live) 0L else dur).putExtra("ended", ended).putExtra("step", step))
        exo.release()
        finish()
    }

    override fun dispatchKeyEvent(event: KeyEvent): Boolean {
        if (event.action == KeyEvent.ACTION_DOWN) when (event.keyCode) {
            KeyEvent.KEYCODE_BACK -> { if (view.isControllerFullyVisible && !live) view.hideController() else finishWith(); return true }
            KeyEvent.KEYCODE_DPAD_UP, KeyEvent.KEYCODE_CHANNEL_UP -> if (live) { finishWith(step = 1); return true }
            KeyEvent.KEYCODE_DPAD_DOWN, KeyEvent.KEYCODE_CHANNEL_DOWN -> if (live) { finishWith(step = -1); return true }
            KeyEvent.KEYCODE_DPAD_LEFT, KeyEvent.KEYCODE_MEDIA_REWIND -> if (!live) { exo.seekBack(); view.showController(); return true }
            KeyEvent.KEYCODE_DPAD_RIGHT, KeyEvent.KEYCODE_MEDIA_FAST_FORWARD -> if (!live) { exo.seekForward(); view.showController(); return true }
            KeyEvent.KEYCODE_DPAD_CENTER, KeyEvent.KEYCODE_ENTER, KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE -> {
                if (!view.isControllerFullyVisible) { exo.playWhenReady = !exo.playWhenReady; view.showController(); return true }
            }
        }
        return super.dispatchKeyEvent(event)
    }

    override fun onStop() {
        super.onStop()
        if (!done && !isChangingConfigurations) exo.playWhenReady = false
    }
}
