package io.github.tledkov.hikelists.ui.common

import android.view.View
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import androidx.recyclerview.widget.SnapHelper

/**
 * Доводка горизонтального ряда свотчей к целому кружку: скролл идёт свободно
 * (с инерцией), а после остановки панель плавно фиксируется так, чтобы у
 * левого края был виден свотч целиком — без обрезанных «полукружков».
 * Стандартный паттерн SnapHelper с гравитацией «start».
 */
class SwatchSnapHelper : SnapHelper() {

    override fun calculateDistanceToFinalSnap(
        layoutManager: RecyclerView.LayoutManager,
        targetView: View,
    ): IntArray? {
        // Дельта прокрутки, при которой якорный свотч прижимается к левому
        // краю (с учётом padding самого ряда — свотчи не прилипают к границе).
        val paddingStart = (targetView.parent as? RecyclerView)?.paddingStart ?: 0
        return intArrayOf(targetView.left - paddingStart, 0)
    }

    override fun findSnapView(layoutManager: RecyclerView.LayoutManager): View? {
        val lm = layoutManager as? LinearLayoutManager ?: return null
        val first = lm.findFirstVisibleItemPosition()
        if (first == RecyclerView.NO_POSITION) return null
        val firstView = lm.findViewByPosition(first) ?: return null
        // Первый видимый уехал за край больше, чем наполовину — якорем
        // становится следующий за ним.
        return if (firstView.left < -firstView.width / 2) {
            lm.findViewByPosition(first + 1) ?: firstView
        } else {
            firstView
        }
    }

    // Цель флинга не меняем: скролл едет по инерции как обычно, а доводка
    // к целому свотчу происходит после остановки (findSnapView выше).
    override fun findTargetSnapPosition(
        layoutManager: RecyclerView.LayoutManager,
        velocityX: Int,
        velocityY: Int,
    ): Int = RecyclerView.NO_POSITION
}
