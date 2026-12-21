package com.reader.app.features.reader.ui

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioManager
import android.media.AudioTrack
import android.os.Handler
import android.os.HandlerThread
import android.os.SystemClock
import android.util.Log
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.lifecycle.DefaultLifecycleObserver
import androidx.lifecycle.LifecycleOwner
import kotlin.math.abs

@Composable
internal fun rememberTurnFeedback(context: Context, settings: PaperSettings): PageTurnFeedback? {
    val view = androidx.compose.ui.platform.LocalView.current
    val owner = LocalLifecycleOwner.current
    val ticks = remember(view, settings.haptics) {
        if (settings.haptics) PageTurnHaptics(view) else null
    }
    val sound = remember(context, settings.sounds) {
        if (settings.sounds) PaperSoundEngine(context.applicationContext) else null
    }
    DisposableEffect(owner, sound) {
        if (sound != null) owner.lifecycle.addObserver(sound)
        onDispose {
            if (sound != null) {
                owner.lifecycle.removeObserver(sound)
                sound.close()
            }
        }
    }
    return remember(ticks, sound) {
        if (ticks == null && sound == null) null else PageTurnFeedback { event, progress, velocity, direction ->
            ticks?.onTurn(event, progress, velocity, direction)
            sound?.onTurn(event, progress, velocity, direction)
        }
    }
}

private class PaperSoundEngine(private val context: Context) : DefaultLifecycleObserver, PageTurnFeedback {
    private var worker: PaperWorker? = null

    override fun onStart(owner: LifecycleOwner) {
        if (worker == null) worker = PaperWorker(context)
    }

    override fun onStop(owner: LifecycleOwner) = close()

    fun close() {
        worker?.close()
        worker = null
    }

    override fun onTurn(event: TurnEvent, progress: Float, velocity: Float, direction: Int) {
        worker?.update(event, velocity)
    }
}

/** Control messages and short blocking PCM writes share a dedicated looper. */
private class PaperWorker(private val context: Context) {
    private val thread = HandlerThread("LibrePaper").apply { start() }
    private val handler = Handler(thread.looper)
    private val manager by lazy { context.getSystemService(AudioManager::class.java) }
    private val block = ShortArray(PAPER_RATE / 100) // 10 ms, mono
    private val noise by lazy { PaperNoise() }
    private var track: AudioTrack? = null
    private var running = false
    private var speed = 0f
    private var expires = 0L
    @Volatile private var closed = false

    fun update(event: TurnEvent, velocity: Float) {
        val now = SystemClock.uptimeMillis()
        handler.post {
            if (closed) return@post
            speed = when (event) {
                TurnEvent.COMPLETE -> 1.8f
                TurnEvent.MOVE, TurnEvent.FOLD -> if (abs(velocity) < .025f) 0f else velocity
                else -> 0f
            }
            // A stopped gesture must fade even if the UI stops sending frames.
            expires = now + if (event == TurnEvent.COMPLETE) 55L else 90L
            if (!running && speed != 0f && !closed) {
                running = true
                handler.post(pump)
            }
        }
    }

    private val pump = object : Runnable {
        override fun run() {
            if (closed) return
            try {
                if (manager?.ringerMode != AudioManager.RINGER_MODE_NORMAL) {
                    releaseTrack()
                    return
                }
                val output = track ?: createTrack().also { track = it }
                if (output.playState != AudioTrack.PLAYSTATE_PLAYING) output.play()
                val active = noise.fill(block, if (SystemClock.uptimeMillis() < expires) speed else 0f)
                val written = output.write(block, 0, block.size, AudioTrack.WRITE_BLOCKING)
                when {
                    written <= 0 -> releaseTrack()
                    active -> handler.post(this)
                    else -> {
                        output.stop()
                        running = false
                    }
                }
            } catch (failure: RuntimeException) {
                Log.w("PaperSound", "Audio output unavailable", failure)
                releaseTrack()
            }
        }
    }

    private fun createTrack(): AudioTrack {
        val channel = AudioFormat.CHANNEL_OUT_MONO
        val encoding = AudioFormat.ENCODING_PCM_16BIT
        val minimum = AudioTrack.getMinBufferSize(PAPER_RATE, channel, encoding)
        return AudioTrack.Builder()
            .setAudioAttributes(AudioAttributes.Builder()
                .setUsage(AudioAttributes.USAGE_ASSISTANCE_SONIFICATION)
                .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                .build())
            .setAudioFormat(AudioFormat.Builder()
                .setSampleRate(PAPER_RATE)
                .setChannelMask(channel)
                .setEncoding(encoding)
                .build())
            .setBufferSizeInBytes(maxOf(minimum, block.size * 4))
            .setTransferMode(AudioTrack.MODE_STREAM)
            .build()
    }

    private fun releaseTrack() {
        running = false
        track?.release()
        track = null
    }

    fun close() {
        closed = true
        handler.removeCallbacksAndMessages(null)
        handler.post {
            releaseTrack()
            thread.quitSafely()
        }
    }
}
