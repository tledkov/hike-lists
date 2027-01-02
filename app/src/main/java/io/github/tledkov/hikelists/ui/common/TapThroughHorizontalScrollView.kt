package io.github.tledkov.hikelists.ui.common

import android.content.Context
import android.util.AttributeSet
import android.view.MotionEvent
import android.view.ViewGroup
import android.view.View
import android.view.ViewConfiguration
import android.widget.HorizontalScrollView
import kotlin.math.abs

/**
 * HorizontalScrollView, у которого тап доходит до ребёнка даже во время
 * инерционной докрутки. Штатный HS при ACTION_DOWN во время анимации скролла
 * сам «ловит» касание (mIsBeingDragged = !mScroller.isFinished) — чип под
 * пальцем не получает ни DOWN, ни клик: сразу после флинга к краю полосы
 * («Без типа») первый тап выглядит мёртвым, работает только повторный.
 *
 * Здесь касание, пойманное самим HS (ребёнок не получил DOWN), и оказавшееся
 * тапом (быстрое, без сдвига больше touchSlop) доставляется ребёнку под
 * пальцем как performClick. Драг перехватывается как обычно.
 */
class TapThroughHorizontalScrollView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
    defStyleAttr: Int = 0,
) : HorizontalScrollView(context, attrs, defStyleAttr) {

    private val touchSlop = ViewConfiguration.get(context).scaledTouchSlop

    private var downX = 0f
    private var downY = 0f
    private var downTime = 0L

    override fun onTouchEvent(ev: MotionEvent): Boolean {
        when (ev.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                downX = ev.x
                downY = ev.y
                downTime = ev.eventTime
            }
            MotionEvent.ACTION_UP -> {
                val isTap = downTime != 0L &&
                    ev.eventTime - downTime <= TAP_TIMEOUT_MS &&
                    abs(ev.x - downX) < touchSlop &&
                    abs(ev.y - downY) < touchSlop
                if (isTap) childUnder(ev.x, ev.y)?.performClick()
                downTime = 0L
            }
            MotionEvent.ACTION_CANCEL -> downTime = 0L
        }
        return super.onTouchEvent(ev)
    }

    /** Ребёнок единственного прямого потомка (ChipGroup) под координатами HS. */
    private fun childUnder(x: Float, y: Float): View? {
        val group = getChildAt(0) as? ViewGroup ?: return null
        val contentX = x + scrollX - group.left
        val contentY = y - group.top
        for (i in 0 until group.childCount) {
            val child = group.getChildAt(i)
            if (contentX >= child.left && contentX <= child.right &&
                contentY >= child.top && contentY <= child.bottom
            ) {
                return child
            }
        }
        return null
    }

    private companion object {
        const val TAP_TIMEOUT_MS = 250L
    }
}
