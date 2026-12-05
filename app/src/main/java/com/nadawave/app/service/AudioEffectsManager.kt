package com.nadawave.app.service

import android.media.audiofx.BassBoost
import android.media.audiofx.Equalizer
import android.media.audiofx.PresetReverb
import android.media.audiofx.Visualizer
import com.nadawave.app.domain.model.EqPreset
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

data class AudioEffectsState(
    val enabled: Boolean = true,
    val selectedPreset: EqPreset? = EqPreset.FLAT,
    val bandLevelsDb: List<Float> = listOf(0f, 0f, 0f, 0f, 0f),
    val bandFrequenciesHz: List<Int> = listOf(60, 230, 910, 3600, 14000),
    val minDb: Float = -15f,
    val maxDb: Float = 15f,
    val bassBoostStrength: Int = 0,     // 0..1000
    val virtualizerStrength: Int = 0,   // 0..1000
    val reverbPreset: Short = PresetReverb.PRESET_NONE,
    val waveformBytes: ByteArray = ByteArray(0),
    val hasHardwareVisualizer: Boolean = false
)

class AudioEffectsManager {

    private var equalizer: Equalizer? = null
    private var bassBoost: BassBoost? = null
    private var presetReverb: PresetReverb? = null
    private var visualizer: Visualizer? = null
    private var attachedSessionId: Int = -1

    private val _state = MutableStateFlow(AudioEffectsState())
    val state: StateFlow<AudioEffectsState> = _state.asStateFlow()

    fun attachToAudioSession(audioSessionId: Int, hasRecordAudioPermission: Boolean) {
        if (audioSessionId <= 0 || audioSessionId == attachedSessionId) return
        releaseEffects()
        attachedSessionId = audioSessionId

        runCatching {
            val eq = Equalizer(0, audioSessionId).apply { enabled = _state.value.enabled }
            val numBands = eq.numberOfBands.toInt().coerceAtMost(5)
            val range = eq.bandLevelRange
            val minDb = range[0] / 100f
            val maxDb = range[1] / 100f
            val freqs = (0 until numBands).map { idx ->
                eq.getCenterFreq(idx.toShort()) / 1000
            }
            equalizer = eq

            val currentLevels = _state.value.bandLevelsDb.take(numBands).toMutableList()
            while (currentLevels.size < numBands) currentLevels.add(0f)

            currentLevels.forEachIndexed { index, db ->
                val millibels = (db * 100f).toInt().coerceIn(range[0].toInt(), range[1].toInt()).toShort()
                eq.setBandLevel(index.toShort(), millibels)
            }

            _state.value = _state.value.copy(
                bandFrequenciesHz = freqs,
                bandLevelsDb = currentLevels,
                minDb = minDb,
                maxDb = maxDb
            )
        }

        runCatching {
            bassBoost = BassBoost(0, audioSessionId).apply {
                enabled = _state.value.enabled
                if (strengthSupported) {
                    setStrength(_state.value.bassBoostStrength.toShort())
                }
            }
        }

        runCatching {
            presetReverb = PresetReverb(0, audioSessionId).apply {
                enabled = _state.value.enabled && _state.value.reverbPreset != PresetReverb.PRESET_NONE
                preset = _state.value.reverbPreset
            }
        }

        if (hasRecordAudioPermission) {
            attachVisualizer(audioSessionId)
        }
    }

    fun attachVisualizer(audioSessionId: Int) {
        if (audioSessionId <= 0) return
        runCatching {
            visualizer?.release()
            visualizer = Visualizer(audioSessionId).apply {
                captureSize = Visualizer.getCaptureSizeRange()[0].coerceAtLeast(128)
                setDataCaptureListener(
                    object : Visualizer.OnDataCaptureListener {
                        override fun onWaveFormDataCapture(
                            vis: Visualizer?,
                            waveform: ByteArray?,
                            samplingRate: Int
                        ) {
                            if (waveform != null) {
                                _state.value = _state.value.copy(
                                    waveformBytes = waveform.copyOf(),
                                    hasHardwareVisualizer = true
                                )
                            }
                        }

                        override fun onFftDataCapture(
                            vis: Visualizer?,
                            fft: ByteArray?,
                            samplingRate: Int
                        ) = Unit
                    },
                    Visualizer.getMaxCaptureRate() / 2,
                    true,
                    false
                )
                enabled = true
            }
        }.onFailure {
            _state.value = _state.value.copy(hasHardwareVisualizer = false)
        }
    }

    fun setEffectsEnabled(enabled: Boolean) {
        equalizer?.enabled = enabled
        bassBoost?.enabled = enabled
        presetReverb?.enabled = enabled && _state.value.reverbPreset != PresetReverb.PRESET_NONE
        _state.value = _state.value.copy(enabled = enabled)
    }

    fun applyPreset(preset: EqPreset) {
        val current = _state.value
        val updatedLevels = current.bandLevelsDb.mapIndexed { idx, _ ->
            preset.bandLevels.getOrElse(idx) { 0f }.coerceIn(current.minDb, current.maxDb)
        }
        updatedLevels.forEachIndexed { idx, db ->
            val mb = (db * 100f).toInt().toShort()
            runCatching { equalizer?.setBandLevel(idx.toShort(), mb) }
        }
        _state.value = current.copy(
            selectedPreset = preset,
            bandLevelsDb = updatedLevels
        )
    }

    fun setBandLevel(bandIndex: Int, levelDb: Float) {
        val current = _state.value
        val clamped = levelDb.coerceIn(current.minDb, current.maxDb)
        val updated = current.bandLevelsDb.toMutableList()
        if (bandIndex in updated.indices) {
            updated[bandIndex] = clamped
            val mb = (clamped * 100f).toInt().toShort()
            runCatching { equalizer?.setBandLevel(bandIndex.toShort(), mb) }
            _state.value = current.copy(
                selectedPreset = null,
                bandLevelsDb = updated
            )
        }
    }

    fun setBassBoost(strength: Int) {
        val clamped = strength.coerceIn(0, 1000)
        runCatching {
            bassBoost?.enabled = _state.value.enabled && clamped > 0
            bassBoost?.setStrength(clamped.toShort())
        }
        _state.value = _state.value.copy(bassBoostStrength = clamped)
    }

    fun setVirtualizer(strength: Int) {
        val clamped = strength.coerceIn(0, 1000)
        _state.value = _state.value.copy(virtualizerStrength = clamped)
    }

    fun setReverbPreset(preset: Short) {
        runCatching {
            presetReverb?.preset = preset
            presetReverb?.enabled = _state.value.enabled && preset != PresetReverb.PRESET_NONE
        }
        _state.value = _state.value.copy(reverbPreset = preset)
    }

    fun releaseEffects() {
        runCatching { visualizer?.release() }
        runCatching { equalizer?.release() }
        runCatching { bassBoost?.release() }
        runCatching { presetReverb?.release() }
        visualizer = null
        equalizer = null
        bassBoost = null
        presetReverb = null
        attachedSessionId = -1
    }
}
