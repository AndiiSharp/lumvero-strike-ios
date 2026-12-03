package digital.lumvero.strike.audio

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import android.media.SoundPool
import digital.lumvero.strike.core.weapons.ToneRecipe
import digital.lumvero.strike.core.weapons.ToneTable
import kotlin.math.sin

/**
 * Kenney CC0 one-shots when the asset is present, otherwise a short synthesized tone.
 * The mixer is not the match PCG.
 */
object ToneSynth {
    private var pool: SoundPool? = null
    private val clips = HashMap<String, Int>()

    fun attach(context: Context) {
        if (pool != null) return
        val created = SoundPool.Builder().setMaxStreams(6).setAudioAttributes(
            AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_GAME).setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION).build()
        ).build()
        pool = created
        fun load(key: String, file: String) {
            runCatching { context.assets.openFd(file).use { created.load(it, 1) } }.getOrNull()?.let { clips[key] = it }
        }
        load("pistol", "audio/pistol.wav")
        load("rifle", "audio/rifle.wav")
        load("smg", "audio/rifle.wav")
        load("dmr", "audio/rifle.wav")
        load("shotgun", "audio/pistol.wav")
        load("knife", "audio/reload.wav")
        load("hit", "audio/hit.wav")
        load("head", "audio/hit.wav")
        load("frag", "audio/boom.wav")
        load("stone", "audio/step.wav")
        load("metal", "audio/step.wav")
        load("wood", "audio/step.wav")
        load("round", "audio/boom.wav")
        load("reload", "audio/reload.wav")
    }

    private const val RATE = 22050
    private var noise = 0xA5A5A5A5

    fun play(key: String, volume: Float) {
        val clip = clips[key]
        val active = pool
        if (clip != null && active != null) {
            val rate = when (key) {
                "shotgun" -> 0.8f
                "smg" -> 1.25f
                "head" -> 1.7f
                else -> 1f
            }
            active.play(clip, volume, volume, 1, 0, rate)
            return
        }
        val recipe = ToneTable.recipe(key)
        val pcm = render(recipe)
        val track = AudioTrack.Builder()
            .setAudioAttributes(
                AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_GAME)
                    .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                    .build()
            )
            .setAudioFormat(
                AudioFormat.Builder()
                    .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                    .setSampleRate(RATE)
                    .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                    .build()
            )
            .setTransferMode(AudioTrack.MODE_STATIC)
            .setBufferSizeInBytes(pcm.size * 2)
            .build()
        track.write(pcm, 0, pcm.size)
        val gain = volume.coerceIn(0f, 1f)
        track.setVolume(gain)
        track.setNotificationMarkerPosition(pcm.size)
        track.setPlaybackPositionUpdateListener(object : AudioTrack.OnPlaybackPositionUpdateListener {
            override fun onMarkerReached(track: AudioTrack) {
                track.stop()
                track.release()
            }

            override fun onPeriodicNotification(track: AudioTrack) = Unit
        })
        track.play()
    }

    private fun render(recipe: ToneRecipe): ShortArray {
        val total = (recipe.milliseconds * RATE / 1000).coerceAtLeast(1)
        val out = ShortArray(total)
        for (i in 0 until total) {
            val phase = i.toFloat() / total.toFloat()
            val envelope = (1f - phase) * recipe.decay / 140f
            noise = noise * 1664525 + 1013904223
            val n = ((noise ushr 16) and 0xFFFF) / 32768f - 1f
            val noisePart = n * recipe.noise / 100f
            val tone = sin(i * recipe.tone / 800.0).toFloat() * 0.2f
            val sample = ((noisePart + tone) * envelope).coerceIn(-1f, 1f)
            out[i] = (sample * 32767f).toInt().toShort()
        }
        return out
    }
}
