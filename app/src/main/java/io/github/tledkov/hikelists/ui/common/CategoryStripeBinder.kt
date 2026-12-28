package io.github.tledkov.hikelists.ui.common

import android.view.View
import androidx.core.content.ContextCompat
import io.github.tledkov.hikelists.R

/**
 * Полоска цвета категории слева в строке предмета — общий визуал редактора списка,
 * инвентаря и пикера. Предмет без категории — нейтрально-серая полоска.
 */
object CategoryStripeBinder {

    fun bind(view: View, categoryColor: Int?) {
        view.setBackgroundColor(
            categoryColor ?: ContextCompat.getColor(view.context, R.color.stripe_uncategorized)
        )
    }
}
