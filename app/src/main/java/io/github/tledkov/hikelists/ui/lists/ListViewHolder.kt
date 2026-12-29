package io.github.tledkov.hikelists.ui.lists

import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import androidx.core.view.isVisible
import androidx.recyclerview.widget.RecyclerView
import io.github.tledkov.hikelists.R
import io.github.tledkov.hikelists.databinding.ListItemBinding
import io.github.tledkov.hikelists.domain.InventoryList
import io.github.tledkov.hikelists.domain.ListNode
import io.github.tledkov.hikelists.ui.common.WeightFormatter
import java.text.DateFormat
import java.util.Date

class ListViewHolder(
    private val itemClickListener: OnItemClickListener,
    private val dragStartListener: OnDragStartListener,
    private val binding: ListItemBinding
) : RecyclerView.ViewHolder(binding.root) {

    // ClickableViewAccessibility: «ручка» запускает перетаскивание по
    // ACTION_DOWN — это drag-жест ItemTouchHelper, click-семантики нет,
    // performClick вызван формально для доступности.
    @Suppress("ClickableViewAccessibility")
    fun bind(node: ListNode, dragEnabled: Boolean) {
        val context = binding.root.context
        node.list.run {
            binding.listItemName.text = name
            binding.listItemDescription.text = description

            // Карточка показывает весь «багаж» узла: свои предметы + поддерево.
            binding.listItemWeight.text =
                WeightFormatter.formatListWeight(context, node.subtreeWeightGr)

            binding.listItemCount.text = context.resources.getQuantityString(
                R.plurals.items_count_plural, node.subtreeItemCount, node.subtreeItemCount
            )

            binding.listItemColor.setBackgroundColor(color)

            // Время последнего сохранения; 0 — у списков, созданных до savedAt.
            if (savedAt > 0) {
                binding.listItemSavedAt.text = SAVED_AT_FORMAT.format(Date(savedAt))
                binding.listItemSavedAt.isVisible = true
            } else {
                binding.listItemSavedAt.isVisible = false
            }
        }

        // Отступ = глубина: подсписки визуально вложены в родителя.
        val density = context.resources.displayMetrics.density
        (binding.root.layoutParams as? ViewGroup.MarginLayoutParams)?.let { params ->
            params.marginStart = (node.depth * 16 * density).toInt()
            binding.root.layoutParams = params
        }

        // «Ручка» перетаскивания — только в ручной сортировке.
        binding.listItemDragHandle.isVisible = dragEnabled
        binding.listItemDragHandle.setOnTouchListener { view, event ->
            if (event.actionMasked == MotionEvent.ACTION_DOWN && dragEnabled) {
                dragStartListener.onDragHandleTouched(this)
                view.performClick()
            }
            false
        }

        binding.root.setOnClickListener {
            itemClickListener.onItemClicked(it, node.list)
        }
        binding.root.setOnLongClickListener {
            itemClickListener.onItemLongClicked(it, node.list)
        }
    }

    interface OnItemClickListener {
        fun onItemClicked(view: View, item: InventoryList)

        /** Долгий тап: контекстное меню карточки (чеклист, перемещение, удаление). */
        fun onItemLongClicked(view: View, item: InventoryList): Boolean
    }

    interface OnDragStartListener {
        /** Касание «ручки» — экран запускает ItemTouchHelper.startDrag(holder). */
        fun onDragHandleTouched(holder: ListViewHolder)
    }

    private companion object {
        /** «Dec 28, 2026, 2:32 PM» — локаль устройства. */
        val SAVED_AT_FORMAT: DateFormat =
            DateFormat.getDateTimeInstance(DateFormat.MEDIUM, DateFormat.SHORT)
    }
}
