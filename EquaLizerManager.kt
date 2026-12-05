package com.nadawave.app.audio

import android.media.audiofx.BassBoost
import android.media.audiofx.Equalizer
import android.media.audiofx.LoudnessEnhancer
import android.media.audiofx.Virtualizer
import kotlin.math.roundToInt

class EqualizerManager {

    private var equalizer: Equalizer? = null
    private var bassBoost: BassBoost? = null
    private var virtualizer: Virtualizer? = null
    private var loudness: LoudnessEnhancer? = null

    var currentPreset: EqPreset = EqPreset.FLAT
        private set

    fun attach(audioSessionId: Int) {
        release()
        if (audioSessionId == 0) return

        equalizer = Equalizer(0, audioSessionId).apply {
            enabled = true
        }
        bassBoost = BassBoost(0, audioSessionId).apply {
            enabled = true
        }
        virtualizer = Virtualizer(0, audioSessionId).apply {
            enabled = true
        }
        loudness = LoudnessEnhancer(audioSessionId).apply {
            enabled = true
        }

        applyPreset(currentPreset)
    }

    fun applyPreset(preset: EqPreset) {
        currentPreset = preset
        val eq = equalizer ?: return
        val bandCount = eq.numberOfBands.toInt()
        val range = eq.bandLevelRange
        val minMb = range[0].toInt()
        val maxMb = range[1].toInt()

        for (band in 0 until bandCount) {
            val gainDb = preset.gainsDb.getOrElse(band) { 0f }
            val levelMb = (gainDb * 100f).roundToInt().coerceIn(minMb, maxMb)
            eq.setBandLevel(band.toShort(), levelMb.toShort())
        }
    }

    fun setBandGain(band: Int, gainDb: Float) {
        val eq = equalizer ?: return
        val range = eq.bandLevelRange
        val levelMb = (gainDb * 100f).roundToInt()
            .coerceIn(range[0].toInt(), range[1].toInt())
        eq.setBandLevel(band.toShort(), levelMb.toShort())
        currentPreset = EqPreset.CUSTOM
    }

    fun getBandGainDb(band: Int): Float {
        val eq = equalizer ?: return 0f
        return eq.getBandLevel(band.toShort()) / 100f
    }

    fun getBandCount(): Int = equalizer?.numberOfBands?.toInt() ?: 5

    fun setBassBoost(strength: Short) {
        bassBoost?.setStrength(strength.coerceIn(0, 1000))
    }

    fun setVirtualizer(strength: Short) {
        virtualizer?.setStrength(strength.coerceIn(0, 1000))
    }

    fun setLoudnessGain(milliBel: Int) {
        loudness?.setTargetGain(milliBel.coerceIn(0, 3000))
    }

    fun setEnabled(enabled: Boolean) {
        equalizer?.enabled = enabled
        bassBoost?.enabled = enabled
        virtualizer?.enabled = enabled
        loudness?.enabled = enabled
    }

    fun release() {
        equalizer?.release(); equalizer = null
        bassBoost?.release(); bassBoost = null
        virtualizer?.release(); virtualizer = null
        loudness?.release(); loudness = null
    }
}
