package io.github.tledkov.hikelists.ui.common

import android.content.res.ColorStateList
import android.graphics.drawable.Drawable
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.InsetDrawable
import android.view.View
import android.widget.LinearLayout
import androidx.appcompat.content.res.AppCompatResources
import io.github.tledkov.hikelists.R

/**
 * Ряд выбора цвета: 12 свотчей палитры внутри горизонтального скролла (на узком
 * экране ряд прокручивается, а не выезжает за край) и закреплённая вне скролла
 * «ромашка» произвольного цвета. Контейнер свотчей и «ромашку» задаёт layout —
 * редактор списка и диалог категории.
 */
class SwatchRow private constructor(
    private val swatches: List<Pair<View, Int>>,
    private val customSwatch: View,
) {

    /**
     * Отмечает выбранный цвет: свотч палитры — белым кольцом, а для своего цвета —
     * «ромашку» обводкой выбранного цвета (белое кольцо на её белом круге не видно).
     */
    fun highlight(selectedColor: Int?) {
        swatches.forEach { (view, color) ->
            view.foreground = if (color == selectedColor) ring(view, R.drawable.bg_swatch_ring) else null
        }
        val isCustom = selectedColor != null && swatches.none { it.second == selectedColor }
        customSwatch.foreground = if (selectedColor != null && isCustom) customRing(customSwatch, selectedColor) else null
    }

    private fun ring(view: View, drawableRes: Int) =
        AppCompatResources.getDrawable(view.context, drawableRes)

    /** Обводка по краю круга «ромашки» (круг меньше кнопки на padding 6dp). */
    private fun customRing(view: View, color: Int): Drawable {
        val density = view.resources.displayMetrics.density
        val oval = GradientDrawable().apply {
            shape = GradientDrawable.OVAL
            setStroke((3 * density).toInt(), color)
        }
        return InsetDrawable(oval, (6 * density).toInt())
    }

    companion object {

        fun populate(
            container: LinearLayout,
            customSwatch: View,
            selectedColor: Int?,
            onSwatch: (Int) -> Unit,
            onCustom: () -> Unit,
        ): SwatchRow {
            container.removeAllViews()
            val context = container.context
            val density = context.resources.displayMetrics.density
            val size = (28 * density).toInt()
            val margin = (4 * density).toInt()

            val swatches = ListColorPalette.colors.map { color ->
                val swatch = View(context)
                val params = LinearLayout.LayoutParams(size, size)
                params.marginStart = margin
                params.marginEnd = margin
                swatch.layoutParams = params
                swatch.background = AppCompatResources.getDrawable(context, R.drawable.bg_swatch)
                swatch.backgroundTintList = ColorStateList.valueOf(color)
                swatch.setOnClickListener { onSwatch(color) }
                container.addView(swatch)
                swatch to color
            }

            customSwatch.setOnClickListener { onCustom() }
            customSwatch.contentDescription = context.getString(R.string.color_custom)

            return SwatchRow(swatches, customSwatch).also { it.highlight(selectedColor) }
        }
    }
}
