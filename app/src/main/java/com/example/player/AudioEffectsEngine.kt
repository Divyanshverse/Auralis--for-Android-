package com.example.player

import android.media.audiofx.BassBoost
import android.media.audiofx.Equalizer
import android.media.audiofx.LoudnessEnhancer
import com.example.model.SoundPreset

class AudioEffectsEngine {
    private var equalizer: Equalizer? = null
    private var bassBoost: BassBoost? = null
    private var loudnessEnhancer: LoudnessEnhancer? = null
    private var currentSessionId: Int = 0

    private var activePreset: SoundPreset = SoundPreset.FLAT
    private var normalizationEnabled: Boolean = false

    fun bindToAudioSession(audioSessionId: Int) {
        if (audioSessionId <= 0) return
        if (currentSessionId == audioSessionId && equalizer != null) {
            applyCurrentSettings()
            return
        }
        release()
        currentSessionId = audioSessionId
        try {
            equalizer = Equalizer(0, audioSessionId).apply {
                enabled = true
            }
        } catch (_: Throwable) {
            equalizer = null
        }

        try {
            bassBoost = BassBoost(0, audioSessionId).apply {
                enabled = true
            }
        } catch (_: Throwable) {
            bassBoost = null
        }

        try {
            loudnessEnhancer = LoudnessEnhancer(audioSessionId)
        } catch (_: Throwable) {
            loudnessEnhancer = null
        }

        applyCurrentSettings()
    }

    fun setPreset(preset: SoundPreset) {
        activePreset = preset
        applyCurrentSettings()
    }

    fun setVolumeNormalization(enabled: Boolean) {
        normalizationEnabled = enabled
        applyCurrentSettings()
    }

    private fun applyCurrentSettings() {
        // 1. Equalizer 5-band curve in dB (converted to millibels: 1 dB = 100 mB)
        try {
            val eq = equalizer
            if (eq != null) {
                eq.enabled = true
                val numBands = eq.numberOfBands.toInt()
                val range = eq.bandLevelRange
                val minMb = range.getOrElse(0) { -1500 }.toInt()
                val maxMb = range.getOrElse(1) { 1500 }.toInt()
                val gains = activePreset.bandGainsDb
                for (b in 0 until numBands) {
                    val db = gains.getOrElse(b) { gains.lastOrNull() ?: 0 }
                    val targetMb = (db * 100).coerceIn(minMb, maxMb).toShort()
                    eq.setBandLevel(b.toShort(), targetMb)
                }
            }
        } catch (_: Throwable) {
        }

        // 2. BassBoost
        try {
            val bb = bassBoost
            if (bb != null && bb.strengthSupported) {
                bb.enabled = activePreset.bassBoostStrength > 0
                bb.setStrength(activePreset.bassBoostStrength.coerceIn(0, 1000))
            }
        } catch (_: Throwable) {
        }

        // 3. Volume Normalization via LoudnessEnhancer
        try {
            val le = loudnessEnhancer
            if (le != null) {
                if (normalizationEnabled) {
                    le.setTargetGain(450) // +4.5 dB target loudness normalization
                    le.enabled = true
                } else {
                    le.setTargetGain(0)
                    le.enabled = false
                }
            }
        } catch (_: Throwable) {
        }
    }

    fun release() {
        try {
            equalizer?.release()
        } catch (_: Throwable) {
        }
        try {
            bassBoost?.release()
        } catch (_: Throwable) {
        }
        try {
            loudnessEnhancer?.release()
        } catch (_: Throwable) {
        }
        equalizer = null
        bassBoost = null
        loudnessEnhancer = null
        currentSessionId = 0
    }
}
