package io.github.tledkov.hikelists.ui.common

import android.content.res.ColorStateList
import android.graphics.drawable.Drawable
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.InsetDrawable
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.appcompat.content.res.AppCompatResources
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import io.github.tledkov.hikelists.R

/**
 * Ряд выбора цвета: 12 свотчей палитры в горизонтальном RecyclerView (на узком
 * экране ряд прокручивается и доводится до целого кружка — SwatchSnapHelper)
 * и закреплённая вне скролла «ромашка» произвольного цвета, отделённая от
 * ряда тонкой линией (задаёт layout). Контейнер свотчей и «ромашку» задаёт
 * layout — редактор списка и диалог категории.
 */
class SwatchRow private constructor(
    private val adapter: SwatchAdapter,
    private val customSwatch: View,
) {

    /**
     * Отмечает выбранный цвет: свотч палитры — белым кольцом, а для своего цвета —
     * «ромашку» обводкой выбранного цвета (белое кольцо на её белом круге не видно).
     */
    fun highlight(selectedColor: Int?) {
        if (adapter.selected == selectedColor) return
        adapter.selected = selectedColor
        adapter.notifyDataSetChanged()
        val isCustom = selectedColor != null && ListColorPalette.colors.none { it == selectedColor }
        customSwatch.foreground = if (selectedColor != null && isCustom) customRing(customSwatch, selectedColor) else null
    }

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
            container: RecyclerView,
            customSwatch: View,
            selectedColor: Int?,
            onSwatch: (Int) -> Unit,
            onCustom: () -> Unit,
        ): SwatchRow {
            val adapter = SwatchAdapter(selectedColor, onSwatch)
            container.layoutManager =
                LinearLayoutManager(container.context, RecyclerView.HORIZONTAL, false)
            container.adapter = adapter
            // Свайп с инерцией едет свободно; после остановки — плавная
            // фиксация на целом свотче.
            SwatchSnapHelper().attachToRecyclerView(container)

            customSwatch.setOnClickListener { onCustom() }
            customSwatch.contentDescription = customSwatch.context.getString(R.string.color_custom)

            return SwatchRow(adapter, customSwatch).also { it.highlight(selectedColor) }
        }
    }

    private class SwatchAdapter(
        var selected: Int?,
        private val onSwatch: (Int) -> Unit,
    ) : RecyclerView.Adapter<SwatchAdapter.SwatchHolder>() {

        private val colors = ListColorPalette.colors

        class SwatchHolder(view: View) : RecyclerView.ViewHolder(view)

        override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): SwatchHolder {
            val context = parent.context
            val density = context.resources.displayMetrics.density
            val swatch = View(context)
            val params = RecyclerView.LayoutParams((28 * density).toInt(), (28 * density).toInt())
            // Промежуток — конец свотча: якорь снапа прижат к левому краю ровно.
            params.marginEnd = (8 * density).toInt()
            swatch.layoutParams = params
            swatch.background = AppCompatResources.getDrawable(context, R.drawable.bg_swatch)
            return SwatchHolder(swatch)
        }

        override fun onBindViewHolder(holder: SwatchHolder, position: Int) {
            val color = colors[position]
            val swatch = holder.itemView
            swatch.backgroundTintList = ColorStateList.valueOf(color)
            swatch.setOnClickListener { onSwatch(color) }
            swatch.foreground =
                if (color == selected) AppCompatResources.getDrawable(swatch.context, R.drawable.bg_swatch_ring)
                else null
        }

        override fun getItemCount() = colors.size
    }
}
