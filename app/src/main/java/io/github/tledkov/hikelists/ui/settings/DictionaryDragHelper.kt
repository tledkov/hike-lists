package io.github.tledkov.hikelists.ui.settings

import android.view.MotionEvent
import android.view.ViewConfiguration
import androidx.recyclerview.widget.ItemTouchHelper
import androidx.recyclerview.widget.RecyclerView
import kotlin.math.abs

/**
 * Вертикальное перетаскивание строк справочника (категории, типы продуктов) —
 * паттерн списков (Ф14) без иерархии. Drag стартует движением с любого места
 * строки: RV-слушатель добавляется ДО ItemTouchHelper и после порога slop
 * вызывает startDrag — тап по строке (редактирование) остаётся живым.
 * Порядок справочника всегда ручной и пишется сразу: на отпускании вызывается
 * [onDrop], а текущий порядок строк берёт вызывающий (адаптер).
 */
class DictionaryDragHelper private constructor(
    recyclerView: RecyclerView,
    private val moveRow: (from: Int, to: Int) -> Unit,
    private val onDrop: () -> Unit,
) {

    companion object {
        fun attach(
            recyclerView: RecyclerView,
            moveRow: (from: Int, to: Int) -> Unit,
            onDrop: () -> Unit,
        ): DictionaryDragHelper {
            val helper = DictionaryDragHelper(recyclerView, moveRow, onDrop)
            val callback = Callback(helper)
            helper.itemTouchHelper = ItemTouchHelper(callback).also { it.attachToRecyclerView(recyclerView) }
            recyclerView.addOnItemTouchListener(TouchListener(recyclerView, callback))
            return helper
        }
    }

    private lateinit var itemTouchHelper: ItemTouchHelper

    /** true, пока ITH ведёт активный drag (защита от повторного startDrag). */
    internal var dragging = false

    private class TouchListener(
        val recyclerView: RecyclerView,
        val callback: Callback,
    ) : RecyclerView.OnItemTouchListener {

        private val slop = ViewConfiguration.get(recyclerView.context).scaledTouchSlop
        private var downX = 0f
        private var downY = 0f
        private var downChild: RecyclerView.ViewHolder? = null

        override fun onInterceptTouchEvent(rv: RecyclerView, e: MotionEvent): Boolean {
            when (e.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    downX = e.x
                    downY = e.y
                    downChild = rv.findChildViewUnder(e.x, e.y)?.let { rv.findContainingViewHolder(it) }
                }
                MotionEvent.ACTION_MOVE -> {
                    if (!callback.helper.dragging && downChild != null &&
                        (abs(e.x - downX) > slop || abs(e.y - downY) > slop)
                    ) {
                        val holder = downChild ?: return false
                        if (holder.adapterPosition != RecyclerView.NO_POSITION) {
                            downChild = null
                            callback.helper.itemTouchHelper.startDrag(holder)
                        }
                    }
                }
                MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> downChild = null
            }
            return false
        }

        override fun onTouchEvent(rv: RecyclerView, e: MotionEvent) {}

        override fun onRequestDisallowInterceptTouchEvent(disallowIntercept: Boolean) {}
    }

    private class Callback(val helper: DictionaryDragHelper) : ItemTouchHelper.Callback() {

        override fun getMovementFlags(
            recyclerView: RecyclerView,
            viewHolder: RecyclerView.ViewHolder,
        ): Int = makeMovementFlags(ItemTouchHelper.UP or ItemTouchHelper.DOWN, 0)

        // Старт drag — из кода (движение с любого места строки, см. TouchListener).
        override fun isLongPressDragEnabled() = false

        override fun onMove(
            recyclerView: RecyclerView,
            viewHolder: RecyclerView.ViewHolder,
            target: RecyclerView.ViewHolder,
        ): Boolean {
            val from = viewHolder.adapterPosition
            val to = target.adapterPosition
            if (from == RecyclerView.NO_POSITION || to == RecyclerView.NO_POSITION) return false
            helper.moveRow(from, to)
            return true
        }

        override fun onSwiped(viewHolder: RecyclerView.ViewHolder, direction: Int) {
            // Свайпов нет (swipeDirs = 0) — сюда не попасть, но переопределение
            // обязательно: onSwiped абстрактен в базовом Callback.
        }

        override fun onSelectedChanged(viewHolder: RecyclerView.ViewHolder?, actionState: Int) {
            super.onSelectedChanged(viewHolder, actionState)
            helper.dragging = actionState == ItemTouchHelper.ACTION_STATE_DRAG
            // Порядок пишется сразу (справочники без черновика): отпускание — запись.
            if (actionState == ItemTouchHelper.ACTION_STATE_IDLE) helper.onDrop()
        }
    }
}
