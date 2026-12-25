package io.github.tledkov.hikelists.ui.common

import android.content.res.ColorStateList
import androidx.core.content.ContextCompat
import com.google.android.material.floatingactionbutton.FloatingActionButton
import io.github.tledkov.hikelists.R

/**
 * Общий визуал "кружка" состояния: не отмечен — залит цветом категории,
 * отмечен — зелёная галочка на светлой подложке. Используется в редакторе
 * списка и в режиме выбора предметов (item picker).
 */
object CheckCircleBinder {

    fun bind(view: FloatingActionButton, checked: Boolean, categoryColor: Int?) {
        val context = view.context

        if (checked) {
            view.setImageDrawable(
                ContextCompat.getDrawable(context, R.drawable.baseline_green_check_24)
            )
            view.backgroundTintList = ColorStateList.valueOf(
                ContextCompat.getColor(context, android.R.color.background_light)
            )
        } else {
            view.setImageDrawable(null)
            view.backgroundTintList = ColorStateList.valueOf(
                categoryColor
                    ?: ContextCompat.getColor(context, android.R.color.background_light)
            )
        }
    }
}
