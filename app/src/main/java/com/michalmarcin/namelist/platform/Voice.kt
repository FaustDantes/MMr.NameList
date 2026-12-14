package com.michalmarcin.namelist.platform

import android.annotation.SuppressLint
import android.content.Context
import android.media.MediaPlayer
import android.media.MediaRecorder
import android.os.Build
import android.os.SystemClock
import com.michalmarcin.namelist.data.repo.EventRules
import java.io.File
import java.util.UUID

/** Voice notes (F39) in app-private storage, like photos. Only the file name goes into the database. */
class VoiceStore(val directory: File) {

    init {
        directory.mkdirs()
    }

    fun file(name: String): File = File(directory, name)

    fun newName(): String = "${UUID.randomUUID()}.m4a"

    fun delete(name: String?) {
        if (!name.isNullOrBlank()) file(name).delete()
    }

    companion object {
        fun inApp(context: Context) = VoiceStore(File(context.filesDir, "voice"))
    }
}

/** Records one voice note at a time. An interface, so tests can use a fake. */
interface VoiceRecorder {
    /** Starts recording into [file]. Throws when the microphone cannot be used. */
    fun start(file: File)

    /** Stops and returns the length in milliseconds, or null when nothing usable was recorded. */
    fun stop(): Long?

    /** Stops and deletes the file. */
    fun cancel()
}

interface VoicePlayer {
    /** Plays [file]; [onDone] runs when it ends. Throws when the file cannot be played. */
    fun play(file: File, onDone: () -> Unit)

    fun stop()
}

/** AAC in an MPEG-4 file (.m4a), mono, 64 kbit/s: about 0.5 MB a minute (ADR-043). */
class AndroidVoiceRecorder(private val context: Context) : VoiceRecorder {
    private var recorder: MediaRecorder? = null
    private var file: File? = null
    private var startedAt = 0L

    // The form asks for RECORD_AUDIO before it calls start (F39); without it the call throws and the form says so.
    @SuppressLint("MissingPermission")
    override fun start(file: File) {
        cancel()
        val r = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) MediaRecorder(context) else newLegacyRecorder()
        try {
            r.setAudioSource(MediaRecorder.AudioSource.MIC)
            r.setOutputFormat(MediaRecorder.OutputFormat.MPEG_4)
            r.setAudioEncoder(MediaRecorder.AudioEncoder.AAC)
            r.setAudioChannels(1)
            r.setAudioEncodingBitRate(64_000)
            r.setAudioSamplingRate(44_100)
            // The ViewModel stops at two minutes; this is the safety limit of the recorder itself.
            r.setMaxDuration((EventRules.VOICE_MAX_MILLIS + 1_000).toInt())
            r.setOutputFile(file.absolutePath)
            r.prepare()
            r.start()
        } catch (e: Exception) {
            r.release()
            file.delete()
            throw e
        }
        recorder = r
        this.file = file
        startedAt = SystemClock.elapsedRealtime()
    }

    override fun stop(): Long? {
        val r = recorder ?: return null
        recorder = null
        val millis = SystemClock.elapsedRealtime() - startedAt
        return try {
            r.stop()
            millis.coerceAtMost(EventRules.VOICE_MAX_MILLIS)
        } catch (e: RuntimeException) {
            // stop() fails when almost nothing was recorded.
            file?.delete()
            null
        } finally {
            r.release()
        }
    }

    override fun cancel() {
        val r = recorder ?: return
        recorder = null
        runCatching { r.stop() }
        r.release()
        file?.delete()
    }

    @Suppress("DEPRECATION")
    private fun newLegacyRecorder() = MediaRecorder()
}

class AndroidVoicePlayer : VoicePlayer {
    private var player: MediaPlayer? = null

    override fun play(file: File, onDone: () -> Unit) {
        stop()
        val p = MediaPlayer()
        try {
            p.setDataSource(file.absolutePath)
            p.prepare()
        } catch (e: Exception) {
            p.release()
            throw e
        }
        p.setOnCompletionListener {
            stop()
            onDone()
        }
        p.start()
        player = p
    }

    override fun stop() {
        val p = player ?: return
        player = null
        runCatching { p.stop() }
        p.release()
    }
}
