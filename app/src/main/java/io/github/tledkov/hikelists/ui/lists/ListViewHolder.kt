package io.github.tledkov.hikelists.ui.lists

import android.view.ViewGroup
import androidx.recyclerview.widget.RecyclerView
import io.github.tledkov.hikelists.R
import io.github.tledkov.hikelists.databinding.ListItemBinding
import io.github.tledkov.hikelists.domain.InventoryList
import io.github.tledkov.hikelists.domain.ListNode
import io.github.tledkov.hikelists.ui.common.WeightFormatter

class ListViewHolder(
    private val itemClickListener: OnItemClickListener,
    private val binding: ListItemBinding
) : RecyclerView.ViewHolder(binding.root) {

    fun bind(node: ListNode) {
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
        }

        // Отступ = глубина: подсписки визуально вложены в родителя.
        val density = context.resources.displayMetrics.density
        (binding.root.layoutParams as? ViewGroup.MarginLayoutParams)?.let { params ->
            params.marginStart = (node.depth * 16 * density).toInt()
            binding.root.layoutParams = params
        }

        binding.root.setOnClickListener {
            itemClickListener.onItemClicked(it, node.list)
        }
        binding.root.setOnLongClickListener {
            itemClickListener.onItemLongClicked(it, node.list)
        }
    }

    interface OnItemClickListener {
        fun onItemClicked(view: android.view.View, item: InventoryList)

        /** Долгий тап: контекстное меню карточки (чеклист). */
        fun onItemLongClicked(view: android.view.View, item: InventoryList): Boolean
    }
}
