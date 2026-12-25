package io.github.tledkov.hikelists.ui.common

import android.content.res.ColorStateList
import android.view.View
import android.widget.LinearLayout
import androidx.appcompat.content.res.AppCompatResources
import io.github.tledkov.hikelists.R

/** Ряд круглых свотчей выбора цвета (редактор списка, диалог категории). */
object SwatchRow {

    fun populate(
        container: LinearLayout,
        selectedColor: Int?,
        onPick: (Int) -> Unit
    ): List<Pair<View, Int>> {
        container.removeAllViews()
        val context = container.context
        val density = context.resources.displayMetrics.density
        val size = (28 * density).toInt()
        val margin = (4 * density).toInt()

        val swatches = mutableListOf<Pair<View, Int>>()
        ListColorPalette.colors.forEach { color ->
            val swatch = View(context)
            val params = LinearLayout.LayoutParams(size, size)
            params.marginStart = margin
            params.marginEnd = margin
            swatch.layoutParams = params
            swatch.background = AppCompatResources.getDrawable(context, R.drawable.bg_swatch)
            swatch.backgroundTintList = ColorStateList.valueOf(color)
            swatch.setOnClickListener { onPick(color) }
            container.addView(swatch)
            swatches.add(swatch to color)
        }
        highlight(swatches, selectedColor)
        return swatches
    }

    /** Отмечает выбранный цвет белым кольцом. */
    fun highlight(swatches: List<Pair<View, Int>>, selectedColor: Int?) {
        if (swatches.isEmpty()) return
        val ring = AppCompatResources.getDrawable(
            swatches.first().first.context,
            R.drawable.bg_swatch_ring
        )
        swatches.forEach { (view, color) ->
            view.foreground = if (color == selectedColor) ring else null
        }
    }
}
