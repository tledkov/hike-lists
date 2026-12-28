package io.github.tledkov.hikelists.ui.stats

import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.util.AttributeSet
import android.view.View
import com.google.android.material.color.MaterialColors

/**
 * Кольцевая диаграмма веса по категориям: сегменты цвета категорий, в центре —
 * общий вес (текст). Свой Canvas вместо библиотеки: рисуется и на экране,
 * и в Bitmap для «поделиться картинкой».
 */
class CategoryDonutChart @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
) : View(context, attrs) {

    data class Slice(val color: Int, val fraction: Float)

    private var slices: List<Slice> = emptyList()
    private var centerText: String = ""

    private val density = resources.displayMetrics.density
    private val ringPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.BUTT
    }
    private val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        textAlign = Paint.Align.CENTER
        isFakeBoldText = true
    }

    /** Зазор между сегментами, чтобы соседние цвета не сливались. */
    private val gapDegrees = 2.5f

    fun setData(slices: List<Slice>, centerText: String) {
        this.slices = slices
        this.centerText = centerText
        invalidate()
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)

        val contentWidth = width - paddingLeft - paddingRight
        val contentHeight = height - paddingTop - paddingBottom
        val size = minOf(contentWidth, contentHeight).toFloat()
        if (size <= 0) return

        val strokeWidth = size * 0.16f
        val radius = (size - strokeWidth) / 2f
        val cx = paddingLeft + contentWidth / 2f
        val cy = paddingTop + contentHeight / 2f
        ringPaint.strokeWidth = strokeWidth

        if (slices.isEmpty()) {
            // Пустой список или весь вес нулевой: нейтральное кольцо.
            ringPaint.color = MaterialColors.getColor(this, android.R.attr.textColorSecondary)
            ringPaint.alpha = 70
            canvas.drawCircle(cx, cy, radius, ringPaint)
            ringPaint.alpha = 255
        } else {
            var start = -90f
            slices.forEach { slice ->
                val sweep = slice.fraction * 360f
                ringPaint.color = slice.color
                canvas.drawArc(
                    cx - radius, cy - radius, cx + radius, cy + radius,
                    start + gapDegrees / 2f,
                    maxOf(sweep - gapDegrees, 1f),
                    false,
                    ringPaint,
                )
                start += sweep
            }
        }

        textPaint.textSize = size * 0.12f
        textPaint.color = MaterialColors.getColor(this, android.R.attr.textColorPrimary)
        val baseline = cy - (textPaint.descent() + textPaint.ascent()) / 2f
        canvas.drawText(centerText, cx, baseline, textPaint)
    }
}
