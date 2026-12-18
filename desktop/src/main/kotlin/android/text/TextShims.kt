@file:Suppress("unused", "UNUSED_PARAMETER")

package android.text

import android.graphics.Canvas
import android.graphics.Paint
import kotlin.math.ceil

class TextPaint(flags: Int = 0) : Paint(flags) {
    var letterSpacing: Float = 0f
    var isFakeBoldText: Boolean = false
}

open class Layout {
    enum class Alignment {
        ALIGN_NORMAL,
        ALIGN_OPPOSITE,
        ALIGN_CENTER,
    }

    companion object {
        const val BREAK_STRATEGY_SIMPLE = 0
        const val BREAK_STRATEGY_HIGH_QUALITY = 1
        const val BREAK_STRATEGY_BALANCED = 2
        const val HYPHENATION_FREQUENCY_NONE = 0
    }
}

class StaticLayout private constructor(
    private val lines: List<Pair<Int, Int>>,
    private val lineHeightPx: Int,
) {
    val lineCount: Int get() = lines.size
    val height: Int get() = lines.size * lineHeightPx

    fun getLineStart(line: Int): Int = lines.getOrNull(line)?.first ?: 0
    fun getLineEnd(line: Int): Int = lines.getOrNull(line)?.second ?: 0
    fun getLineTop(line: Int): Int = line * lineHeightPx
    fun getLineBottom(line: Int): Int = (line + 1) * lineHeightPx
    fun getLineBaseline(line: Int): Int = (line + 1) * lineHeightPx - (lineHeightPx / 5)
    fun draw(canvas: Canvas) {}

    class Builder private constructor(
        private val text: CharSequence,
        private val start: Int,
        private val end: Int,
        private val paint: TextPaint,
        private val width: Int,
    ) {
        private var lineSpacingAdd = 0f
        private var lineSpacingMult = 1.0f

        fun setAlignment(alignment: Layout.Alignment): Builder = this
        fun setLineSpacing(spacingAdd: Float, spacingMult: Float): Builder = apply {
            lineSpacingAdd = spacingAdd
            lineSpacingMult = spacingMult
        }
        fun setIncludePad(includePad: Boolean): Builder = this
        fun setBreakStrategy(strategy: Int): Builder = this
        fun setHyphenationFrequency(freq: Int): Builder = this

        fun build(): StaticLayout {
            val safeWidth = width.coerceAtLeast(1)
            val charWidth = (paint.textSize * 0.9f).coerceAtLeast(6f)
            val maxCharsPerLine = (safeWidth / charWidth).toInt().coerceAtLeast(1)
            val lines = ArrayList<Pair<Int, Int>>()
            var pos = start
            while (pos < end) {
                val nl = text.indexOf('\n', pos).let { if (it in pos until end) it else -1 }
                val segEnd = if (nl >= 0) nl else end
                if (pos == segEnd) {
                    lines.add(pos to (pos + 1).coerceAtMost(end))
                    pos = (pos + 1).coerceAtMost(end)
                    continue
                }
                var cur = pos
                while (cur < segEnd) {
                    val next = (cur + maxCharsPerLine).coerceAtMost(segEnd)
                    lines.add(cur to next)
                    cur = next
                }
                pos = if (nl >= 0) (nl + 1).coerceAtMost(end) else end
            }
            if (lines.isEmpty()) lines.add(start to start)
            val lh = ceil(paint.textSize * lineSpacingMult + lineSpacingAdd).toInt().coerceAtLeast(1)
            return StaticLayout(lines, lh)
        }

        companion object {
            fun obtain(
                source: CharSequence,
                start: Int,
                end: Int,
                paint: TextPaint,
                width: Int,
            ): Builder = Builder(source, start, end, paint, width)
        }
    }

    companion object {
        const val BREAK_STRATEGY_SIMPLE = 0
        const val BREAK_STRATEGY_HIGH_QUALITY = 1
        const val BREAK_STRATEGY_BALANCED = 2
        const val HYPHENATION_FREQUENCY_NONE = 0
    }
}
