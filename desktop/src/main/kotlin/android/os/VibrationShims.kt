@file:Suppress("unused", "UNUSED_PARAMETER")

package android.os

class VibrationEffect {
    companion object {
        const val DEFAULT_AMPLITUDE = -1
        const val EFFECT_TICK = 2
        const val EFFECT_CLICK = 0
        const val VIBRATION_EFFECT_SUPPORT_YES = 1

        fun createOneShot(milliseconds: Long, amplitude: Int): VibrationEffect = VibrationEffect()
        fun createPredefined(effectId: Int): VibrationEffect = VibrationEffect()
        fun createWaveform(timings: LongArray, repeat: Int): VibrationEffect = VibrationEffect()
        fun createWaveform(timings: LongArray, amplitudes: IntArray, repeat: Int): VibrationEffect = VibrationEffect()
    }
}

class VibrationAttributes {
    class Builder {
        fun setUsage(usage: Int): Builder = this
        fun build(): VibrationAttributes = VibrationAttributes()
    }

    companion object {
        const val USAGE_TOUCH = 18
    }
}

class Vibrator {
    fun hasVibrator(): Boolean = false
    fun areAllEffectsSupported(vararg effectIds: Int): Int = 0
    fun vibrate(vibe: VibrationEffect) {}
    fun vibrate(vibe: VibrationEffect, attributes: VibrationAttributes) {}
    fun vibrate(milliseconds: Long) {}
    fun vibrate(pattern: LongArray, repeat: Int) {}
    fun cancel() {}

    companion object {
        const val VIBRATION_EFFECT_SUPPORT_YES = 1
    }
}

class VibratorManager {
    val defaultVibrator: Vibrator = Vibrator()
}
